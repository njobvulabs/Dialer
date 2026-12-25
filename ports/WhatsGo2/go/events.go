package engine

import (
	"github.com/polymorfa/hypermeow/proto/waMmsRetry"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

func (c *Client) processEvent(evt interface{}) {
	if state, reason, ok := connectionState(evt); ok {
		c.cb.OnConnectionState(state, reason)
	}
	switch e := evt.(type) {
	case *events.PairSuccess:
		c.log.Infof("pair success, waiting for 515 reconnect + Connected")

	case *events.PairError:
		c.cb.OnError(e.Error.Error())

	case *events.Connected:
		c.cb.OnConnected()
		c.syncOwnNameIfMissing()
		c.processHistory()

	case *events.PushName:
		// your own messages from your phone carry your name: use it until the setting syncs
		if e.NewPushName != "" && c.isOwnJID(e.JID) && c.inner.Store.PushName == "" {
			c.cb.OnOwnName(e.NewPushName)
		}

	case *events.Message:
		c.dispatchMessage(e)

	case *events.UndecryptableMessage:
		if e.IsUnavailable && e.UnavailableType == events.UnavailableTypeViewOnce && !e.Info.IsGroupStatus {
			c.dispatchUnavailableViewOnce(e.Info)
		}

	case *events.NewsletterJoin, *events.NewsletterLeave, *events.NewsletterMuteChange:
		c.cb.OnChannelEvent("changed", "")

	case *events.NewsletterLiveUpdate:
		c.handleChannelLive(e)

	case *events.OfflineSyncPreview:
		c.cb.OnOfflineSyncPreview(int64(e.Total), int64(e.Messages), int64(e.Notifications), int64(e.Receipts))

	case *events.OfflineSyncCompleted:
		c.cb.OnOfflineSyncCompleted(int64(e.Count))

	case *events.Contact:
		name := e.Action.GetFullName()
		if name == "" {
			name = e.Action.GetFirstName()
		}
		if name != "" {
			c.cb.OnContactName(c.normJID(e.JID).String(), name)
		}

	case *events.PushNameSetting:
		name := c.inner.Store.PushName
		c.cb.OnOwnName(name)

	case *events.Picture:
		if c.isOwnJID(e.JID) {
			c.cb.OnOwnAvatarChanged(e.PictureID, e.Remove)
		} else {
			c.cb.OnPictureChanged(c.normJID(e.JID).String(), e.PictureID, e.Remove)
			if e.JID.Server == types.GroupServer {
				c.handleGroupPicture(e)
			}
		}

	case *events.GroupInfo:
		c.handleGroupInfo(e)

	case *events.JoinedGroup:
		c.handleJoinedGroup(e)

	case *events.UserAbout:
		if c.isOwnJID(e.JID) {
			c.cb.OnOwnAbout(e.Status)
		}

	case *events.LoggedOut:
		c.cb.OnLoggedOut(e.Reason.String())

	case *events.MarkChatAsRead:
		if e.Action == nil || !e.Action.GetRead() {
			return
		}
		ts := e.Timestamp.Unix()
		if r := e.Action.GetMessageRange(); r != nil && r.GetLastMessageTimestamp() > 0 {
			ts = r.GetLastMessageTimestamp()
		}
		c.cb.OnChatRead(c.normJID(e.JID).String(), ts)

	case *events.Archive:
		if e.Action != nil {
			c.cb.OnChatState(c.normJID(e.JID).String(), "archive", e.Action.GetArchived(), e.Timestamp.Unix())
		}
	case *events.Pin:
		if e.Action != nil {
			c.cb.OnChatState(c.normJID(e.JID).String(), "pin", e.Action.GetPinned(), e.Timestamp.Unix())
		}

	case *events.DeleteForMe:
		if e.MessageID != "" {
			c.cb.OnChatAction(c.normJID(e.ChatJID).String(), e.MessageID, "delete_message", e.Timestamp.Unix())
		}
	case *events.DeleteChat:
		if !e.FromFullSync {
			c.cb.OnChatAction(c.normJID(e.JID).String(), "", "delete_chat", e.Timestamp.Unix())
		}
	case *events.ClearChat:
		if !e.FromFullSync {
			c.cb.OnChatAction(c.normJID(e.JID).String(), "", "clear_chat", e.Timestamp.Unix())
		}
	case *events.StickerReupload:
		for _, r := range e.Results {
			sticker := r.GetStickerMessage()
			if r.GetMediaUploadResult() != waMmsRetry.MediaRetryNotification_SUCCESS || sticker == nil {
				continue
			}
			c.cb.OnStickerReupload(sticker.GetURL(), sticker.GetDirectPath(), nonNilStickerBytes(sticker.GetMediaKey()),
				nonNilStickerBytes(sticker.GetFileEncSHA256()), nonNilStickerBytes(sticker.GetFileSHA256()),
				int64(sticker.GetFileLength()))
		}
	case *events.MediaRetry:
		if ch, ok := c.mediaRetries.Load(string(e.MessageID)); ok {
			select {
			case ch.(chan *events.MediaRetry) <- e:
			default:
			}
		}

	case *events.Receipt:
		if e.Chat.User == "status" && e.Chat.Server == types.BroadcastServer {
			if e.Type == types.ReceiptTypeRead {
				for _, msgID := range e.MessageIDs {
					c.cb.OnStatusViewed(msgID, c.normJID(e.Sender).String())
				}
			}
			return
		}
		if kind := playedReceiptKind(e.Type, e.IsFromMe); kind != "" {
			for _, msgID := range e.MessageIDs {
				c.cb.OnReceiptInfo(msgID, c.normJID(e.Sender).String(), kind, e.Timestamp.Unix())
			}
		}
		if e.Type == types.ReceiptTypeDelivered || e.Type == types.ReceiptTypeRead || e.Type == types.ReceiptTypeReadSelf {

			status := "delivered"
			switch {
			case e.Type == types.ReceiptTypeReadSelf,
				e.Type == types.ReceiptTypeRead && e.IsFromMe:
				status = "read_self"
			case e.Type == types.ReceiptTypeRead:
				status = "read"
			}
			for _, msgID := range e.MessageIDs {
				c.cb.OnMessageStatus(msgID, status)
				if !e.IsFromMe && (e.Type == types.ReceiptTypeDelivered || e.Type == types.ReceiptTypeRead) {
					kind := "delivered"
					if e.Type == types.ReceiptTypeRead {
						kind = "read"
					}
					c.cb.OnReceiptInfo(msgID, c.normJID(e.Sender).String(), kind, e.Timestamp.Unix())
				}
			}
		}

	case *events.ChatPresence:
		chat := c.normJID(e.Chat).String()
		sender := c.normJID(e.Sender).String()
		state := string(e.State)
		media := string(e.Media)
		c.cb.OnChatPresence(chat, sender, state, media)

	case *events.Presence:
		sender := c.normJID(e.From).String()
		online := !e.Unavailable
		lastSeen := int64(0)
		if !e.LastSeen.IsZero() {
			lastSeen = e.LastSeen.Unix()
		}
		c.cb.OnPresence(sender, online, lastSeen)
	}
}

func (c *Client) handleEvent(evt interface{}) {
	if c.closed.Load() {
		return
	}
	c.emit(func() { c.processEvent(evt) })
}
