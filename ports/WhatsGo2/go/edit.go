package engine

import (
	"fmt"
	"strings"
	"time"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

// keepSentMedia remembers a sent photo or video: editing its caption later means sending
// the same media again with the new text.
func (c *Client) keepSentMedia(messageID string, msg *waE2E.Message) {
	if wrapped := msg.GetDocumentWithCaptionMessage().GetMessage(); wrapped != nil {
		msg = wrapped
	}
	if msg.ImageMessage == nil && msg.VideoMessage == nil && msg.DocumentMessage == nil {
		return
	}
	if source, err := proto.Marshal(msg); err == nil {
		c.sentMedia.Store(messageID, source)
	}
}

// TakeSentMedia returns what EditCaption needs for a photo, video or document that was just sent, once.
// It returns nil for any other message.
func (c *Client) TakeSentMedia(messageID string) []byte {
	if source, ok := c.sentMedia.LoadAndDelete(messageID); ok {
		return source.([]byte)
	}
	return nil
}

func (c *Client) quoteContext(chat types.JID, quotedStanzaID, quotedSenderJid, quotedText string) (*waE2E.ContextInfo, error) {
	if quotedStanzaID == "" || quotedSenderJid == "" {
		return nil, nil
	}
	participant, err := parseJID(quotedSenderJid)
	if err != nil {
		return nil, err
	}
	return &waE2E.ContextInfo{
		StanzaID:      proto.String(quotedStanzaID),
		Participant:   proto.String(c.participantFor(chat, participant).String()),
		QuotedMessage: c.quotedMessage(quotedStanzaID, quotedText),
	}, nil
}

func editedText(text string, quote *waE2E.ContextInfo) *waE2E.Message {
	if quote == nil {
		return &waE2E.Message{Conversation: proto.String(text)}
	}
	return &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String(text), ContextInfo: quote}}
}

// editedCaption copies the photo, video or document in source with a new caption.
func editedCaption(source *waE2E.Message, caption string) (*waE2E.Message, error) {
	if wrapped := source.GetDocumentWithCaptionMessage().GetMessage(); wrapped != nil {
		source = wrapped
	}
	switch {
	case source.GetDocumentMessage() != nil:
		document := proto.Clone(source.GetDocumentMessage()).(*waE2E.DocumentMessage)
		document.Caption = proto.String(caption)
		return documentContent(document), nil
	case source.GetImageMessage() != nil:
		image := proto.Clone(source.GetImageMessage()).(*waE2E.ImageMessage)
		image.Caption = proto.String(caption)
		return &waE2E.Message{ImageMessage: image}, nil
	case source.GetVideoMessage() != nil:
		video := proto.Clone(source.GetVideoMessage()).(*waE2E.VideoMessage)
		video.Caption = proto.String(caption)
		return &waE2E.Message{VideoMessage: video}, nil
	}
	return nil, fmt.Errorf("only photo, video and document captions can be edited")
}

// EditMessage changes the text of a message this account sent. The quoted arguments are
// empty unless the message is a reply.
func (c *Client) EditMessage(chatJid, messageID, text, quotedStanzaID, quotedSenderJid, quotedText string) error {
	if strings.TrimSpace(text) == "" {
		return fmt.Errorf("a message cannot be edited to be empty")
	}
	if err := c.requireLogin(); err != nil {
		return err
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	quote, err := c.quoteContext(chat, quotedStanzaID, quotedSenderJid, quotedText)
	if err != nil {
		return err
	}
	return c.sendEdit(chat, messageID, editedText(text, quote))
}

// EditCaption changes the caption of a photo, video or document this account sent. source
// comes from TakeSentMedia. Messages sent from another device have none, so the media fields
// stored for them are used instead. mediaType is "image", "video" or "document".
func (c *Client) EditCaption(chatJid, messageID, caption string, source []byte, mediaType, fileName string,
	url, directPath string, mediaKey, fileEncSHA256, fileSHA256 []byte, fileLength int64, mimetype string, thumbnail []byte,
	quotedStanzaID, quotedSenderJid, quotedText string) error {
	if strings.TrimSpace(caption) == "" {
		return fmt.Errorf("a caption cannot be edited to be empty")
	}
	if err := c.requireLogin(); err != nil {
		return err
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return err
	}
	original := &waE2E.Message{}
	if len(source) > 0 {
		if err := proto.Unmarshal(source, original); err != nil {
			return err
		}
	} else {
		if len(mediaKey) == 0 || (url == "" && directPath == "") {
			return fmt.Errorf("the original media is not available")
		}
		quote, err := c.quoteContext(chat, quotedStanzaID, quotedSenderJid, quotedText)
		if err != nil {
			return err
		}
		switch mediaType {
		case "document":
			original.DocumentMessage = &waE2E.DocumentMessage{
				URL: proto.String(url), DirectPath: proto.String(directPath), MediaKey: mediaKey,
				FileEncSHA256: fileEncSHA256, FileSHA256: fileSHA256, FileLength: proto.Uint64(uint64(fileLength)),
				Mimetype: proto.String(mimetype), FileName: proto.String(fileName), Title: proto.String(fileName),
				ContextInfo: quote,
			}
		case "video":
			original.VideoMessage = &waE2E.VideoMessage{
				URL: proto.String(url), DirectPath: proto.String(directPath), MediaKey: mediaKey,
				FileEncSHA256: fileEncSHA256, FileSHA256: fileSHA256, FileLength: proto.Uint64(uint64(fileLength)),
				Mimetype: proto.String(mimetype), JPEGThumbnail: thumbnail, ContextInfo: quote,
			}
		default:
			original.ImageMessage = &waE2E.ImageMessage{
				URL: proto.String(url), DirectPath: proto.String(directPath), MediaKey: mediaKey,
				FileEncSHA256: fileEncSHA256, FileSHA256: fileSHA256, FileLength: proto.Uint64(uint64(fileLength)),
				Mimetype: proto.String(mimetype), JPEGThumbnail: thumbnail, ContextInfo: quote,
			}
		}
	}
	content, err := editedCaption(original, caption)
	if err != nil {
		return err
	}
	return c.sendEdit(chat, messageID, content)
}

func (c *Client) sendEdit(chat types.JID, messageID string, content *waE2E.Message) error {
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	if _, err := c.inner.SendMessage(ctx, chat, c.inner.BuildEdit(chat, messageID, content)); err != nil {
		c.log.Errorf("edit failed: %v", err)
		return stableError(err)
	}
	return nil
}

// textOf returns the words of a message: its text, or the caption of its media.
func textOf(message *waE2E.Message) string {
	if wrapped := message.GetDocumentWithCaptionMessage().GetMessage(); wrapped != nil {
		message = wrapped
	}
	for _, text := range []string{
		message.GetConversation(),
		message.GetExtendedTextMessage().GetText(),
		message.GetImageMessage().GetCaption(),
		message.GetVideoMessage().GetCaption(),
		message.GetDocumentMessage().GetCaption(),
	} {
		if text != "" {
			return text
		}
	}
	return ""
}

func (c *Client) dispatchEdit(e *events.Message, messageID string, content *waE2E.Message) {
	text := textOf(content)
	if messageID == "" || text == "" {
		return
	}
	c.cb.OnMessageEdited(c.normJID(e.Info.Chat).String(), messageID, c.normJID(e.Info.Sender).String(),
		e.Info.IsFromMe, text, e.Info.Timestamp.Unix())
}

// dispatchSecretEdit handles an edit that arrives encrypted with the original message's secret.
func (c *Client) dispatchSecretEdit(e *events.Message, secret *waE2E.SecretEncryptedMessage) {
	ctx, cancel := c.operationContext(10 * time.Second)
	defer cancel()
	content, err := c.inner.DecryptSecretEncryptedMessage(ctx, e)
	if err != nil {
		c.log.Warnf("could not read an edited message: %v", err)
		return
	}
	// the decrypted content is either the new message or an edit envelope around it
	if envelope := content.GetEditedMessage().GetMessage(); envelope != nil {
		content = envelope
	}
	if edited := content.GetProtocolMessage().GetEditedMessage(); edited != nil {
		content = edited
	}
	c.dispatchEdit(e, secret.GetTargetMessageKey().GetID(), content)
}
