package engine

import (
	"testing"
	"time"
)

func TestDecideRing(t *testing.T) {
	now := time.Unix(1_800_000_000, 0)
	fresh := now.Add(-5 * time.Second)
	stale := now.Add(-10 * time.Minute)
	cases := []struct {
		name                     string
		at                       time.Time
		group, groupChat, listed bool
		state                    string
		want                     bool
	}{
		{"fresh 1:1 call rings", fresh, false, false, false, "", true},
		{"unknown offer time rings", time.Time{}, false, false, false, "", true},
		{"offline-synced 1:1 call is only logged", stale, false, false, false, "", false},
		{"offline-synced group call is only logged", stale, true, true, true, "ringing", false},
		{"ad-hoc group call rings", fresh, true, false, false, "", true},
		{"group chat call that rings us rings", fresh, true, true, true, "ringing", true},
		{"group voice chat without us in the roster is silent", fresh, true, true, false, "", false},
		{"group voice chat with us not being rung is silent", fresh, true, true, true, "connected", false},
	}
	for _, tc := range cases {
		if got := decideRing(now, tc.at, tc.group, tc.groupChat, tc.listed, tc.state); got != tc.want {
			t.Errorf("%s: got %t, want %t", tc.name, got, tc.want)
		}
	}
}
