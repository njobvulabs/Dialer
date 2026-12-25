package engine

import (
	"context"
	"errors"
	"reflect"
	"testing"

	"github.com/polymorfa/hypermeow/types/events"
)

type recordingCallback struct {
	loginCallback
	seen []string
}

func (r *recordingCallback) OnConnectionState(state, reason string) {
	r.seen = append(r.seen, "state:"+state)
}
func (r *recordingCallback) OnConnected()              { r.seen = append(r.seen, "connected") }
func (r *recordingCallback) OnLoggedOut(reason string) { r.seen = append(r.seen, "logged_out") }

func TestConnectionEventsKeepQueueOrder(t *testing.T) {
	recorder := &recordingCallback{}
	c := &Client{cb: recorder, queue: newEventQueue(), workerDone: make(chan struct{})}
	go c.worker()
	c.handleEvent(&events.Connected{})
	c.handleEvent(&events.Disconnected{})
	c.handleEvent(&events.LoggedOut{Reason: events.ConnectFailureLoggedOut})
	c.queue.close()
	<-c.workerDone
	want := []string{"state:connected", "connected", "state:disconnected", "state:logged_out", "logged_out"}
	if !reflect.DeepEqual(recorder.seen, want) {
		t.Fatalf("callback order = %v, want %v", recorder.seen, want)
	}
}

func TestConnectionStateMapping(t *testing.T) {
	for _, test := range []struct {
		event any
		state string
	}{
		{&events.StreamReplaced{}, "disconnected"},
		{&events.TemporaryBan{}, "banned"},
		{&events.ConnectFailure{}, "connection_failed"},
		{&events.ClientOutdated{}, "client_outdated"},
		{&events.KeepAliveTimeout{}, "degraded"},
		{&events.KeepAliveRestored{}, "connected"},
		{&events.StreamError{}, "connection_failed"},
	} {
		state, _, ok := connectionState(test.event)
		if !ok || state != test.state {
			t.Errorf("%T => %q, %v", test.event, state, ok)
		}
	}
}

func TestStableContextErrors(t *testing.T) {
	if !errors.Is(stableError(context.DeadlineExceeded), ErrTimeout) {
		t.Fatal("deadline not mapped")
	}
	if !errors.Is(stableError(context.Canceled), ErrCancelled) {
		t.Fatal("cancel not mapped")
	}
}
