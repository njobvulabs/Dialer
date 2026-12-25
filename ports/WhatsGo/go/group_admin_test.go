package engine

import (
	"errors"
	"strings"
	"testing"

	whatsmeow "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/types"
)

func TestMemberAddressUsesTheGroupsOwnAddress(t *testing.T) {
	phone := types.NewJID("15550000002", types.DefaultUserServer)
	lid := types.NewJID("99887766", types.HiddenUserServer)
	members := []types.GroupParticipant{{JID: lid, LID: lid, PhoneNumber: phone}}
	same := func(j types.JID) types.JID { return j }

	if got := memberAddress(members, phone, same); got != lid {
		t.Fatalf("phone number should resolve to the LID the group uses, got %s", got)
	}
	// a LID only known through the stored LID-to-phone mapping
	onlyLID := []types.GroupParticipant{{JID: lid, LID: lid}}
	norm := func(j types.JID) types.JID {
		if j == lid {
			return phone
		}
		return j
	}
	if got := memberAddress(onlyLID, phone, norm); got != lid {
		t.Fatalf("mapped LID not found, got %s", got)
	}
	stranger := types.NewJID("15550000009", types.DefaultUserServer)
	if got := memberAddress(members, stranger, same); got != stranger {
		t.Fatalf("unknown person should be passed through, got %s", got)
	}
}

func TestMemberFailuresKeepsOnlyErrors(t *testing.T) {
	ok := types.NewJID("15550000002", types.DefaultUserServer)
	private := types.NewJID("15550000003", types.DefaultUserServer)
	got := memberFailures([]types.GroupParticipant{
		{JID: ok, PhoneNumber: ok},
		{JID: private, PhoneNumber: private, Error: 403},
	}, func(j types.JID) types.JID { return j })
	if len(got) != 1 || got[0].JID != private.String() || got[0].Code != 403 {
		t.Fatalf("got %+v", got)
	}
}

func TestCleanGroupName(t *testing.T) {
	if name, err := cleanGroupName("  Trip  "); err != nil || name != "Trip" {
		t.Fatalf("got %q, %v", name, err)
	}
	for _, bad := range []string{"", "   ", strings.Repeat("é", 101)} {
		if _, err := cleanGroupName(bad); !errors.Is(err, ErrBadGroupName) {
			t.Errorf("%q accepted", bad)
		}
	}
	if _, err := cleanGroupName(strings.Repeat("é", 100)); err != nil {
		t.Errorf("100 characters rejected: %v", err)
	}
}

func TestGroupErrorMarksRefusals(t *testing.T) {
	for _, refusal := range []error{whatsmeow.ErrIQNotAuthorized, whatsmeow.ErrIQForbidden, whatsmeow.ErrNotInGroup} {
		if err := groupError(refusal); !errors.Is(err, ErrNotAllowed) || !strings.HasPrefix(err.Error(), "E_NOT_ALLOWED") {
			t.Errorf("%v mapped to %v", refusal, err)
		}
	}
	if groupError(nil) != nil {
		t.Error("nil should stay nil")
	}
}

func TestGroupSettingsNeedAGroupJID(t *testing.T) {
	if _, err := parseGroupJID("15550000002@s.whatsapp.net"); !errors.Is(err, ErrInvalidJID) {
		t.Fatalf("person accepted as a group: %v", err)
	}
}
