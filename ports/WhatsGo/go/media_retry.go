package engine

import (
	"fmt"
	"time"

	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waMmsRetry"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

const mediaRetryWait = 45 * time.Second

func (c *Client) RetryMedia(chatJid, senderJid, messageID string, fromMe bool, mediaKey []byte) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	info := &types.MessageInfo{ID: messageID, MessageSource: types.MessageSource{Chat: chat, IsFromMe: fromMe, IsGroup: chat.Server == types.GroupServer}}
	if info.IsGroup && senderJid != "" {
		if info.Sender, err = parseJID(senderJid); err != nil {
			return "", err
		}
	}
	replies := make(chan *events.MediaRetry, 1)
	c.mediaRetries.Store(messageID, replies)
	defer c.mediaRetries.Delete(messageID)

	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(mediaRetryWait)
	defer cancel()
	if err := c.inner.SendMediaRetryReceipt(ctx, info, mediaKey); err != nil {
		return "", stableError(err)
	}
	select {
	case reply := <-replies:
		return directPathFromRetry(reply, mediaKey)
	case <-ctx.Done():
		return "", fmt.Errorf("the phone did not answer")
	}
}

func directPathFromRetry(reply *events.MediaRetry, mediaKey []byte) (string, error) {
	notification, err := whatsmeow.DecryptMediaRetryNotification(reply, mediaKey)
	if err != nil {
		return "", err
	}
	if notification.GetResult() != waMmsRetry.MediaRetryNotification_SUCCESS || notification.GetDirectPath() == "" {
		return "", fmt.Errorf("the phone no longer has this file")
	}
	return notification.GetDirectPath(), nil
}
