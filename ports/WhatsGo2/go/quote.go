package engine

import (
	"encoding/json"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

// quotedDescriptor is what the app knows about a media message that is being replied to.
type quotedDescriptor struct {
	// Type is image, video, voice, audio, document or sticker, or text for a view-once text.
	Type string `json:"type"`
	// ViewOnce quotes only what kind of view-once message it was. The other fields are ignored.
	ViewOnce bool   `json:"viewOnce"`
	Caption  string `json:"caption"`
	// Source is the message as this phone sent it, from TakeSentMedia. It is empty for others.
	Source        []byte `json:"source"`
	Mimetype      string `json:"mimetype"`
	FileName      string `json:"fileName"`
	Seconds       uint32 `json:"seconds"`
	Waveform      []byte `json:"waveform"`
	Animated      bool   `json:"animated"`
	URL           string `json:"url"`
	DirectPath    string `json:"directPath"`
	MediaKey      []byte `json:"mediaKey"`
	FileEncSHA256 []byte `json:"fileEncSha256"`
	FileSHA256    []byte `json:"fileSha256"`
	FileLength    uint64 `json:"fileLength"`
	// Thumbnail is a small JPEG, or for a sticker a small PNG.
	Thumbnail []byte `json:"thumbnail"`
}

func optionalString(value string) *string {
	if value == "" {
		return nil
	}
	return proto.String(value)
}

func optionalUint64(value uint64) *uint64 {
	if value == 0 {
		return nil
	}
	return proto.Uint64(value)
}

// message rebuilds the quoted message in the form it was sent, which is what the recipient's app
// draws the quote from. It returns nil for a type it doesn't know.
func (d quotedDescriptor) message() *waE2E.Message {
	// first, so that nothing else the descriptor holds can travel with a view-once quote
	if d.ViewOnce {
		return viewOnceQuote(d.Type)
	}
	if sent := d.sentMessage(); sent != nil {
		return sent
	}
	url, path, mimetype := optionalString(d.URL), optionalString(d.DirectPath), optionalString(d.Mimetype)
	length := optionalUint64(d.FileLength)
	switch d.Type {
	case "image":
		return &waE2E.Message{ImageMessage: &waE2E.ImageMessage{
			URL: url, DirectPath: path, MediaKey: d.MediaKey, FileEncSHA256: d.FileEncSHA256,
			FileSHA256: d.FileSHA256, FileLength: length, Mimetype: mimetype,
			Caption: optionalString(d.Caption), JPEGThumbnail: d.Thumbnail,
		}}
	case "video":
		return &waE2E.Message{VideoMessage: &waE2E.VideoMessage{
			URL: url, DirectPath: path, MediaKey: d.MediaKey, FileEncSHA256: d.FileEncSHA256,
			FileSHA256: d.FileSHA256, FileLength: length, Mimetype: mimetype, Seconds: proto.Uint32(d.Seconds),
			Caption: optionalString(d.Caption), JPEGThumbnail: d.Thumbnail,
		}}
	case "voice", "audio":
		return &waE2E.Message{AudioMessage: &waE2E.AudioMessage{
			URL: url, DirectPath: path, MediaKey: d.MediaKey, FileEncSHA256: d.FileEncSHA256,
			FileSHA256: d.FileSHA256, FileLength: length, Mimetype: mimetype, Seconds: proto.Uint32(d.Seconds),
			PTT: proto.Bool(d.Type == "voice"), Waveform: d.Waveform,
		}}
	case "document":
		return documentContent(&waE2E.DocumentMessage{
			URL: url, DirectPath: path, MediaKey: d.MediaKey, FileEncSHA256: d.FileEncSHA256,
			FileSHA256: d.FileSHA256, FileLength: length, Mimetype: mimetype,
			FileName: optionalString(d.FileName), Title: optionalString(d.FileName),
			Caption: optionalString(d.Caption), JPEGThumbnail: d.Thumbnail,
		})
	case "sticker":
		return &waE2E.Message{StickerMessage: &waE2E.StickerMessage{
			URL: url, DirectPath: path, MediaKey: d.MediaKey, FileEncSHA256: d.FileEncSHA256,
			FileSHA256: d.FileSHA256, FileLength: length, Mimetype: mimetype,
			IsAnimated: proto.Bool(d.Animated), PngThumbnail: d.Thumbnail,
		}}
	}
	return nil
}

// viewOnceQuote is a view-once message of the given type with its content left out: no text,
// file address, key, thumbnail or caption. It returns nil for a type it doesn't know.
func viewOnceQuote(kind string) *waE2E.Message {
	switch kind {
	case "image":
		return wrapViewOnceMedia(&waE2E.Message{ImageMessage: &waE2E.ImageMessage{}})
	case "video":
		return wrapViewOnceMedia(&waE2E.Message{VideoMessage: &waE2E.VideoMessage{}})
	case "voice":
		return wrapViewOnceMedia(&waE2E.Message{AudioMessage: &waE2E.AudioMessage{PTT: proto.Bool(true)}})
	case "text":
		return wrapViewOnceText(&waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{}})
	}
	return nil
}

// sentMessage is Source with its current caption and without its own quote.
func (d quotedDescriptor) sentMessage() *waE2E.Message {
	if len(d.Source) == 0 {
		return nil
	}
	source := &waE2E.Message{}
	if proto.Unmarshal(d.Source, source) != nil {
		return nil
	}
	if wrapped := source.GetDocumentWithCaptionMessage().GetMessage(); wrapped != nil {
		source = wrapped
	}
	caption := optionalString(d.Caption)
	switch {
	case source.ImageMessage != nil:
		source.ImageMessage.ContextInfo, source.ImageMessage.Caption = nil, caption
		return &waE2E.Message{ImageMessage: source.ImageMessage}
	case source.VideoMessage != nil:
		source.VideoMessage.ContextInfo, source.VideoMessage.Caption = nil, caption
		return &waE2E.Message{VideoMessage: source.VideoMessage}
	case source.DocumentMessage != nil:
		source.DocumentMessage.ContextInfo, source.DocumentMessage.Caption = nil, caption
		return documentContent(source.DocumentMessage)
	}
	return nil
}

// SetQuotedMessage describes the media message quotedID, as JSON, so that replies to it quote
// the media itself. Without it a reply quotes plain text.
func (c *Client) SetQuotedMessage(quotedID string, descriptor []byte) {
	var d quotedDescriptor
	if quotedID == "" || json.Unmarshal(descriptor, &d) != nil {
		return
	}
	if message := d.message(); message != nil {
		c.quotes.Store(quotedID, message)
	}
}

// quotedMessage is what a reply to quotedID carries: the media described for it, else its text.
func (c *Client) quotedMessage(quotedID, text string) *waE2E.Message {
	if message, ok := c.quotes.Load(quotedID); ok {
		return proto.Clone(message.(*waE2E.Message)).(*waE2E.Message)
	}
	return &waE2E.Message{Conversation: proto.String(text)}
}
