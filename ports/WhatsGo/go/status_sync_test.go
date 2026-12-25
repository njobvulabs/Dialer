package engine

import (
	"testing"
	"time"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/proto/waHistorySync"
	"github.com/polymorfa/hypermeow/proto/waWeb"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

type statusSink struct {
	captureEventSink
	statuses chan string
}

func (s *statusSink) OnEvent(kind int32, data []byte) {
	if kind != int32(enginepb.EventKind_STATUS_MESSAGE) {
		return
	}
	var got enginepb.StatusMessageEvent
	if proto.Unmarshal(data, &got) == nil {
		s.statuses <- got.StatusId
	}
}

func historyStatus(id string, age time.Duration) *waWeb.WebMessageInfo {
	return &waWeb.WebMessageInfo{
		Key: &waCommon.MessageKey{
			RemoteJID:   proto.String("status@broadcast"),
			ID:          proto.String(id),
			Participant: proto.String("15550000002@s.whatsapp.net"),
		},
		MessageTimestamp: proto.Uint64(uint64(time.Now().Add(-age).Unix())),
		Message:          &waE2E.Message{Conversation: proto.String("a status")},
	}
}

func TestHistorySyncPassesOnEveryCurrentStatusOnce(t *testing.T) {
	c := newIdentityTestClient(t)
	own := types.NewADJID("15550000001", 0, 7)
	c.inner.Store.ID = &own
	sink := &statusSink{statuses: make(chan string, 10)}
	c.cb = &protoEventAdapter{sink: sink}

	c.handleHistorySync(&events.HistorySync{Data: &waHistorySync.HistorySync{
		SyncType: waHistorySync.HistorySync_INITIAL_STATUS_V3.Enum(),
		StatusV3Messages: []*waWeb.WebMessageInfo{
			historyStatus("LISTED", time.Minute),
			historyStatus("BOTH", time.Minute),
			historyStatus("EXPIRED", 25*time.Hour),
		},
		Conversations: []*waHistorySync.Conversation{{
			ID: proto.String("status@broadcast"),
			Messages: []*waHistorySync.HistorySyncMsg{
				{Message: historyStatus("BOTH", time.Minute)},
				{Message: historyStatus("CONVERSATION", time.Minute)},
			},
		}},
	}})

	var got []string
	for len(got) < 3 {
		select {
		case id := <-sink.statuses:
			got = append(got, id)
		case <-time.After(2 * time.Second):
			t.Fatalf("statuses = %v, want 3", got)
		}
	}
	select {
	case id := <-sink.statuses:
		t.Fatalf("extra status %s after %v", id, got)
	case <-time.After(200 * time.Millisecond):
	}
	if got[0] != "LISTED" || got[1] != "BOTH" || got[2] != "CONVERSATION" {
		t.Fatalf("statuses = %v", got)
	}
}

func TestStatusReactionReachesOnlyOwnerAndSelf(t *testing.T) {
	own := types.NewJID("15550000001", types.DefaultUserServer)
	owner := types.NewADJID("15550000002", 0, 3)
	got, err := statusReactionParticipants(own, owner)
	if err != nil || len(got) != 2 || got[0] != owner.ToNonAD() || got[1] != own {
		t.Fatalf("participants = %v, %v", got, err)
	}
	for _, bad := range []types.JID{own, types.StatusBroadcastJID, types.NewJID("1203", types.GroupServer), {}} {
		if _, err := statusReactionParticipants(own, bad); err == nil {
			t.Fatalf("accepted %v", bad)
		}
	}
}

func TestStatusReactionNamesTheStatusAndItsOwner(t *testing.T) {
	c := newIdentityTestClient(t)
	own := types.NewADJID("15550000001", 0, 7)
	c.inner.Store.ID = &own
	owner := types.NewJID("15550000002", types.DefaultUserServer)
	reaction := c.inner.BuildReaction(types.StatusBroadcastJID, owner, "STATUS1", "🦄").GetReactionMessage()
	key := reaction.GetKey()
	if reaction.GetText() != "🦄" || key.GetID() != "STATUS1" || key.GetFromMe() ||
		key.GetRemoteJID() != "status@broadcast" || key.GetParticipant() != owner.String() {
		t.Fatalf("reaction = %v", reaction)
	}
}
