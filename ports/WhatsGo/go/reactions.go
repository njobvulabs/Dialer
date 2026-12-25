package engine

import (
	"strings"
	"time"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

// SendReaction reacts to a message with emoji, or takes this account's reaction away when emoji
// is empty. senderJid is the message's author, or empty for a message this account sent.
func (c *Client) SendReaction(chatJid, senderJid, messageID, emoji string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	chat, sender, err := c.parseTarget(chatJid, senderJid)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	_, err = c.inner.SendMessage(ctx, chat, c.inner.BuildReaction(chat, sender, messageID, emoji))
	if err != nil {
		c.log.Errorf("reaction failed: %v", err)
	}
	return stableError(err)
}

// mentionedJIDs turns a comma-separated list of chat addresses into the form a message carries.
func mentionedJIDs(csv string) []string {
	var out []string
	for _, part := range strings.Split(csv, ",") {
		if jid, err := parseJID(strings.TrimSpace(part)); err == nil && !jid.IsEmpty() {
			out = append(out, jid.String())
		}
	}
	return out
}

// SendStatusReply answers a contact's status in your chat with them, quoting the status the way
// WhatsApp does. quotedText is the status's words, or a short label for media.
func (c *Client) SendStatusReply(ownerJid, statusID, text, quotedText string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	owner, err := parseJID(ownerJid)
	if err != nil {
		return "", err
	}
	msg := &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{
		Text: proto.String(text),
		ContextInfo: &waE2E.ContextInfo{
			StanzaID:      proto.String(statusID),
			Participant:   proto.String(owner.ToNonAD().String()),
			RemoteJID:     proto.String(types.StatusBroadcastJID.String()),
			QuotedMessage: c.quotedMessage(statusID, quotedText),
		},
	}}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	sent, err := c.inner.SendMessage(ctx, owner.ToNonAD(), msg)
	if err != nil {
		c.log.Errorf("status reply failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}
