package engine

import (
	"path/filepath"
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

func TestMediaPathRejectsTraversal(t *testing.T) {
	root := t.TempDir()
	ref, err := proto.Marshal(&enginepb.MediaRef{MediaType: "image"})
	if err != nil {
		t.Fatal(err)
	}
	for _, name := range []string{"", ".", "..", "../outside", "a/../../outside", "/tmp/outside"} {
		t.Run(name, func(t *testing.T) {
			if _, err := mediaPath(root, name); err == nil {
				t.Fatalf("accepted unsafe media name %q", name)
			}
			c := &Client{mediaDir: root}
			if err := c.DownloadMedia(ref, name); err == nil {
				t.Fatalf("DownloadMedia accepted unsafe media name %q", name)
			}
		})
	}

	got, err := mediaPath(root, "status/safe_1.jpg")
	if err != nil || got != filepath.Join(root, "status", "safe_1.jpg") {
		t.Fatalf("safe media name: path=%q err=%v", got, err)
	}
}

func TestDownloadMediaRejectsInvalidReference(t *testing.T) {
	c := &Client{mediaDir: t.TempDir()}
	for _, ref := range [][]byte{nil, {0xff, 0xff}} {
		if err := c.DownloadMedia(ref, "safe.jpg"); err == nil {
			t.Fatalf("accepted invalid media reference %x", ref)
		}
	}
}

func TestViewOnceMediaEnvelope(t *testing.T) {
	for name, message := range map[string]*waE2E.Message{
		"photo": {ImageMessage: &waE2E.ImageMessage{}},
		"video": {VideoMessage: &waE2E.VideoMessage{}},
	} {
		t.Run(name, func(t *testing.T) {
			encoded, err := proto.Marshal(wrapViewOnceMedia(message))
			if err != nil {
				t.Fatal(err)
			}
			var decoded waE2E.Message
			if err := proto.Unmarshal(encoded, &decoded); err != nil {
				t.Fatal(err)
			}
			if decoded.GetImageMessage() != nil || decoded.GetVideoMessage() != nil {
				t.Fatal("view-once media must not appear outside its envelope")
			}
			inner := decoded.GetViewOnceMessageV2().GetMessage()
			if name == "photo" && !inner.GetImageMessage().GetViewOnce() ||
				name == "video" && !inner.GetVideoMessage().GetViewOnce() {
				t.Fatal("missing view-once media flag")
			}
		})
	}
}

func TestViewOnceVoiceEnvelope(t *testing.T) {
	msg := wrapViewOnceMedia(&waE2E.Message{AudioMessage: &waE2E.AudioMessage{
		PTT: proto.Bool(true), Seconds: proto.Uint32(8), Mimetype: proto.String("audio/ogg; codecs=opus"),
	}})
	encoded, err := proto.Marshal(msg)
	if err != nil {
		t.Fatal(err)
	}
	var decoded waE2E.Message
	if err := proto.Unmarshal(encoded, &decoded); err != nil {
		t.Fatal(err)
	}
	if decoded.GetAudioMessage() != nil {
		t.Fatal("voice note leaked outside its view-once wrapper")
	}
	voice := decoded.GetViewOnceMessageV2().GetMessage().GetAudioMessage()
	if !voice.GetPTT() || !voice.GetViewOnce() || voice.GetSeconds() != 8 {
		t.Fatal("voice note duration or flags were lost")
	}
}

func TestViewOnceTextEnvelope(t *testing.T) {
	for _, original := range []*waE2E.Message{
		{Conversation: proto.String("one-time text")},
		{ExtendedTextMessage: &waE2E.ExtendedTextMessage{
			Text:        proto.String("one-time text"),
			ContextInfo: &waE2E.ContextInfo{StanzaID: proto.String("reply-id")},
		}},
	} {
		wantQuote := original.GetExtendedTextMessage().GetContextInfo().GetStanzaID()
		encoded, err := proto.Marshal(wrapViewOnceText(original))
		if err != nil {
			t.Fatal(err)
		}
		var decoded waE2E.Message
		if err := proto.Unmarshal(encoded, &decoded); err != nil {
			t.Fatal(err)
		}
		if decoded.GetConversation() != "" || decoded.GetExtendedTextMessage() != nil {
			t.Fatal("view-once text leaked outside its wrapper")
		}
		text := decoded.GetViewOnceMessageV2().GetMessage().GetExtendedTextMessage()
		if !text.GetViewOnce() || text.GetText() != "one-time text" || text.GetContextInfo().GetStanzaID() != wantQuote {
			t.Fatal("view-once text or quote was lost")
		}
	}
}
