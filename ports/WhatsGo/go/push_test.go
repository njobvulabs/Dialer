package engine

import (
	"context"
	"testing"
	"time"

	"github.com/polymorfa/hypermeow/types/events"
)

func TestPushSyncOutcome(t *testing.T) {
	cases := []struct {
		name   string
		event  interface{}
		done   bool
		failed bool
	}{
		{"offline sync done", &events.OfflineSyncCompleted{}, true, false},
		{"connected", &events.Connected{}, false, false},
		{"keepalive late", &events.KeepAliveTimeout{}, false, false},
		{"socket closed", &events.Disconnected{}, true, true},
		{"replaced", &events.StreamReplaced{}, true, true},
		{"logged out", &events.LoggedOut{}, true, true},
		{"message", &events.Message{}, false, false},
	}
	for _, tc := range cases {
		done, err := pushSyncOutcome(tc.event)
		if done != tc.done || (err != nil) != tc.failed {
			t.Errorf("%s: done=%v err=%v", tc.name, done, err)
		}
	}
}

func TestWaitQuiet(t *testing.T) {
	activity := make(chan struct{})
	stop := make(chan struct{})
	defer close(stop)
	go func() {
		for {
			select {
			case activity <- struct{}{}:
				time.Sleep(5 * time.Millisecond)
			case <-stop:
				return
			}
		}
	}()
	started := time.Now()
	waitQuiet(context.Background(), activity, 50*time.Millisecond, 200*time.Millisecond)
	if elapsed := time.Since(started); elapsed < 200*time.Millisecond {
		t.Errorf("busy stream ended early: %v", elapsed)
	}
	started = time.Now()
	waitQuiet(context.Background(), nil, 20*time.Millisecond, time.Second)
	if elapsed := time.Since(started); elapsed > 500*time.Millisecond {
		t.Errorf("quiet stream waited too long: %v", elapsed)
	}
}
