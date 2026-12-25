package engine

import (
	"bytes"
	"encoding/json"
	"testing"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

func quoted(t *testing.T, d quotedDescriptor) *waE2E.Message {
	t.Helper()
	data, err := json.Marshal(d)
	if err != nil {
		t.Fatal(err)
	}
	c := &Client{}
	c.SetQuotedMessage("id", data)
	return c.quotedMessage("id", "fallback")
}

func TestQuotedVoiceNoteStaysAVoiceNote(t *testing.T) {
	audio := quoted(t, quotedDescriptor{Type: "voice", Seconds: 7, Waveform: []byte{1}}).GetAudioMessage()
	if !audio.GetPTT() || audio.GetSeconds() != 7 || len(audio.GetWaveform()) != 1 {
		t.Fatalf("got %v", audio)
	}
	if quoted(t, quotedDescriptor{Type: "audio"}).GetAudioMessage().GetPTT() {
		t.Fatal("an audio file became a voice note")
	}
}

func TestQuotedMediaKeepsItsThumbnail(t *testing.T) {
	thumb := []byte{1, 2, 3}
	image := quoted(t, quotedDescriptor{Type: "image", Thumbnail: thumb, MediaKey: []byte{4}, URL: "u"}).GetImageMessage()
	if !bytes.Equal(image.GetJPEGThumbnail(), thumb) || image.GetURL() != "u" || image.Caption != nil {
		t.Fatalf("got %v", image)
	}
	video := quoted(t, quotedDescriptor{Type: "video", Thumbnail: thumb, Caption: "c"}).GetVideoMessage()
	if !bytes.Equal(video.GetJPEGThumbnail(), thumb) || video.GetCaption() != "c" {
		t.Fatalf("got %v", video)
	}
	sticker := quoted(t, quotedDescriptor{Type: "sticker", Thumbnail: thumb}).GetStickerMessage()
	if !bytes.Equal(sticker.GetPngThumbnail(), thumb) {
		t.Fatalf("got %v", sticker)
	}
	document := quoted(t, quotedDescriptor{Type: "document", FileName: "a.pdf"}).GetDocumentMessage()
	if document.GetFileName() != "a.pdf" {
		t.Fatalf("got %v", document)
	}
}

func TestQuotedSentMediaDropsItsOwnQuoteAndTakesTheNewCaption(t *testing.T) {
	source, err := proto.Marshal(&waE2E.Message{ImageMessage: &waE2E.ImageMessage{
		Caption: proto.String("old"), JPEGThumbnail: []byte{9},
		ContextInfo: &waE2E.ContextInfo{StanzaID: proto.String("earlier")},
	}})
	if err != nil {
		t.Fatal(err)
	}
	image := quoted(t, quotedDescriptor{Type: "image", Caption: "new", Source: source}).GetImageMessage()
	if image.GetCaption() != "new" || image.ContextInfo != nil || len(image.GetJPEGThumbnail()) != 1 {
		t.Fatalf("got %v", image)
	}
}

func TestQuotedViewOnceCarriesItsKindAndNothingElse(t *testing.T) {
	for kind, want := range map[string]*waE2E.Message{
		"image": {ImageMessage: &waE2E.ImageMessage{ViewOnce: proto.Bool(true)}},
		"video": {VideoMessage: &waE2E.VideoMessage{ViewOnce: proto.Bool(true)}},
		"voice": {AudioMessage: &waE2E.AudioMessage{ViewOnce: proto.Bool(true), PTT: proto.Bool(true)}},
		"text":  {ExtendedTextMessage: &waE2E.ExtendedTextMessage{ViewOnce: proto.Bool(true)}},
	} {
		got := quoted(t, quotedDescriptor{
			Type: kind, ViewOnce: true, Caption: "secret", URL: "u", DirectPath: "p", MediaKey: []byte{1},
			Thumbnail: []byte{2}, Waveform: []byte{3}, Source: []byte{4}, FileName: "f", Seconds: 5,
		})
		envelope := &waE2E.Message{ViewOnceMessageV2: &waE2E.FutureProofMessage{Message: want}}
		if !proto.Equal(got, envelope) {
			t.Fatalf("%s: got %v", kind, got)
		}
	}
}

func TestQuotedTextIsTheFallback(t *testing.T) {
	for _, data := range [][]byte{nil, []byte("not json"), []byte(`{"type":"text"}`)} {
		c := &Client{}
		c.SetQuotedMessage("id", data)
		if got := c.quotedMessage("id", "hello").GetConversation(); got != "hello" {
			t.Fatalf("%q gave %q", data, got)
		}
	}
}

func TestMediaRepliesQuoteTheDescribedMessage(t *testing.T) {
	c := &Client{}
	c.SetQuotedMessage("QUOTED", []byte(`{"type":"voice","seconds":3}`))
	c.SetReplyContext("local", "QUOTED", "123:4@s.whatsapp.net", "")
	ci := c.messageContext(types.NewJID("123", types.DefaultUserServer), "local")
	if ci.GetQuotedMessage().GetAudioMessage().GetSeconds() != 3 {
		t.Fatalf("got %v", ci.GetQuotedMessage())
	}
	// the participant names a person, not one of their devices
	if ci.GetParticipant() != "123@s.whatsapp.net" {
		t.Fatalf("participant = %q", ci.GetParticipant())
	}
}
