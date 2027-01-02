package engine

import (
	"strings"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

func (c *Client) dispatchUnavailableViewOnce(info types.MessageInfo) {
	if info.ID == "" || info.Chat.IsEmpty() || info.Chat.Server == types.BroadcastServer {
		return
	}
	kind := "media"
	switch info.MediaType {
	case "image":
		kind = "image"
	case "video", "gif":
		kind = "video"
	case "audio", "ptt":
		kind = "voice"
	case "text":
		kind = "text"
	}
	c.cb.OnMediaMessage(
		c.normJID(info.Chat).String(), c.normJID(info.Sender).String(), info.ID, kind+"_once_unavailable", "",
		info.Timestamp.Unix(), info.IsFromMe, "", "", []byte{}, []byte{}, []byte{}, 0, "", []byte{},
		"", "", "", info.PushName, 0,
	)
}

func hasViewOnceEnvelope(msg *waE2E.Message) bool {
	return msg.GetViewOnceMessage() != nil || msg.GetViewOnceMessageV2() != nil || msg.GetViewOnceMessageV2Extension() != nil
}

func (c *Client) dispatchContent(e *events.Message) {
	if e.Info.Chat.User == "status" && e.Info.Chat.Server == types.BroadcastServer {
		c.handleStatusMessage(e)
		return
	}

	c.logMediaPairing(e)
	if isMediaCopy(e) {
		return
	}

	chat := c.normJID(e.Info.Chat)
	sender := c.normJID(e.Info.Sender)
	if invite := e.Message.GetNewsletterAdminInviteMessage(); invite != nil {
		c.cb.OnMessage(chat.String(), sender.String(), e.Info.ID,
			channelInviteText(invite.GetNewsletterName(), invite.GetCaption()),
			e.Info.Timestamp.Unix(), e.Info.IsFromMe, "", "", e.Info.PushName, "")
		return
	}
	if poll := pollCreation(e.Message); poll != nil {
		c.dispatchPoll(e, poll)
		return
	}
	if doc := e.Message.GetDocumentMessage(); doc != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(doc.GetContextInfo())
		c.cb.OnDocumentMessage(
			chat.String(), sender.String(), e.Info.ID, doc.GetCaption(), doc.GetFileName(),
			e.Info.Timestamp.Unix(), e.Info.IsFromMe,
			doc.GetURL(), doc.GetDirectPath(),
			nonNilBytes(doc.GetMediaKey()), nonNilBytes(doc.GetFileEncSHA256()), nonNilBytes(doc.GetFileSHA256()),
			int64(doc.GetFileLength()), doc.GetMimetype(),
			quotedID, quotedText, quotedSender, e.Info.PushName,
		)
		return
	}
	st := e.Message.GetStickerMessage()
	if st == nil {
		st = e.Message.GetAudioStickerMessage().GetMessage().GetStickerMessage()
	}
	if st != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(st.GetContextInfo())
		c.keepStickerSound(e.Info.ID, st.GetAudioMessage())
		if target := stickerReactionTarget(e); target != "" {
			c.cb.OnStickerReaction(chat.String(), target, e.Info.ID, sender.String(), e.Info.Timestamp.Unix(), e.Info.IsFromMe,
				st.GetURL(), st.GetDirectPath(), nonNilBytes(st.GetMediaKey()), nonNilBytes(st.GetFileEncSHA256()), nonNilBytes(st.GetFileSHA256()),
				int64(st.GetFileLength()), st.GetMimetype(), st.GetIsAnimated(), int64(st.GetWidth()), int64(st.GetHeight()))
			return
		}
		c.cb.OnStickerMessage(chat.String(), sender.String(), e.Info.ID, e.Info.Timestamp.Unix(), e.Info.IsFromMe,
			st.GetURL(), st.GetDirectPath(), nonNilBytes(st.GetMediaKey()), nonNilBytes(st.GetFileEncSHA256()), nonNilBytes(st.GetFileSHA256()),
			int64(st.GetFileLength()), st.GetMimetype(), st.GetIsAnimated(), int64(st.GetWidth()), int64(st.GetHeight()),
			quotedID, quotedText, quotedSender, e.Info.PushName)
		return
	}
	if aud := e.Message.GetAudioMessage(); aud != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(aud.GetContextInfo())
		if e.IsViewOnce || aud.GetViewOnce() {
			c.cb.OnMediaMessage(chat.String(), sender.String(), e.Info.ID, "voice_once", "",
				e.Info.Timestamp.Unix(), e.Info.IsFromMe, aud.GetURL(), aud.GetDirectPath(),
				nonNilBytes(aud.GetMediaKey()), nonNilBytes(aud.GetFileEncSHA256()), nonNilBytes(aud.GetFileSHA256()),
				int64(aud.GetFileLength()), aud.GetMimetype(), []byte{},
				quotedID, quotedText, quotedSender, e.Info.PushName, 0)
			return
		}
		c.cb.OnAudioMessage(
			chat.String(), sender.String(), e.Info.ID,
			e.Info.Timestamp.Unix(), e.Info.IsFromMe,
			aud.GetURL(), aud.GetDirectPath(),
			nonNilBytes(aud.GetMediaKey()), nonNilBytes(aud.GetFileEncSHA256()), nonNilBytes(aud.GetFileSHA256()),
			int64(aud.GetFileLength()), aud.GetMimetype(), int64(aud.GetSeconds()), aud.GetPTT(), nonNilBytes(aud.GetWaveform()),
			quotedID, quotedText, quotedSender, e.Info.PushName,
		)
		return
	}

	img := e.Message.GetImageMessage()
	vid := e.Message.GetVideoMessage()

	if img != nil || vid != nil {
		var mediaType, caption, mimetype, url, directPath string
		var mediaKey, fileEncSHA256, fileSHA256, thumbnail []byte
		var fileLength, seconds int64
		var ctxInfo *waE2E.ContextInfo

		if img != nil {
			mediaType = "image"
			caption = img.GetCaption()
			mimetype = img.GetMimetype()
			url = img.GetURL()
			directPath = img.GetDirectPath()
			mediaKey = img.GetMediaKey()
			fileEncSHA256 = img.GetFileEncSHA256()
			fileSHA256 = img.GetFileSHA256()
			fileLength = int64(img.GetFileLength())
			thumbnail = img.GetJPEGThumbnail()
			ctxInfo = img.GetContextInfo()
		} else {
			mediaType = "video"
			caption = vid.GetCaption()
			mimetype = vid.GetMimetype()
			url = vid.GetURL()
			directPath = vid.GetDirectPath()
			mediaKey = vid.GetMediaKey()
			fileEncSHA256 = vid.GetFileEncSHA256()
			fileSHA256 = vid.GetFileSHA256()
			fileLength = int64(vid.GetFileLength())
			seconds = int64(vid.GetSeconds())
			thumbnail = vid.GetJPEGThumbnail()
			ctxInfo = vid.GetContextInfo()
		}

		if e.IsViewOnce || img.GetViewOnce() || vid.GetViewOnce() {
			mediaType += "_once"
			caption, thumbnail = "", nil
		}

		quotedID, quotedText, quotedSender := c.quoteOf(ctxInfo)

		c.cb.OnMediaMessage(
			chat.String(), sender.String(), e.Info.ID,
			mediaType, caption, e.Info.Timestamp.Unix(), e.Info.IsFromMe,
			url, directPath, nonNilBytes(mediaKey), nonNilBytes(fileEncSHA256), nonNilBytes(fileSHA256), fileLength, mimetype, nonNilBytes(thumbnail),
			quotedID, quotedText, quotedSender, e.Info.PushName, seconds,
		)
		return
	}

	if contact := e.Message.GetContactMessage(); contact != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(contact.GetContextInfo())
		c.cb.OnContactMessage(chat.String(), sender.String(), e.Info.ID,
			contact.GetDisplayName(), contact.GetVcard(), e.Info.Timestamp.Unix(), e.Info.IsFromMe,
			quotedID, quotedText, quotedSender, e.Info.PushName)
		return
	}
	if loc := e.Message.GetLocationMessage(); loc != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(loc.GetContextInfo())
		c.cb.OnLocationMessage(chat.String(), sender.String(), e.Info.ID,
			loc.GetDegreesLatitude(), loc.GetDegreesLongitude(), loc.GetName(), loc.GetAddress(), loc.GetURL(),
			e.Info.Timestamp.Unix(), e.Info.IsFromMe, false, 0,
			quotedID, quotedText, quotedSender, e.Info.PushName)
		return
	}
	if loc := e.Message.GetLiveLocationMessage(); loc != nil {
		quotedID, quotedText, quotedSender := c.quoteOf(loc.GetContextInfo())
		expires := e.Info.Timestamp.Unix() + int64(loc.GetTimeOffset())
		c.cb.OnLocationMessage(chat.String(), sender.String(), e.Info.ID,
			loc.GetDegreesLatitude(), loc.GetDegreesLongitude(), "", loc.GetCaption(), "",
			e.Info.Timestamp.Unix(), e.Info.IsFromMe, true, expires,
			quotedID, quotedText, quotedSender, e.Info.PushName)
		return
	}

	text := e.Message.GetConversation()
	quotedID, quotedText, quotedSender := "", "", ""

	if ext := e.Message.GetExtendedTextMessage(); ext != nil {
		if text == "" {
			text = ext.GetText()
		}
		quotedID, quotedText, quotedSender = c.quoteOf(ext.GetContextInfo())
	}

	if text == "" {
		c.logMessageShape(e)
		if e.IsViewOnce || hasViewOnceEnvelope(e.Message) {
			c.dispatchUnavailableViewOnce(e.Info)
			return
		}
		if kind := unsupportedMessageKind(e.Message); kind != "" {
			c.cb.OnUnsupportedMessage(chat.String(), sender.String(), e.Info.ID, kind,
				e.Info.Timestamp.Unix(), e.Info.IsFromMe, "", "", "", e.Info.PushName)
		}
		return
	}
	if e.IsViewOnce || e.Message.GetExtendedTextMessage().GetViewOnce() {
		c.cb.OnMediaMessage(chat.String(), sender.String(), e.Info.ID, "text_once", text,
			e.Info.Timestamp.Unix(), e.Info.IsFromMe, "", "", []byte{}, []byte{}, []byte{}, 0, "", []byte{},
			quotedID, quotedText, quotedSender, e.Info.PushName, 0)
		return
	}
	// before the message, so the app finds it while handling the message
	c.keepLinkPreview(e.Info.ID, e.Message.GetExtendedTextMessage())
	c.cb.OnMessage(
		chat.String(),
		sender.String(),
		e.Info.ID,
		text,
		e.Info.Timestamp.Unix(),
		e.Info.IsFromMe,
		quotedID,
		quotedText,
		e.Info.PushName,
		quotedSender,
	)
}

func unsupportedMessageKind(msg *waE2E.Message) string {
	switch {
	case msg.GetContactMessage() != nil:
		return "contact"
	case msg.GetContactsArrayMessage() != nil:
		return "contacts"
	case msg.GetLocationMessage() != nil:
		return "location"
	case msg.GetLiveLocationMessage() != nil:
		return "live_location"
	case msg.GetButtonsMessage() != nil, msg.GetTemplateMessage() != nil, msg.GetInteractiveMessage() != nil, msg.GetListMessage() != nil:
		return "interactive"
	case msg.GetPollCreationMessage() != nil || msg.GetPollCreationMessageV2() != nil || msg.GetPollCreationMessageV3() != nil:
		return "poll"
	case msg.GetReactionMessage() != nil || msg.GetEncReactionMessage() != nil:
		return "reaction"
	case msg.GetProtocolMessage() != nil:
		return "protocol"
	default:
		return "unknown"
	}
}

func nonNilBytes(value []byte) []byte {
	if value == nil {
		return []byte{}
	}
	return value
}

func quotedPreview(message *waE2E.Message) string {
	if message == nil || hasViewOnceEnvelope(message) || message.GetExtendedTextMessage().GetViewOnce() ||
		message.GetImageMessage().GetViewOnce() || message.GetVideoMessage().GetViewOnce() {
		return ""
	}
	if text := message.GetConversation(); text != "" {
		return text
	}
	if text := message.GetExtendedTextMessage().GetText(); text != "" {
		return text
	}
	if text := message.GetImageMessage().GetCaption(); text != "" {
		return text
	}
	if text := message.GetVideoMessage().GetCaption(); text != "" {
		return text
	}
	if text := message.GetDocumentMessage().GetCaption(); text != "" {
		return text
	}
	return ""
}

func (c *Client) quoteOf(info *waE2E.ContextInfo) (id, text, sender string) {
	if info == nil {
		return "", "", ""
	}
	return info.GetStanzaID(), quotedPreview(info.GetQuotedMessage()), c.normJIDStr(info.GetParticipant())
}

func (c *Client) handleStatusMessage(e *events.Message) {
	img := e.Message.GetImageMessage()
	vid := e.Message.GetVideoMessage()
	ext := e.Message.GetExtendedTextMessage()
	aud := e.Message.GetAudioMessage()

	var mediaType, text, mimetype, url, directPath string
	var mediaKey, fileEncSHA256, fileSHA256, thumbnail []byte
	var fileLength int64
	var bgColor int64 = 0xFF000000

	if img != nil {
		mediaType = "image"
		text = img.GetCaption()
		mimetype = img.GetMimetype()
		url = img.GetURL()
		directPath = img.GetDirectPath()
		mediaKey = img.GetMediaKey()
		fileEncSHA256 = img.GetFileEncSHA256()
		fileSHA256 = img.GetFileSHA256()
		fileLength = int64(img.GetFileLength())
		thumbnail = img.GetJPEGThumbnail()
	} else if vid != nil {
		mediaType = "video"
		text = vid.GetCaption()
		mimetype = vid.GetMimetype()
		url = vid.GetURL()
		directPath = vid.GetDirectPath()
		mediaKey = vid.GetMediaKey()
		fileEncSHA256 = vid.GetFileEncSHA256()
		fileSHA256 = vid.GetFileSHA256()
		fileLength = int64(vid.GetFileLength())
		thumbnail = vid.GetJPEGThumbnail()
	} else if aud != nil {
		mediaType = "voice"
		mimetype = aud.GetMimetype()
		url = aud.GetURL()
		directPath = aud.GetDirectPath()
		mediaKey = aud.GetMediaKey()
		fileEncSHA256 = aud.GetFileEncSHA256()
		fileSHA256 = aud.GetFileSHA256()
		fileLength = int64(aud.GetFileLength())
		if argb := aud.GetBackgroundArgb(); argb != 0 {
			bgColor = int64(argb)
		}
	} else if ext != nil {
		mediaType = "text"
		text = ext.GetText()
		if argb := ext.GetBackgroundArgb(); argb != 0 {
			bgColor = int64(argb)
		}
	} else if conv := e.Message.GetConversation(); conv != "" {
		mediaType = "text"
		text = conv
	} else {
		return
	}

	if mediaKey == nil {
		mediaKey = []byte{}
	}
	if fileEncSHA256 == nil {
		fileEncSHA256 = []byte{}
	}
	if fileSHA256 == nil {
		fileSHA256 = []byte{}
	}
	if thumbnail == nil {
		thumbnail = []byte{}
	}

	c.cb.OnStatusMessage(
		e.Info.ID,
		c.normJID(e.Info.Sender).String(),
		e.Info.PushName,
		e.Info.Timestamp.Unix(),
		e.Info.IsFromMe,
		mediaType, text, bgColor,
		url, directPath, mediaKey, fileEncSHA256, fileSHA256, fileLength, mimetype, thumbnail,
	)
}

// channelInvitePrefix marks a message text the app writes out in the person's language.
const channelInvitePrefix = "\x00channel_admin_invite\x00"

// channelInviteText carries an invitation to help run a channel: its name and the sender's note.
func channelInviteText(name, caption string) string {
	return channelInvitePrefix + strings.ReplaceAll(name, "\x00", "") + "\x00" + strings.ReplaceAll(caption, "\x00", "")
}
