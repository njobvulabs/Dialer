package engine

import (
	"testing"
	"time"

	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

var (
	tGroup = types.NewJID("123456", types.GroupServer)
	tMe    = types.NewJID("15550000001", types.DefaultUserServer)
	tAsha  = types.NewJID("15550000002", types.DefaultUserServer)
	tBen   = types.NewJID("15550000003", types.DefaultUserServer)
)

func tPerson(j types.JID) groupPerson { return groupPerson{JID: j.String(), Me: j == tMe} }

func kinds(changes []groupChange) []string {
	out := []string{}
	for _, c := range changes {
		out = append(out, c.Kind)
	}
	return out
}

func TestGroupChangesTellsAddFromJoinAndRemoveFromLeave(t *testing.T) {
	at := time.Unix(1_800_000_000, 0)
	cases := []struct {
		name string
		evt  events.GroupInfo
		want string
	}{
		{"added by someone", events.GroupInfo{Sender: &tAsha, Join: []types.JID{tBen}}, "add"},
		{"joined alone", events.GroupInfo{Sender: &tBen, Join: []types.JID{tBen}}, "join"},
		{"joined by link", events.GroupInfo{Sender: &tBen, JoinReason: "invite", Join: []types.JID{tBen}}, "join_link"},
		{"removed by someone", events.GroupInfo{Sender: &tAsha, Leave: []types.JID{tBen}}, "remove"},
		{"left alone", events.GroupInfo{Sender: &tBen, Leave: []types.JID{tBen}}, "leave"},
		{"left, no sender", events.GroupInfo{Leave: []types.JID{tBen}}, "leave"},
		{"promoted", events.GroupInfo{Sender: &tAsha, Promote: []types.JID{tBen}}, "promote"},
		{"demoted", events.GroupInfo{Sender: &tAsha, Demote: []types.JID{tBen}}, "demote"},
		{"renamed", events.GroupInfo{Sender: &tAsha, Name: &types.GroupName{Name: "Trip"}}, "name"},
		{"admins only", events.GroupInfo{Sender: &tAsha, Announce: &types.GroupAnnounce{IsAnnounce: true}}, "announce_on"},
	}
	for _, tc := range cases {
		evt := tc.evt
		evt.JID, evt.Timestamp = tGroup, at
		got := groupChanges(&evt, tPerson)
		if len(got) != 1 || got[0].Kind != tc.want {
			t.Errorf("%s: got %v, want [%s]", tc.name, kinds(got), tc.want)
		}
	}
}

func TestGroupChangeIDsAreStableAndDistinct(t *testing.T) {
	evt := events.GroupInfo{JID: tGroup, Timestamp: time.Unix(5, 0), Sender: &tAsha, Join: []types.JID{tBen}}
	first, again := groupChanges(&evt, tPerson), groupChanges(&evt, tPerson)
	if first[0].ID != again[0].ID {
		t.Fatalf("same notification got different ids: %s / %s", first[0].ID, again[0].ID)
	}
	evt.Join = []types.JID{tMe}
	if other := groupChanges(&evt, tPerson); other[0].ID == first[0].ID {
		t.Fatalf("different people share id %s", first[0].ID)
	}
}

func TestJoinedGroupChange(t *testing.T) {
	now := time.Unix(900, 0)
	added := &events.JoinedGroup{Sender: &tAsha}
	added.JID = tGroup
	if c, _ := joinedGroupChange(added, tPerson, tPerson(tMe), now); c.Kind != "add" || c.Actor == nil || !c.Targets[0].Me {
		t.Fatalf("added to a group: %+v", c)
	}
	created := &events.JoinedGroup{Type: "new", Sender: &tMe}
	created.JID, created.GroupCreated = tGroup, time.Unix(100, 0)
	if c, at := joinedGroupChange(created, tPerson, tPerson(tMe), now); c.Kind != "created" || at.Unix() != 100 {
		t.Fatalf("created group: %+v at %d", c, at.Unix())
	}
}

func TestPickContactNamePrefersSavedNameAtAnyAddress(t *testing.T) {
	byPhone := types.ContactInfo{PushName: "cool_handle"}
	byLID := types.ContactInfo{FullName: "Asha Rao"}
	if name, saved := pickContactName([]types.ContactInfo{byPhone, byLID}); name != "Asha Rao" || !saved {
		t.Fatalf("got %q saved=%t", name, saved)
	}
	if name, saved := pickContactName([]types.ContactInfo{byPhone}); name != "cool_handle" || saved {
		t.Fatalf("got %q saved=%t", name, saved)
	}
}
