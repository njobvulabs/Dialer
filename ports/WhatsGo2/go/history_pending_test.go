package engine

import (
	"context"
	"errors"
	"testing"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/proto/waHistorySync"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func historyMessage(id string, fromMe bool) *events.Message {
	e := &events.Message{Message: &waE2E.Message{ProtocolMessage: &waE2E.ProtocolMessage{
		HistorySyncNotification: &waE2E.HistorySyncNotification{FileLength: proto.Uint64(1)},
	}}}
	e.Info.ID, e.Info.IsFromMe = id, fromMe
	return e
}

func newHistoryClient(t *testing.T) (*Client, *commitSink, *[]string) {
	t.Helper()
	c, sink := newCommitClient(t)
	finished := &[]string{}
	c.history.download = func(context.Context, *waE2E.HistorySyncNotification) (*events.HistorySync, error) {
		kind := waHistorySync.HistorySync_RECENT
		return &events.HistorySync{Data: &waHistorySync.HistorySync{SyncType: &kind}}, nil
	}
	c.history.finished = func(_ context.Context, id string, _ *waE2E.HistorySyncNotification) {
		*finished = append(*finished, id)
	}
	return c, sink, finished
}

func TestHistoryIsConfirmedOnlyAfterItWasStored(t *testing.T) {
	c, sink, finished := newHistoryClient(t)
	_, notice := historyNotice(historyMessage("ABC", true))
	if err := c.keepHistoryNotice("ABC", notice); err != nil {
		t.Fatal(err)
	}
	for _, stored := range []bool{false, true} {
		c.processHistory()
		c.ConfirmStored(await(t, sink.tokens), stored)
		c.background.Wait()
		if stored != (len(*finished) == 1) || stored != (len(c.pendingHistory()) == 0) {
			t.Fatalf("stored=%v finished=%v pending=%v", stored, *finished, c.pendingHistory())
		}
	}
	if (*finished)[0] != "ABC" {
		t.Fatalf("finished = %v", *finished)
	}
}

func TestFailedDownloadKeepsTheNotice(t *testing.T) {
	c, _, finished := newHistoryClient(t)
	c.history.download = func(context.Context, *waE2E.HistorySyncNotification) (*events.HistorySync, error) {
		return nil, errors.New("offline")
	}
	_, notice := historyNotice(historyMessage("ABC", true))
	if err := c.keepHistoryNotice("ABC", notice); err != nil {
		t.Fatal(err)
	}
	c.processHistory()
	c.background.Wait()
	if len(c.pendingHistory()) != 1 || len(*finished) != 0 {
		t.Fatal("the notice was not kept")
	}
}

func TestOnlyOwnPhoneCanSendHistory(t *testing.T) {
	if _, notice := historyNotice(historyMessage("ABC", false)); notice != nil {
		t.Fatal("accepted history from someone else")
	}
}

func TestHistoryNoticeIsOnDiskBeforeItsMessageIsConfirmed(t *testing.T) {
	c, sink, _ := newHistoryClient(t)
	c.history.download = func(context.Context, *waE2E.HistorySyncNotification) (*events.HistorySync, error) {
		return nil, errors.New("offline")
	}
	result := make(chan bool, 1)
	go func() { result <- c.handleEventStatus(historyMessage("ABC", true)) }()
	token := await(t, sink.tokens)
	if len(c.pendingHistory()) != 1 {
		t.Fatal("notice not kept")
	}
	c.ConfirmStored(token, true)
	if !await(t, result) {
		t.Fatal("message not confirmed")
	}
}
