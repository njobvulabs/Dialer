package engine

import (
	"fmt"
	"time"

	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

var statusBroadcastJID = types.NewJID("status", types.BroadcastServer)

func (c *Client) SendTextStatus(text string, backgroundColor int64) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	msg := &waE2E.Message{
		ExtendedTextMessage: &waE2E.ExtendedTextMessage{
			Text:           proto.String(text),
			BackgroundArgb: proto.Uint32(uint32(backgroundColor)),
			TextArgb:       proto.Uint32(0xFFFFFFFF),
			Font:           waE2E.ExtendedTextMessage_SYSTEM.Enum(),
		},
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	resp, err := c.inner.SendMessage(ctx, statusBroadcastJID, msg)
	if err != nil {
		c.log.Errorf("send text status failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

func (c *Client) SendImageStatus(filePath, caption string) (string, error) {
	return c.sendMediaStatus(filePath, caption, whatsmeow.MediaImage)
}

func (c *Client) SendVideoStatus(filePath, caption string) (string, error) {
	return c.sendMediaStatus(filePath, caption, whatsmeow.MediaVideo)
}

func (c *Client) sendMediaStatus(filePath, caption string, mediaType whatsmeow.MediaType) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, done := c.beginUpload("")
	defer done()
	uploaded, mimetype, err := c.uploadFile(ctx, types.StatusBroadcastJID, "", filePath, mediaType)
	if err != nil {
		return "", stableError(err)
	}

	var msg *waE2E.Message
	switch mediaType {
	case whatsmeow.MediaImage:
		msg = &waE2E.Message{
			ImageMessage: &waE2E.ImageMessage{
				URL:           proto.String(uploaded.URL),
				DirectPath:    proto.String(uploaded.DirectPath),
				MediaKey:      uploaded.MediaKey,
				Mimetype:      proto.String(mimetype),
				FileEncSHA256: uploaded.FileEncSHA256,
				FileSHA256:    uploaded.FileSHA256,
				FileLength:    proto.Uint64(uploaded.FileLength),
				Caption:       proto.String(caption),
			},
		}
	case whatsmeow.MediaVideo:
		msg = &waE2E.Message{
			VideoMessage: &waE2E.VideoMessage{
				URL:           proto.String(uploaded.URL),
				DirectPath:    proto.String(uploaded.DirectPath),
				MediaKey:      uploaded.MediaKey,
				Mimetype:      proto.String(mimetype),
				FileEncSHA256: uploaded.FileEncSHA256,
				FileSHA256:    uploaded.FileSHA256,
				FileLength:    proto.Uint64(uploaded.FileLength),
				Caption:       proto.String(caption),
			},
		}
	default:
		return "", fmt.Errorf("unsupported status media type")
	}

	resp, err := c.inner.SendMessage(ctx, statusBroadcastJID, msg)
	if err != nil {
		c.log.Errorf("send media status failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

// SendVoiceStatus posts an Ogg Opus voice note as a status, shown over backgroundColor.
func (c *Client) SendVoiceStatus(filePath string, seconds int64, waveform []byte, backgroundColor int64) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, done := c.beginUpload("")
	defer done()
	uploaded, _, err := c.uploadFile(ctx, types.StatusBroadcastJID, "", filePath, whatsmeow.MediaAudio)
	if err != nil {
		return "", stableError(err)
	}
	audio := &waE2E.AudioMessage{
		URL:            proto.String(uploaded.URL),
		DirectPath:     proto.String(uploaded.DirectPath),
		MediaKey:       uploaded.MediaKey,
		Mimetype:       proto.String("audio/ogg; codecs=opus"),
		FileEncSHA256:  uploaded.FileEncSHA256,
		FileSHA256:     uploaded.FileSHA256,
		FileLength:     proto.Uint64(uploaded.FileLength),
		Seconds:        proto.Uint32(uint32(seconds)),
		PTT:            proto.Bool(true),
		BackgroundArgb: proto.Uint32(uint32(backgroundColor)),
	}
	if len(waveform) > 0 {
		audio.Waveform = waveform
	}
	resp, err := c.inner.SendMessage(ctx, statusBroadcastJID, &waE2E.Message{AudioMessage: audio})
	if err != nil {
		c.log.Errorf("send voice status failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

func (c *Client) MarkStatusViewed(senderJid string, messageIDsCSV string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	sender, err := parseJID(senderJid)
	if err != nil {
		return err
	}
	ids := parseIDs(messageIDsCSV)
	if len(ids) == 0 {
		return nil
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.MarkRead(
		ctx,
		ids,
		time.Now(),
		statusBroadcastJID,
		c.normJID(sender),
		types.ReceiptTypeRead,
	))
}

func (c *Client) RevokeStatus(messageID string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}

	ownJID := c.inner.Store.ID.ToNonAD()

	revokeMsg := c.inner.BuildRevoke(
		types.StatusBroadcastJID,
		ownJID,
		types.MessageID(messageID),
	)

	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	_, err := c.inner.SendMessage(
		ctx,
		types.StatusBroadcastJID,
		revokeMsg,
		whatsmeow.SendRequestExtra{Peer: true},
	)
	if err != nil {
		c.log.Errorf("revoke status failed: %v", err)
		return stableError(err)
	}
	return nil
}
