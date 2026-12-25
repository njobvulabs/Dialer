package engine

import (
	"fmt"
	"os"
	"time"

	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

// SendStickerMessage sends a sticker. localID (may be empty) names the send for progress and
// cancelling, and picks up a reply set with SetReplyContext.
func (c *Client) SendStickerMessage(chatJid, filePath string, animated bool, width, height int64, localID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	webp, err := os.ReadFile(filePath)
	if err != nil {
		return "", err
	}
	ctx, done := c.beginUpload(localID)
	defer done()
	uploaded, _, err := c.uploadFile(ctx, jid, localID, filePath, whatsmeow.MediaImage)
	if err != nil {
		return "", stableError(err)
	}
	sticker := stickerContent(uploaded, animated, width, height, stickerEmojis(webp))
	sticker.ContextInfo = c.messageContext(jid, localID)
	resp, err := c.inner.SendMessage(ctx, jid, &waE2E.Message{StickerMessage: sticker},
		whatsmeow.SendRequestExtra{MediaHandle: uploaded.Handle})
	if err != nil {
		c.log.Errorf("sticker send failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

// RequestMissingMessage asks the account for a resend of a single known message.
func (c *Client) RequestMissingMessage(chatJid, senderJid, messageID string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	sender, err := parseJID(senderJid)
	if err != nil {
		return err
	}
	if messageID == "" {
		return fmt.Errorf("missing message ID")
	}
	ctx, cancel := c.operationContext(8 * time.Second)
	defer cancel()
	_, err = c.inner.SendPeerMessage(ctx, c.inner.BuildUnavailableMessageRequest(chat, sender, messageID))
	return stableError(err)
}

func (c *Client) SendTextMessage(chatJid string, text string) (string, error) {
	return c.sendTextInternal(chatJid, text, "", "", "", false)
}

func (c *Client) SendReplyMessage(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText string) (string, error) {
	return c.sendTextInternal(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, false)
}

func (c *Client) SendViewOnceText(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText string) (string, error) {
	return c.sendTextInternal(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, true)
}

// SendTextWithMentions sends a text that mentions people, given as comma-separated chat
// addresses; the text names each as "@" and their number. The quoted arguments may be empty.
func (c *Client) SendTextWithMentions(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, mentionsCSV string) (string, error) {
	return c.sendText(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, false, mentionedJIDs(mentionsCSV), nil)
}

func wrapViewOnceText(msg *waE2E.Message) *waE2E.Message {
	if msg.ExtendedTextMessage == nil {
		msg.ExtendedTextMessage = &waE2E.ExtendedTextMessage{Text: msg.Conversation}
		msg.Conversation = nil
	}
	msg.ExtendedTextMessage.ViewOnce = proto.Bool(true)
	return &waE2E.Message{ViewOnceMessageV2: &waE2E.FutureProofMessage{Message: msg}}
}

func (c *Client) sendTextInternal(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText string, viewOnce bool) (string, error) {
	return c.sendText(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, viewOnce, nil, nil)
}

func (c *Client) sendText(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText string, viewOnce bool, mentions []string, preview *linkPreview) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}

	var msg *waE2E.Message
	if quotedStanzaID != "" {
		participant, err := parseJID(quotedSenderJid)
		if err != nil {
			return "", err
		}
		msg = &waE2E.Message{
			ExtendedTextMessage: &waE2E.ExtendedTextMessage{
				Text: proto.String(text),
				ContextInfo: &waE2E.ContextInfo{
					StanzaID:      proto.String(quotedStanzaID),
					Participant:   proto.String(c.participantFor(jid, participant).String()),
					QuotedMessage: c.quotedMessage(quotedStanzaID, quotedText),
				},
			},
		}
	} else {
		msg = &waE2E.Message{Conversation: proto.String(text)}
	}

	if len(mentions) > 0 {
		// mentions travel in the context info, which only the extended text form has
		if msg.ExtendedTextMessage == nil {
			msg = &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String(text)}}
		}
		if msg.ExtendedTextMessage.ContextInfo == nil {
			msg.ExtendedTextMessage.ContextInfo = &waE2E.ContextInfo{}
		}
		msg.ExtendedTextMessage.ContextInfo.MentionedJID = mentions
	}
	msg = withPreview(msg, preview)
	if viewOnce && jid.Server == types.NewsletterServer {
		return "", errChannelViewOnce
	}
	if viewOnce {
		msg = wrapViewOnceText(msg)
	}

	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	resp, err := c.inner.SendMessage(ctx, jid, msg)
	if err != nil {
		c.log.Errorf("text send failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}
