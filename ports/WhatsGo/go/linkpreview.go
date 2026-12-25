package engine

import (
	"encoding/json"
	"strings"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// Thumbnails larger than this are dropped: the app keeps them in its message database.
const maxPreviewThumbnail = 100 * 1024

// linkPreview is the card shown with a link. URL is the link exactly as written in the text.
type linkPreview struct {
	URL         string `json:"url"`
	Title       string `json:"title"`
	Description string `json:"description"`
	Thumbnail   []byte `json:"thumbnail,omitempty"`
}

// previewOf returns the link preview carried by a text message, or nil when it has none.
func previewOf(ext *waE2E.ExtendedTextMessage) *linkPreview {
	url, title := ext.GetMatchedText(), strings.TrimSpace(ext.GetTitle())
	if url == "" || title == "" || !strings.Contains(ext.GetText(), url) {
		return nil
	}
	preview := &linkPreview{URL: url, Title: title, Description: ext.GetDescription()}
	if thumbnail := ext.GetJPEGThumbnail(); len(thumbnail) <= maxPreviewThumbnail {
		preview.Thumbnail = thumbnail
	}
	return preview
}

// withPreview attaches preview to a text message that is about to be sent. It does nothing when
// the preview has no title or its link is not in the text.
func withPreview(msg *waE2E.Message, preview *linkPreview) *waE2E.Message {
	if preview == nil || preview.URL == "" || preview.Title == "" {
		return msg
	}
	text := textOf(msg)
	if !strings.Contains(text, preview.URL) {
		return msg
	}
	// only the extended text form can carry a preview
	if msg.ExtendedTextMessage == nil {
		msg = &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String(text)}}
	}
	ext := msg.ExtendedTextMessage
	ext.MatchedText = proto.String(preview.URL)
	ext.Title = proto.String(preview.Title)
	ext.Description = proto.String(preview.Description)
	if len(preview.Thumbnail) > 0 {
		ext.JPEGThumbnail = preview.Thumbnail
	}
	return msg
}

// keepLinkPreview holds a received message's preview until the app collects it.
func (c *Client) keepLinkPreview(messageID string, ext *waE2E.ExtendedTextMessage) {
	preview := previewOf(ext)
	if preview == nil {
		return
	}
	if data, err := json.Marshal(preview); err == nil {
		c.linkPreviews.Store(messageID, data)
	}
}

// TakeLinkPreview returns the link preview of a text message that was just received, once, as
// JSON with "url", "title", "description" and a base64 "thumbnail". It returns nil when the
// message has no preview.
func (c *Client) TakeLinkPreview(messageID string) []byte {
	if data, ok := c.linkPreviews.LoadAndDelete(messageID); ok {
		return data.([]byte)
	}
	return nil
}

// SendTextWithPreview sends a text with a card for the link url, which must appear in the text.
// The quoted arguments, mentionsCSV and thumbnail may be empty.
func (c *Client) SendTextWithPreview(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, mentionsCSV,
	url, title, description string, thumbnail []byte) (string, error) {
	var mentions []string
	if mentionsCSV != "" {
		mentions = mentionedJIDs(mentionsCSV)
	}
	return c.sendText(chatJid, text, quotedStanzaID, quotedSenderJid, quotedText, false, mentions,
		&linkPreview{URL: url, Title: title, Description: description, Thumbnail: thumbnail})
}
