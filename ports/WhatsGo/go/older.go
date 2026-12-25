package engine

import (
	"fmt"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

// RequestOlderMessages asks the phone for up to count messages sent before the given one, the
// oldest message this device has for the chat. They arrive later as an on-demand history sync,
// reported through OnHistorySync with the type "ON_DEMAND".
func (c *Client) RequestOlderMessages(chatJid, oldestID string, oldestFromMe bool, oldestTimestamp, count int64) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	if oldestID == "" || count <= 0 {
		return fmt.Errorf("no message to start from")
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	info := &types.MessageInfo{
		MessageSource: types.MessageSource{Chat: chat, IsFromMe: oldestFromMe},
		ID:            oldestID,
		Timestamp:     time.Unix(oldestTimestamp, 0),
	}
	ctx, cancel := c.operationContext(20 * time.Second)
	defer cancel()
	_, err = c.inner.SendPeerMessage(ctx, c.inner.BuildHistorySyncRequest(info, int(min(count, 100))))
	return stableError(err)
}
