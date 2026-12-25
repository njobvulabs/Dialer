package engine

import (
	"bytes"
	"encoding/base64"
	"testing"

	pb "github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/appstate"
	"github.com/polymorfa/hypermeow/proto/waSyncAction"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestFavoriteStickerSyncCarriesPlaintextHash(t *testing.T) {
	hash := bytes.Repeat([]byte{42}, 32)
	sink := &captureEventSink{}
	c := &Client{queue: newEventQueue(), cb: &protoEventAdapter{sink: sink}}
	c.handleStickerEvent(&events.AppState{
		Index: []string{appstate.IndexFavoriteSticker, base64.StdEncoding.EncodeToString(hash)},
		SyncActionValue: &waSyncAction.SyncActionValue{StickerAction: &waSyncAction.StickerAction{
			IsFavorite: proto.Bool(true), FileEncSHA256: []byte{1, 2},
		}},
	})
	job, ok := c.queue.pop()
	if !ok {
		t.Fatal("missing favorite event")
	}
	job()
	var event pb.FavoriteStickerEvent
	if err := proto.Unmarshal(sink.data, &event); err != nil {
		t.Fatal(err)
	}
	if sink.kind != int32(pb.EventKind_FAVORITE_STICKER) || !bytes.Equal(event.FileSha256, hash) {
		t.Fatalf("favorite event lost hash: %v", &event)
	}
}
