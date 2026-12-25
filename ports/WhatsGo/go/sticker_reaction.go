package engine

import (
	"crypto/rand"
	"os"
	"time"

	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

// A sticker reaction is a sticker message tied to the message it reacts to. WhatsApp shows it
// under that message instead of in the chat, and takes it away with an ordinary revoke.

// stickerReactionTarget returns the ID of the message e reacts to, or "" when e is not a
// sticker reaction.
func stickerReactionTarget(e *events.Message) string {
	association := e.Message.GetMessageContextInfo().GetMessageAssociation()
	if association.GetAssociationType() != waE2E.MessageAssociation_STICKER_ANNOTATION {
		return ""
	}
	return association.GetParentMessageKey().GetID()
}

func stickerReactionContent(parent *waE2E.MessageAssociation, sticker *waE2E.StickerMessage, secret []byte) *waE2E.Message {
	return &waE2E.Message{
		MessageContextInfo: &waE2E.MessageContextInfo{MessageSecret: secret, MessageAssociation: parent},
		AssociatedChildMessage: &waE2E.FutureProofMessage{
			Message: &waE2E.Message{StickerMessage: sticker},
		},
	}
}

// SendStickerReaction reacts to a message with a sticker. senderJid is the message's author, or
// empty for a message this account sent. audioPath is empty for a sticker without sound.
func (c *Client) SendStickerReaction(chatJid, senderJid, messageID, stickerPath, audioPath string, animated bool, width, height, seconds int64) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	chat, sender, err := c.parseTarget(chatJid, senderJid)
	if err != nil {
		return "", err
	}
	webp, err := os.ReadFile(stickerPath)
	if err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(2 * time.Minute)
	defer cancel()
	uploaded, _, err := c.uploadFile(ctx, chat, "", stickerPath, whatsmeow.MediaImage)
	if err != nil {
		return "", stableError(err)
	}
	sticker := stickerContent(uploaded, animated, width, height, stickerEmojis(webp))
	if audioPath != "" && chat.Server != types.NewsletterServer {
		sound, _, err := c.uploadFile(ctx, chat, "", audioPath, whatsmeow.MediaAudio)
		if err != nil {
			return "", stableError(err)
		}
		addStickerSound(sticker, sound, seconds)
	}
	secret := make([]byte, 32)
	if _, err := rand.Read(secret); err != nil {
		return "", err
	}
	association := &waE2E.MessageAssociation{
		AssociationType:  waE2E.MessageAssociation_STICKER_ANNOTATION.Enum(),
		ParentMessageKey: c.inner.BuildMessageKey(chat, sender, messageID),
	}
	sent, err := c.inner.SendMessage(ctx, chat, stickerReactionContent(association, proto.Clone(sticker).(*waE2E.StickerMessage), secret))
	if err != nil {
		c.log.Errorf("sticker reaction failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}
