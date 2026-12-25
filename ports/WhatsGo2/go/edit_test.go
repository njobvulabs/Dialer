package engine

import (
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestEditedCaptionKeepsTheMedia(t *testing.T) {
	source := &waE2E.Message{ImageMessage: &waE2E.ImageMessage{
		DirectPath: proto.String("/path"), MediaKey: []byte{1}, Caption: proto.String("old"),
	}}
	edited, err := editedCaption(source, "new")
	if err != nil {
		t.Fatal(err)
	}
	if got := edited.GetImageMessage(); got.GetCaption() != "new" || got.GetDirectPath() != "/path" {
		t.Fatalf("unexpected image: %v", got)
	}
	if source.GetImageMessage().GetCaption() != "old" {
		t.Fatal("the source was changed")
	}
	document := documentContent(&waE2E.DocumentMessage{FileName: proto.String("a.pdf"), Caption: proto.String("old")})
	if edited, err := editedCaption(document, "new"); err != nil || textOf(edited) != "new" ||
		edited.GetDocumentWithCaptionMessage().GetMessage().GetDocumentMessage().GetFileName() != "a.pdf" {
		t.Fatalf("document caption edit: %v %v", edited, err)
	}
	if _, err := editedCaption(&waE2E.Message{Conversation: proto.String("text")}, "new"); err == nil {
		t.Fatal("text has no caption to edit")
	}
}

func TestEditedTextKeepsTheQuote(t *testing.T) {
	if got := editedText("new", nil).GetConversation(); got != "new" {
		t.Fatalf("plain text: %q", got)
	}
	reply := editedText("new", &waE2E.ContextInfo{StanzaID: proto.String("quoted")})
	if textOf(reply) != "new" || reply.GetExtendedTextMessage().GetContextInfo().GetStanzaID() != "quoted" {
		t.Fatalf("unexpected reply: %v", reply)
	}
}

func TestOnlyCaptionedDocumentsAreWrapped(t *testing.T) {
	if documentContent(&waE2E.DocumentMessage{}).GetDocumentMessage() == nil {
		t.Fatal("a document without a caption is sent as it is")
	}
	captioned := documentContent(&waE2E.DocumentMessage{Caption: proto.String("notes")})
	if captioned.GetDocumentWithCaptionMessage() == nil || textOf(captioned) != "notes" {
		t.Fatalf("unexpected document: %v", captioned)
	}
}

func TestReceivedEditNamesTheOriginalMessage(t *testing.T) {
	sink := &captureEventSink{}
	c := &Client{cb: &protoEventAdapter{sink: sink}}
	jid := types.NewJID("12345", types.DefaultUserServer)
	event := &events.Message{
		Info: types.MessageInfo{ID: "edit", MessageSource: types.MessageSource{Chat: jid, Sender: jid}},
		RawMessage: c.inner.BuildEdit(jid, "original", &waE2E.Message{
			ImageMessage: &waE2E.ImageMessage{Caption: proto.String("new caption")},
		}),
	}
	c.dispatchMessage(event.UnwrapRaw())
	var got enginepb.MessageEditedEvent
	if sink.kind != int32(enginepb.EventKind_MESSAGE_EDITED) {
		t.Fatalf("event kind = %d", sink.kind)
	}
	if err := proto.Unmarshal(sink.data, &got); err != nil {
		t.Fatal(err)
	}
	if got.MessageId != "original" || got.Text != "new caption" || got.ChatJid != jid.String() {
		t.Fatalf("unexpected edit: %v", &got)
	}
}

func TestDeletedStatusIsPassedOn(t *testing.T) {
	sink := &captureEventSink{}
	c := &Client{cb: &protoEventAdapter{sink: sink}}
	sender := types.NewJID("12345", types.DefaultUserServer)
	c.dispatchMeta(&events.Message{
		Info: types.MessageInfo{MessageSource: types.MessageSource{Chat: types.StatusBroadcastJID, Sender: sender}},
		Message: &waE2E.Message{ProtocolMessage: &waE2E.ProtocolMessage{
			Type: waE2E.ProtocolMessage_REVOKE.Enum(), Key: &waCommon.MessageKey{ID: proto.String("status-id")},
		}},
	})
	var got enginepb.MessageRevokedEvent
	if sink.kind != int32(enginepb.EventKind_MESSAGE_REVOKED) || proto.Unmarshal(sink.data, &got) != nil ||
		got.MessageId != "status-id" || got.ChatJid != types.StatusBroadcastJID.String() {
		t.Fatalf("status deletion was not passed on: %d %v", sink.kind, &got)
	}
}
