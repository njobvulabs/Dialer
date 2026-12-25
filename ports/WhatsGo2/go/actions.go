package engine

import (
	"time"

	"github.com/polymorfa/hypermeow/appstate"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func (c *Client) ArchiveChat(chatJid string, archive bool, lastTs int64) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	ts := time.Now()
	if lastTs > 0 {
		ts = time.Unix(lastTs, 0)
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SendAppState(ctx, appstate.BuildArchive(jid, archive, ts, nil)))
}

func (c *Client) PinChat(chatJid string, pin bool) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SendAppState(ctx, appstate.BuildPin(jid, pin)))
}

func (c *Client) dispatchMessage(e *events.Message) {
	// A status posted to a group must not show up as a message in that group.
	if e.Info.IsGroupStatus {
		return
	}
	c.dispatchContent(e)
	c.dispatchMeta(e)
}

func (c *Client) dispatchMeta(e *events.Message) {
	if e.Message == nil {
		return
	}
	m := e.Message
	if e.Info.Chat.User == "status" && e.Info.Chat.Server == types.BroadcastServer {
		// a contact (or this account elsewhere) deleted a status
		if pm := m.GetProtocolMessage(); pm.GetType() == waE2E.ProtocolMessage_REVOKE && pm.GetKey().GetID() != "" {
			c.cb.OnMessageRevoked(types.StatusBroadcastJID.String(), pm.GetKey().GetID(), c.normJID(e.Info.Sender).String())
		}
		return
	}
	chat := c.normJID(e.Info.Chat).String()

	// Delete for everyone (own revoke from another device, other user, or group admin)
	if pm := m.GetProtocolMessage(); pm != nil && pm.GetType() == waE2E.ProtocolMessage_REVOKE {
		if id := pm.GetKey().GetID(); id != "" {
			c.cb.OnMessageRevoked(chat, id, c.normJID(e.Info.Sender).String())
		}
		return
	}

	// Edited text or caption (own edit from another device, or the sender's)
	if pm := m.GetProtocolMessage(); pm != nil && pm.GetType() == waE2E.ProtocolMessage_MESSAGE_EDIT {
		c.dispatchEdit(e, pm.GetKey().GetID(), pm.GetEditedMessage())
		return
	}
	if secret := m.GetSecretEncryptedMessage(); secret.GetSecretEncType() == waE2E.SecretEncryptedMessage_MESSAGE_EDIT {
		c.dispatchSecretEdit(e, secret)
		return
	}

	if m.GetPollUpdateMessage() != nil {
		c.dispatchPollVote(e)
		return
	}

	// A reaction to a message; an empty emoji takes the reaction away
	if r := m.GetReactionMessage(); r != nil {
		if id := r.GetKey().GetID(); id != "" {
			at := e.Info.Timestamp.Unix()
			if ms := r.GetSenderTimestampMS(); ms > 0 {
				at = ms / 1000
			}
			c.cb.OnMessageReaction(chat, id, c.normJID(e.Info.Sender).String(), e.Info.IsFromMe, r.GetText(), at)
		}
		return
	}

	// Pin / unpin
	if pin := m.GetPinInChatMessage(); pin != nil {
		id := pin.GetKey().GetID()
		if id == "" {
			return
		}
		pinned := pin.GetType() == waE2E.PinInChatMessage_PIN_FOR_ALL
		at := e.Info.Timestamp.Unix()
		var expires int64
		if pinned {
			if d := m.GetMessageContextInfo().GetMessageAddOnDurationInSecs(); d > 0 {
				expires = at + int64(d)
			}
		}
		c.cb.OnMessagePinned(chat, id, pinned, at, expires)
		return
	}

	if isForwardedMsg(m) {
		c.cb.OnMessageForwarded(e.Info.ID)
	}
}

func isForwardedMsg(m *waE2E.Message) bool {
	var ci *waE2E.ContextInfo
	switch {
	case m.GetExtendedTextMessage() != nil:
		ci = m.GetExtendedTextMessage().GetContextInfo()
	case m.GetImageMessage() != nil:
		ci = m.GetImageMessage().GetContextInfo()
	case m.GetVideoMessage() != nil:
		ci = m.GetVideoMessage().GetContextInfo()
	case m.GetAudioMessage() != nil:
		ci = m.GetAudioMessage().GetContextInfo()
	case m.GetDocumentMessage() != nil:
		ci = m.GetDocumentMessage().GetContextInfo()
	}
	return ci.GetIsForwarded()
}

func (c *Client) MarkForwarded(localID string) {
	if localID != "" {
		c.forwardIDs.Store(localID, true)
	}
}

func (c *Client) takeForwarded(localID string) bool {
	if localID == "" {
		return false
	}
	_, ok := c.forwardIDs.LoadAndDelete(localID)
	return ok
}

func forwardContext(forwarded bool) *waE2E.ContextInfo {
	if !forwarded {
		return nil
	}
	return &waE2E.ContextInfo{
		IsForwarded:     proto.Bool(true),
		ForwardingScore: proto.Uint32(1),
	}
}

// replyRef is the message a pending media send quotes.
type replyRef struct{ id, sender, text string }

// SetReplyContext makes the next media send for localID a reply to quotedID.
// Like MarkForwarded, it is consumed by that one send.
func (c *Client) SetReplyContext(localID, quotedID, quotedSenderJid, quotedText string) {
	if localID == "" || quotedID == "" {
		return
	}
	c.replyIDs.Store(localID, replyRef{id: quotedID, sender: quotedSenderJid, text: quotedText})
}

// messageContext builds the ContextInfo for an outgoing media message: the forwarded
// flag and/or the quoted message registered for localID. Returns nil when there is neither.
func (c *Client) messageContext(chat types.JID, localID string) *waE2E.ContextInfo {
	ci := forwardContext(c.takeForwarded(localID))
	if localID == "" {
		return ci
	}
	v, ok := c.replyIDs.LoadAndDelete(localID)
	if !ok {
		return ci
	}
	r := v.(replyRef)
	if ci == nil {
		ci = &waE2E.ContextInfo{}
	}
	ci.StanzaID = proto.String(r.id)
	if p, err := parseJID(r.sender); err == nil && !p.IsEmpty() {
		ci.Participant = proto.String(c.participantFor(chat, p).String())
	}
	ci.QuotedMessage = c.quotedMessage(r.id, r.text)
	return ci
}

func (c *Client) SendForwardedText(chatJid, text string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	msg := &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{
		Text:        proto.String(text),
		ContextInfo: forwardContext(true),
	}}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	sent, err := c.inner.SendMessage(ctx, jid, msg)
	if err != nil {
		c.log.Errorf("forward text failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

func (c *Client) participantFor(chat, sender types.JID) types.JID {
	// a message names a person; this phone's own address also carries its device number
	sender = sender.ToNonAD()
	if sender.IsEmpty() || chat.Server != types.GroupServer || sender.Server != types.DefaultUserServer {
		return sender
	}
	if c.groupAddressing(chat) != types.AddressingModeLID {
		return sender
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	if c.inner.Store != nil && c.inner.Store.LIDs != nil {
		if lid, err := c.inner.Store.LIDs.GetLIDForPN(ctx, sender); err == nil && !lid.IsEmpty() {
			return lid
		}
	}
	return sender
}

// groupAddressing is how a group names its members. Asking needs the connection, which may still
// be coming back when a reply is sent, so it waits for it and remembers the last answer.
func (c *Client) groupAddressing(chat types.JID) types.AddressingMode {
	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetGroupInfo(ctx, chat)
	if err == nil && info != nil {
		c.addressing.Store(chat, info.AddressingMode)
		return info.AddressingMode
	}
	if known, ok := c.addressing.Load(chat); ok {
		return known.(types.AddressingMode)
	}
	return ""
}

func (c *Client) parseTarget(chatJid, senderJid string) (types.JID, types.JID, error) {
	chat, err := parseJID(chatJid)
	if err != nil {
		return chat, types.EmptyJID, err
	}
	sender := types.EmptyJID
	if senderJid != "" {
		sender, err = parseJID(senderJid)
		if err != nil {
			return chat, types.EmptyJID, err
		}
		sender = c.participantFor(chat, sender)
	}
	return chat, sender, nil
}

func (c *Client) DeleteForEveryone(chatJid, senderJid, messageID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	chat, sender, err := c.parseTarget(chatJid, senderJid)
	if err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	sent, err := c.inner.SendMessage(ctx, chat, c.inner.BuildRevoke(chat, sender, messageID))
	if err != nil {
		c.log.Errorf("revoke failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

func (c *Client) PinMessage(chatJid, senderJid, messageID string, pin bool, durationSecs int64) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	chat, sender, err := c.parseTarget(chatJid, senderJid)
	if err != nil {
		return "", err
	}
	t := waE2E.PinInChatMessage_UNPIN_FOR_ALL
	dur := uint32(0)
	if pin {
		t = waE2E.PinInChatMessage_PIN_FOR_ALL
		dur = uint32(durationSecs)
	}
	msg := &waE2E.Message{
		PinInChatMessage: &waE2E.PinInChatMessage{
			Key:               c.inner.BuildMessageKey(chat, sender, messageID),
			Type:              t.Enum(),
			SenderTimestampMS: proto.Int64(time.Now().UnixMilli()),
		},
		MessageContextInfo: &waE2E.MessageContextInfo{
			MessageAddOnDurationInSecs: proto.Uint32(dur),
			MessageAddOnExpiryType:     waE2E.MessageContextInfo_STATIC.Enum(),
		},
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	sent, err := c.inner.SendMessage(ctx, chat, msg)
	if err != nil {
		c.log.Errorf("pin failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}
