package engine

import (
	"encoding/json"
	"testing"

	"github.com/polymorfa/hypermeow/types"
)

func TestPrivacyAllowed(t *testing.T) {
	cases := []struct {
		name, value string
		ok          bool
	}{
		{"last", "all", true},
		{"last", "contacts", true},
		{"last", "none", true},
		{"last", "contact_blacklist", false},
		{"online", "match_last_seen", true},
		{"online", "none", false},
		{"groupadd", "contacts", true},
		{"profile", "none", true},
		{"status", "all", true},
		{"readreceipts", "all", false},
		{"nonsense", "all", false},
	}
	for _, tc := range cases {
		if got := privacyAllowed(tc.name, tc.value); got != tc.ok {
			t.Errorf("privacyAllowed(%q, %q) = %v, want %v", tc.name, tc.value, got, tc.ok)
		}
	}
}

func TestPrivacyJSON(t *testing.T) {
	out, err := privacyJSON(types.PrivacySettings{
		LastSeen: types.PrivacySettingContacts, Online: types.PrivacySettingAll,
		Profile: types.PrivacySettingNone, Status: types.PrivacySettingContactBlacklist,
		GroupAdd: types.PrivacySettingAll, ReadReceipts: types.PrivacySettingNone,
	})
	if err != nil {
		t.Fatal(err)
	}
	var got map[string]string
	if err := json.Unmarshal([]byte(out), &got); err != nil {
		t.Fatal(err)
	}
	want := map[string]string{"last": "contacts", "online": "all", "profile": "none", "status": "contact_blacklist", "groupadd": "all"}
	if len(got) != len(want) {
		t.Fatalf("got %v, want %v", got, want)
	}
	for k, v := range want {
		if got[k] != v {
			t.Errorf("%s = %q, want %q", k, got[k], v)
		}
	}
}
