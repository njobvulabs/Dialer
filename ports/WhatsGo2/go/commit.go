package engine

import (
	"encoding/binary"
	"os"
	"sync"
	"time"

	"github.com/polymorfa/hypermeow/types/events"
)

// commitEventKind marks, in the event stream, the end of one message's events. Its payload is the
// token the app hands back through ConfirmStored. It is outside the generated EventKind numbers.
const commitEventKind = 1000

// commitTimeout is how long a message waits to be stored before it is left unconfirmed.
const commitTimeout = 60 * time.Second

type commits struct {
	mu      sync.Mutex
	last    int64
	waiting map[int64]chan bool
	// how many markers were answered with "not stored"
	failures int64
}

func (w *commits) refused() int64 {
	w.mu.Lock()
	defer w.mu.Unlock()
	return w.failures
}

func (w *commits) open() (int64, chan bool) {
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.waiting == nil {
		w.waiting = make(map[int64]chan bool)
	}
	w.last++
	done := make(chan bool, 1)
	w.waiting[w.last] = done
	return w.last, done
}

// finish answers a token once; later or unknown tokens are ignored.
func (w *commits) finish(token int64, stored bool) {
	w.mu.Lock()
	defer w.mu.Unlock()
	if done, ok := w.waiting[token]; ok {
		delete(w.waiting, token)
		done <- stored
	}
}

// ConfirmStored says whether everything sent before the token's marker is now on disk.
func (c *Client) ConfirmStored(token int64, stored bool) {
	if !stored {
		c.commits.mu.Lock()
		c.commits.failures++
		c.commits.mu.Unlock()
	}
	c.commits.finish(token, stored)
}

// carriesContent says whether losing the event would lose something a chat shows.
func carriesContent(evt interface{}) bool {
	switch e := evt.(type) {
	case *events.Message:
		return true
	case *events.UndecryptableMessage:
		return e.IsUnavailable && e.UnavailableType == events.UnavailableTypeViewOnce
	}
	return false
}

// handleEventStatus returns false to keep the library from confirming a message to WhatsApp, so it
// is delivered again. For messages it returns only once the app has stored them.
func (c *Client) handleEventStatus(evt interface{}) bool {
	if c.closed.Load() {
		return false
	}
	if !carriesContent(evt) {
		if e, ok := evt.(*events.UndecryptableMessage); ok {
			if err := c.keepFirstSeen(e.Info); err != nil {
				c.log.Warnf("time of an unreadable message could not be kept: %v", err)
			}
		}
		c.handleEvent(evt)
		return true
	}
	id, notice := historyNotice(evt)
	if notice != nil {
		if err := c.keepHistoryNotice(id, notice); err != nil {
			c.log.Warnf("history notice could not be kept: %v", err)
			return false
		}
		defer c.processHistory()
	}
	message, resent := evt.(*events.Message)
	resent = resent && c.restoreFirstSeen(&message.Info)
	stored := c.waitStored(func() { c.processEvent(evt) }, c.commitTimeout)
	if resent && stored {
		_ = os.Remove(c.firstSeenPath(message.Info))
	}
	return stored
}

// waitStored runs before on the event worker, sends a marker behind whatever it and earlier jobs
// emitted, and waits for the app to say that all of it is on disk.
func (c *Client) waitStored(before func(), limit time.Duration) bool {
	token, done := c.commits.open()
	defer c.commits.finish(token, false)
	queued := c.emit(func() {
		sent := false
		defer func() {
			if !sent {
				c.commits.finish(token, false)
			}
		}()
		if before != nil {
			before()
		}
		c.sink.OnEvent(commitEventKind, binary.BigEndian.AppendUint64(nil, uint64(token)))
		sent = true
	})
	if !queued {
		return false
	}
	timeout := time.NewTimer(limit)
	defer timeout.Stop()
	select {
	case stored := <-done:
		return stored
	case <-timeout.C:
		c.log.Warnf("not stored in time; leaving it unconfirmed")
		return false
	case <-c.ctx.Done():
		return false
	}
}
