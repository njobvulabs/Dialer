package engine

import (
	"testing"
	"time"
)

func TestEventQueueProducerDoesNotWaitForWorker(t *testing.T) {
	q := newEventQueue()
	done := make(chan struct{})
	go func() {
		for range 10000 {
			q.enqueue(func() {})
		}
		close(done)
	}()
	select {
	case <-done:
	case <-time.After(2 * time.Second):
		t.Fatal("event producer blocked without a worker")
	}
	q.mu.Lock()
	count := len(q.jobs)
	q.mu.Unlock()
	if count != 10000 {
		t.Fatalf("queued %d events, want 10000", count)
	}
	q.close()
}

func TestEventQueueCloseDrainsAcceptedEvents(t *testing.T) {
	q := newEventQueue()
	for i := 0; i < 3; i++ {
		q.enqueue(func() {})
	}
	q.close()
	if q.enqueue(func() {}) {
		t.Fatal("accepted event after close")
	}
	for i := 0; i < 3; i++ {
		if _, ok := q.pop(); !ok {
			t.Fatalf("lost event %d", i)
		}
	}
	if _, ok := q.pop(); ok {
		t.Fatal("queue should be drained")
	}
}
