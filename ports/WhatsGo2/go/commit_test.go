package engine

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/binary"
	"path/filepath"
	"testing"
	"time"

	"github.com/polymorfa/hypermeow/proto/waAdv"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

type commitSink struct{ tokens chan int64 }

func (s *commitSink) OnEvent(kind int32, payload []byte) {
	if kind == commitEventKind {
		s.tokens <- int64(binary.BigEndian.Uint64(payload))
	}
}
func (s *commitSink) OnCallAudioFrame(string, []byte)                {}
func (s *commitSink) OnCallVideoFrame(string, string, int64, []byte) {}

func newCommitClient(t *testing.T) (*Client, *commitSink) {
	t.Helper()
	sink := &commitSink{tokens: make(chan int64, 8)}
	dir := t.TempDir()
	c, err := NewClient(filepath.Join(dir, "engine.db"), dir, sink, false)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(c.Close)
	return c, sink
}

func handle(c *Client) chan bool {
	result := make(chan bool, 1)
	go func() { result <- c.handleEventStatus(&events.Message{}) }()
	return result
}

func await[T any](t *testing.T, ch chan T) T {
	t.Helper()
	select {
	case v := <-ch:
		return v
	case <-time.After(5 * time.Second):
		t.Fatal("timed out")
		panic("unreachable")
	}
}

func TestMessageIsConfirmedOnlyAfterTheAppStoredIt(t *testing.T) {
	c, sink := newCommitClient(t)
	for _, stored := range []bool{true, false} {
		result := handle(c)
		token := await(t, sink.tokens)
		select {
		case <-result:
			t.Fatal("returned before the app answered")
		case <-time.After(50 * time.Millisecond):
		}
		c.ConfirmStored(token, stored)
		if got := await(t, result); got != stored {
			t.Fatalf("handler = %v, want %v", got, stored)
		}
		c.ConfirmStored(token, true) // a late answer is ignored
	}
}

func TestNoAnswerLeavesTheMessageUnconfirmed(t *testing.T) {
	c, _ := newCommitClient(t)
	c.commitTimeout = 20 * time.Millisecond
	if await(t, handle(c)) {
		t.Fatal("confirmed without an answer")
	}
}

func TestClosingLeavesTheMessageUnconfirmed(t *testing.T) {
	c, sink := newCommitClient(t)
	result := handle(c)
	await(t, sink.tokens)
	c.Close()
	if await(t, result) || c.handleEventStatus(&events.Message{}) {
		t.Fatal("confirmed while closing")
	}
}

func TestOtherEventsDoNotWait(t *testing.T) {
	c, _ := newCommitClient(t)
	if !c.handleEventStatus(&events.OfflineSyncCompleted{}) {
		t.Fatal("an ordinary event was refused")
	}
}

// A redelivered message can only be read again from the library's buffer.
func TestDecryptedBufferWorksWithOurDatabase(t *testing.T) {
	c, _ := newCommitClient(t)
	if !c.inner.SynchronousAck || !c.inner.EnableDecryptedEventBuffer {
		t.Fatal("durable receiving is off")
	}
	device := c.inner.Store
	jid := types.NewJID("100", types.DefaultUserServer)
	device.ID = &jid
	device.Account = &waAdv.ADVSignedDeviceIdentity{
		Details: []byte{1}, AccountSignature: make([]byte, 64),
		AccountSignatureKey: make([]byte, 32), DeviceSignature: make([]byte, 64),
	}
	ctx := context.Background()
	if err := device.Save(ctx); err != nil {
		t.Fatal(err)
	}
	hash, plain := sha256.Sum256([]byte("cipher")), []byte("plain")
	err := device.EventBuffer.DoDecryptionTxn(ctx, func(ctx context.Context) error {
		return device.EventBuffer.PutBufferedEvent(ctx, hash, plain, time.Now())
	})
	if err != nil {
		t.Fatal(err)
	}
	event, err := device.EventBuffer.GetBufferedEvent(ctx, hash)
	if err != nil || event == nil || !bytes.Equal(event.Plaintext, plain) {
		t.Fatalf("buffered event = %v, %v", event, err)
	}
	if err := device.EventBuffer.ClearBufferedEventPlaintext(ctx, hash); err != nil {
		t.Fatal(err)
	}
	event, err = device.EventBuffer.GetBufferedEvent(ctx, hash)
	if err != nil || event == nil || event.Plaintext != nil {
		t.Fatalf("cleared event = %v, %v", event, err)
	}
}
