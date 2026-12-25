package engine

import (
	"strings"
	"time"

	"github.com/polymorfa/hypermeow/proto/waHistorySync"
	"github.com/polymorfa/hypermeow/proto/waWeb"

	"github.com/polymorfa/hypermeow/store"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

func (c *Client) handleHistorySync(e *events.HistorySync) {
	hs := e.Data
	if hs == nil {
		return
	}
	ctx := c.ctx
	onDemand := hs.GetSyncType() == waHistorySync.HistorySync_ON_DEMAND

	mappings := make([]store.LIDMapping, 0, len(hs.GetPhoneNumberToLidMappings()))
	for _, m := range hs.GetPhoneNumberToLidMappings() {
		pn, err1 := types.ParseJID(m.GetPnJID())
		lid, err2 := types.ParseJID(m.GetLidJID())
		if err1 == nil && err2 == nil {
			mappings = append(mappings, store.LIDMapping{LID: lid, PN: pn})
		}
	}
	if len(mappings) > 0 {
		_ = c.inner.Store.LIDs.PutManyLIDMappings(ctx, mappings)
	}

	for _, p := range hs.GetPushnames() {
		if ctx.Err() != nil {
			return
		}
		id, name := p.GetID(), p.GetPushname()
		if id == "" || name == "" {
			continue
		}
		if !strings.Contains(id, "@") {
			id += "@s.whatsapp.net"
		}
		jid := c.normJIDStr(id)
		c.emit(func() { c.cb.OnHistoryContact(jid, name) })
	}

	// A sync may list statuses on their own, as a status conversation, or both.
	seenStatuses := make(map[string]bool)
	c.dispatchHistoryStatuses(hs.GetStatusV3Messages(), seenStatuses)

	for _, conv := range hs.GetConversations() {
		if ctx.Err() != nil {
			return
		}
		jid, err := types.ParseJID(conv.GetID())
		if err == nil && jid == types.StatusBroadcastJID {
			messages := make([]*waWeb.WebMessageInfo, 0, len(conv.GetMessages()))
			for _, hm := range conv.GetMessages() {
				messages = append(messages, hm.GetMessage())
			}
			c.dispatchHistoryStatuses(messages, seenStatuses)
			continue
		}
		if err != nil || jid.Server == types.BroadcastServer {
			continue
		}
		if jid.Server == types.HiddenUserServer && conv.GetPnJID() != "" {
			if pn, err := types.ParseJID(conv.GetPnJID()); err == nil {
				jid = pn
			}
		}
		jid = c.normJID(jid)

		var newest int64
		var reactions []historyReaction
		for _, hm := range oldestFirst(conv.GetMessages()) {
			wm := hm.GetMessage()
			if wm == nil {
				continue
			}
			if c.dispatchHistoryNotice(jid, wm) {
				newest = max(newest, int64(wm.GetMessageTimestamp()))
				continue
			}
			evt, err := c.inner.ParseWebMessage(jid, wm)
			if err != nil {
				continue
			}
			newest = max(newest, evt.Info.Timestamp.Unix())
			c.emit(func() { c.dispatchMessage(evt) })
			reactions = append(reactions, c.historyReactions(evt.Info, wm)...)
			if evt.Info.IsFromMe {
				c.dispatchHistoryTicks(evt.Info.ID, evt.Info.IsGroup, wm)
			}
		}
		// together after the messages, so the app can save them in one go
		for _, r := range reactions {
			chatJID := jid.String()
			c.emit(func() { c.cb.OnMessageReaction(chatJID, r.messageID, r.reactor, r.fromMe, r.emoji, r.at) })
		}
		if onDemand {
			// older messages asked for while reading a chat: already seen, and they must not
			// change the chat's name, unread count, pin or archive state
			chatJID := jid.String()
			if newest > 0 {
				c.emit(func() { c.cb.OnChatRead(chatJID, newest) })
			}
			continue
		}
		name := conv.GetName()
		if name == "" {
			name = conv.GetDisplayName()
		}
		chatJID := jid.String()
		// -1 when this part of the history doesn't say, which is not the same as none
		unread := int64(-1)
		if conv.UnreadCount != nil {
			unread = int64(conv.GetUnreadCount())
		}
		c.emit(func() { c.cb.OnHistoryChat(chatJID, name, unread) })
		if conv.GetArchived() {
			c.emit(func() { c.cb.OnChatState(chatJID, "archive", true, 0) })
		}
		if conv.GetPinned() > 0 {
			pinnedAt := int64(conv.GetPinned())
			c.emit(func() { c.cb.OnChatState(chatJID, "pin", true, pinnedAt) })
		}
	}

	syncType, progress := hs.GetSyncType().String(), int64(hs.GetProgress())
	c.emit(func() { c.cb.OnHistorySync(syncType, progress) })
}

// dispatchHistoryTicks passes on how far a message you sent had got, and for a group message not
// yet read by everyone, who had received and read it, so that later receipts can complete the set.
func (c *Client) dispatchHistoryTicks(id string, group bool, wm *waWeb.WebMessageInfo) {
	status := historyStatusName(wm)
	if status != "" {
		c.emit(func() { c.cb.OnMessageStatus(id, status) })
	}
	// a message everyone has read has no set left to complete
	if !group || status == "read_by_all" || status == "played_by_all" {
		return
	}
	for _, receipt := range wm.GetUserReceipt() {
		if receipt.GetUserJID() == "" {
			continue
		}
		kind, at := "read_history", receipt.GetReadTimestamp()
		if at <= 0 {
			kind, at = "delivered_history", receipt.GetReceiptTimestamp()
		}
		if at > 0 {
			who := c.normJIDStr(receipt.GetUserJID())
			c.emit(func() { c.cb.OnReceiptInfo(id, who, kind, at) })
		}
	}
}

// historyStatusName is how far a message you sent had got when the phone wrote the history.
// The answers speak for a whole group, unlike a single member's receipt.
// It is empty when there are no ticks to add.
func historyStatusName(wm *waWeb.WebMessageInfo) string {
	switch wm.GetStatus() {
	case waWeb.WebMessageInfo_DELIVERY_ACK:
		return "delivered_to_all"
	case waWeb.WebMessageInfo_READ:
		return "read_by_all"
	case waWeb.WebMessageInfo_PLAYED:
		return "played_by_all"
	}
	return ""
}

// statusLifetime is how long a status stays visible after it is posted.
const statusLifetime = 24 * time.Hour

// dispatchHistoryStatuses passes on the statuses in a history sync that have not expired yet,
// skipping the ones in seen.
func (c *Client) dispatchHistoryStatuses(messages []*waWeb.WebMessageInfo, seen map[string]bool) {
	cutoff := time.Now().Add(-statusLifetime)
	for _, wm := range messages {
		id := wm.GetKey().GetID()
		if id == "" || seen[id] || time.Unix(int64(wm.GetMessageTimestamp()), 0).Before(cutoff) {
			continue
		}
		evt, err := c.inner.ParseWebMessage(types.StatusBroadcastJID, wm)
		if err != nil {
			c.log.Debugf("Skipping status %s from history: %v", id, err)
			continue
		}
		seen[id] = true
		c.emit(func() { c.dispatchMessage(evt) })
	}
}
