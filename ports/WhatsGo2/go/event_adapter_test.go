package engine

import (
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"google.golang.org/protobuf/proto"
)

type captureEventSink struct {
	kind int32
	data []byte
}

func (s *captureEventSink) OnEvent(kind int32, data []byte)                { s.kind, s.data = kind, data }
func (s *captureEventSink) OnCallAudioFrame(string, []byte)                {}
func (s *captureEventSink) OnCallVideoFrame(string, string, int64, []byte) {}

func TestProtoEventAdapterMessage(t *testing.T) {
	sink := &captureEventSink{}
	adapter := &protoEventAdapter{sink: sink}
	adapter.OnMessage("chat", "sender", "id", "text", 12, false, "quote", "quoted", "name", "author")
	if sink.kind != int32(enginepb.EventKind_MESSAGE) {
		t.Fatalf("kind = %d", sink.kind)
	}
	var got enginepb.MessageEvent
	if err := proto.Unmarshal(sink.data, &got); err != nil {
		t.Fatal(err)
	}
	if got.ChatJid != "chat" || got.MessageId != "id" || got.QuotedSenderJid != "author" {
		t.Fatalf("message mapping = %+v", &got)
	}
}
