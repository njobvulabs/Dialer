package engine

import (
	"os"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

// soundEmoji is sent with a sound sticker that has no emojis of its own.
const soundEmoji = "\U0001F50A"

func stickerContent(up whatsmeow.UploadResponse, animated bool, width, height int64, emojis string) *waE2E.StickerMessage {
	sticker := &waE2E.StickerMessage{
		URL: proto.String(up.URL), DirectPath: proto.String(up.DirectPath), MediaKey: up.MediaKey,
		Mimetype: proto.String("image/webp"), FileEncSHA256: up.FileEncSHA256, FileSHA256: up.FileSHA256,
		FileLength: proto.Uint64(up.FileLength), Width: proto.Uint32(uint32(width)), Height: proto.Uint32(uint32(height)),
		IsAnimated: proto.Bool(animated),
	}
	if emojis != "" {
		sticker.Emojis = proto.String(emojis)
	}
	return sticker
}

// addStickerSound turns a sticker into a sound sticker: the audio travels inside the sticker.
func addStickerSound(sticker *waE2E.StickerMessage, up whatsmeow.UploadResponse, seconds int64) {
	if sticker.GetEmojis() == "" {
		sticker.Emojis = proto.String(soundEmoji)
	}
	sticker.Premium = proto.Int32(0)
	sticker.Audio = &waE2E.StickerMessage_AudioMessage{AudioMessage: &waE2E.AudioMessage{
		URL: proto.String(up.URL), DirectPath: proto.String(up.DirectPath), MediaKey: up.MediaKey,
		Mimetype:      proto.String("audio/ogg; codecs=opus"),
		FileEncSHA256: up.FileEncSHA256, FileSHA256: up.FileSHA256,
		FileLength: proto.Uint64(up.FileLength), Seconds: proto.Uint32(uint32(seconds)),
		ContextInfo: &waE2E.ContextInfo{},
	}}
}

// SendSoundSticker sends a sticker together with an Ogg Opus clip that plays with it.
// localID (may be empty) names the send for progress, cancelling and a reply set with SetReplyContext.
func (c *Client) SendSoundSticker(chatJid, stickerPath, audioPath string, animated bool, width, height, seconds int64, localID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	if jid.Server == types.NewsletterServer {
		// a message carries one channel media handle, so the sticker goes without its sound
		return c.SendStickerMessage(chatJid, stickerPath, animated, width, height, localID)
	}
	webp, err := os.ReadFile(stickerPath)
	if err != nil {
		return "", err
	}
	ctx, done := c.beginUpload(localID)
	defer done()
	quote := c.messageContext(jid, localID)

	uploaded, _, err := c.uploadFile(ctx, jid, localID, stickerPath, whatsmeow.MediaImage)
	if err != nil {
		return "", stableError(err)
	}
	sound, _, err := c.uploadFile(ctx, jid, "", audioPath, whatsmeow.MediaAudio)
	if err != nil {
		return "", stableError(err)
	}
	sticker := stickerContent(uploaded, animated, width, height, stickerEmojis(webp))
	addStickerSound(sticker, sound, seconds)
	sticker.ContextInfo = quote
	sent, err := c.inner.SendMessage(ctx, jid, &waE2E.Message{StickerMessage: sticker})
	if err != nil {
		c.log.Errorf("sound sticker send failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

// keepStickerSound remembers where a received sticker's sound can be downloaded until the app
// collects it with TakeStickerSound.
func (c *Client) keepStickerSound(messageID string, audio *waE2E.AudioMessage) {
	if audio == nil || len(audio.GetMediaKey()) == 0 || (audio.GetDirectPath() == "" && audio.GetURL() == "") {
		return
	}
	ref, err := proto.Marshal(&enginepb.MediaRef{
		MediaType: "audio", Url: audio.GetURL(), DirectPath: audio.GetDirectPath(), MediaKey: audio.GetMediaKey(),
		FileEncSha256: audio.GetFileEncSHA256(), FileSha256: audio.GetFileSHA256(),
		FileLength: int64(audio.GetFileLength()),
	})
	if err == nil {
		c.stickerSounds.Store(messageID, ref)
	}
}

// TakeStickerSound returns the media reference (for DownloadMedia) of the sound that came with a
// sticker message, once. It returns nil for a sticker without sound. Call it while handling
// OnStickerMessage.
func (c *Client) TakeStickerSound(messageID string) []byte {
	if ref, ok := c.stickerSounds.LoadAndDelete(messageID); ok {
		return ref.([]byte)
	}
	return nil
}
