package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waWeb"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

func TestHistoryGroupChange(t *testing.T) {
	group := types.NewJID("123", types.GroupServer)
	person := func(j types.JID) groupPerson { return groupPerson{JID: j.String()} }
	stub := func(kind waWeb.WebMessageInfo_StubType, by string, params ...string) *waWeb.WebMessageInfo {
		return &waWeb.WebMessageInfo{
			Key:             &waCommon.MessageKey{ID: proto.String("A1")},
			Participant:     proto.String(by),
			MessageStubType: kind.Enum(), MessageStubParameters: params,
		}
	}
	asha, ben := "1@s.whatsapp.net", "2@s.whatsapp.net"

	got, ok := historyGroupChange(group, stub(waWeb.WebMessageInfo_GROUP_PARTICIPANT_PROMOTE, asha, ben), person)
	if !ok || got.Kind != "promote" || got.Actor.JID != asha || got.Targets[0].JID != ben || !got.Past {
		t.Errorf("promote = %+v", got)
	}
	got, _ = historyGroupChange(group, stub(waWeb.WebMessageInfo_GROUP_PARTICIPANT_ADD, ben, `{"id":"`+ben+`"}`), person)
	if got.Kind != "join" || got.Actor != nil || got.Targets[0].JID != ben {
		t.Errorf("self add = %+v", got)
	}
	got, _ = historyGroupChange(group, stub(waWeb.WebMessageInfo_GROUP_CHANGE_ANNOUNCE, asha, "on"), person)
	if got.Kind != "announce_on" {
		t.Errorf("announce = %+v", got)
	}
	if _, ok := historyGroupChange(group, stub(waWeb.WebMessageInfo_CIPHERTEXT, asha), person); ok {
		t.Error("took an unrelated stub")
	}
	if _, ok := historyGroupChange(types.NewJID("1", types.DefaultUserServer), stub(waWeb.WebMessageInfo_GROUP_CREATE, asha), person); ok {
		t.Error("took a notice outside a group")
	}
}
