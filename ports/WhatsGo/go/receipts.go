package engine

import (
	"time"

	"github.com/polymorfa/hypermeow/types"
)

// playedReceiptKind says who played a message or opened a view-once one: "played" for someone
// else, "played_self" for this account on another device. It is empty for other receipts.
func playedReceiptKind(receipt types.ReceiptType, fromMe bool) string {
	switch {
	case receipt == types.ReceiptTypePlayedSelf, receipt == types.ReceiptTypePlayed && fromMe:
		return "played_self"
	case receipt == types.ReceiptTypePlayed:
		return "played"
	}
	return ""
}

func (c *Client) MarkChatRead(chatJid string, messageIDsCSV string, senderJid string) error {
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

	ids := parseIDs(messageIDsCSV)
	if len(ids) == 0 {
		return nil
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()

	chat = c.toLID(ctx, chat)

	return stableError(c.inner.MarkRead(ctx, ids, time.Now(), chat, c.normJID(sender)))
}

// MarkPlayed tells the sender of the voice messages in messageIDsCSV that they were played.
func (c *Client) MarkPlayed(chatJid string, messageIDsCSV string, senderJid string) error {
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

	ids := parseIDs(messageIDsCSV)
	if len(ids) == 0 {
		return nil
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()

	chat = c.toLID(ctx, chat)

	return stableError(c.inner.MarkRead(ctx, ids, time.Now(), chat, c.normJID(sender), types.ReceiptTypePlayed))
}
