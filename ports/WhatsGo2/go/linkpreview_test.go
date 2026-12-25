package engine

import (
	"bytes"
	"encoding/json"
	"testing"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

func TestSentPreviewIsReadBack(t *testing.T) {
	sent := &linkPreview{URL: "example.com", Title: "Example", Description: "A site", Thumbnail: []byte{1, 2}}
	msg := withPreview(&waE2E.Message{Conversation: proto.String("see example.com")}, sent)
	if msg.GetConversation() != "" || textOf(msg) != "see example.com" {
		t.Fatalf("text not moved to the extended form: %v", msg)
	}
	got := previewOf(msg.GetExtendedTextMessage())
	if got == nil || got.URL != sent.URL || got.Title != sent.Title || got.Description != sent.Description ||
		!bytes.Equal(got.Thumbnail, sent.Thumbnail) {
		t.Fatalf("got %+v", got)
	}
}

func TestPreviewKeepsTheQuote(t *testing.T) {
	msg := &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{
		Text:        proto.String("https://example.com"),
		ContextInfo: &waE2E.ContextInfo{StanzaID: proto.String("quoted")},
	}}
	msg = withPreview(msg, &linkPreview{URL: "https://example.com", Title: "Example"})
	if msg.GetExtendedTextMessage().GetContextInfo().GetStanzaID() != "quoted" {
		t.Fatal("lost the quote")
	}
}

func TestPreviewForAnotherTextIsLeftOff(t *testing.T) {
	for _, preview := range []*linkPreview{
		nil,
		{URL: "other.com", Title: "Other"},
		{URL: "example.com"},
		{Title: "No link"},
	} {
		msg := withPreview(&waE2E.Message{Conversation: proto.String("see example.com")}, preview)
		if msg.GetConversation() != "see example.com" || msg.ExtendedTextMessage != nil {
			t.Fatalf("%+v changed the message", preview)
		}
	}
}

func TestReceivedPreviewMustMatchTheText(t *testing.T) {
	ext := &waE2E.ExtendedTextMessage{
		Text: proto.String("hello"), MatchedText: proto.String("example.com"), Title: proto.String("Example"),
	}
	if previewOf(ext) != nil {
		t.Fatal("accepted a link that is not in the text")
	}
}

func TestLinkPreviewIsTakenOnce(t *testing.T) {
	c := &Client{}
	c.keepLinkPreview("id", &waE2E.ExtendedTextMessage{
		Text: proto.String("example.com"), MatchedText: proto.String("example.com"), Title: proto.String("Example"),
		JPEGThumbnail: make([]byte, maxPreviewThumbnail+1),
	})
	var got linkPreview
	if err := json.Unmarshal(c.TakeLinkPreview("id"), &got); err != nil || got.Title != "Example" || got.Thumbnail != nil {
		t.Fatalf("got %+v, %v", got, err)
	}
	if c.TakeLinkPreview("id") != nil {
		t.Fatal("returned twice")
	}
}
