package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestStickerReactionRoundTrip(t *testing.T) {
	association := &waE2E.MessageAssociation{
		AssociationType:  waE2E.MessageAssociation_STICKER_ANNOTATION.Enum(),
		ParentMessageKey: &waCommon.MessageKey{ID: proto.String("target")},
	}
	sent := stickerReactionContent(association, &waE2E.StickerMessage{}, make([]byte, 32))
	received := &events.Message{Message: sent, RawMessage: sent}
	received.UnwrapRaw()
	if got := stickerReactionTarget(received); got != "target" {
		t.Fatalf("target = %q", got)
	}
	if received.Message.GetStickerMessage() == nil {
		t.Fatal("sticker lost in unwrapping")
	}
}

func TestOrdinaryStickerIsNotAReaction(t *testing.T) {
	e := &events.Message{Message: &waE2E.Message{StickerMessage: &waE2E.StickerMessage{}}}
	if got := stickerReactionTarget(e); got != "" {
		t.Fatalf("target = %q", got)
	}
}
