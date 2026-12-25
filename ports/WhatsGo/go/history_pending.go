package engine

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"slices"
	"sync"
	"time"

	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

// A history sync arrives as a small notice that points to the data. The notice is kept on disk
// until everything in that data has been stored, so closing the app part way loses nothing.

const (
	historyCommitTimeout = 10 * time.Minute
	// how often a part that cannot be downloaded is tried in one run of the app
	historyAttempts = 5
	// the server does not keep history data longer than this
	historyLifetime = 14 * 24 * time.Hour
)

type historyWork struct {
	mu       sync.Mutex
	running  bool
	again    bool
	attempts map[string]int

	// replaced in tests
	download func(context.Context, *waE2E.HistorySyncNotification) (*events.HistorySync, error)
	finished func(context.Context, string, *waE2E.HistorySyncNotification)
}

func historyNotice(evt interface{}) (types.MessageID, *waE2E.HistorySyncNotification) {
	e, ok := evt.(*events.Message)
	// only this account's own phone may point it at history
	if !ok || !e.Info.IsFromMe {
		return "", nil
	}
	return e.Info.ID, e.Message.GetProtocolMessage().GetHistorySyncNotification()
}

// keepHistoryNotice writes the notice to disk before the message carrying it is confirmed.
func (c *Client) keepHistoryNotice(id types.MessageID, notice *waE2E.HistorySyncNotification) error {
	data, err := proto.Marshal(notice)
	if err != nil {
		return err
	}
	if err = os.MkdirAll(c.historyDir, 0o700); err != nil {
		return err
	}
	name := filepath.Base(string(id))
	part := filepath.Join(c.historyDir, name+".part")
	file, err := os.OpenFile(part, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	_, err = file.Write(data)
	err = errors.Join(err, file.Sync(), file.Close())
	if err != nil {
		return err
	}
	return os.Rename(part, filepath.Join(c.historyDir, name+".notice"))
}

// processHistory works through the kept notices, oldest first, one run at a time.
func (c *Client) processHistory() {
	w := &c.history
	w.mu.Lock()
	if w.running {
		w.again = true
		w.mu.Unlock()
		return
	}
	w.running = true
	w.mu.Unlock()

	c.goBackground("history sync", func() {
		done := false
		defer func() {
			// a panic must not leave history stuck until the next start
			if !done {
				w.mu.Lock()
				w.running = false
				w.mu.Unlock()
			}
		}()
		for {
			for _, path := range c.pendingHistory() {
				if c.ctx.Err() != nil {
					break
				}
				c.processHistoryNotice(path)
			}
			w.mu.Lock()
			if !w.again || c.ctx.Err() != nil {
				w.running, w.again, done = false, false, true
				w.mu.Unlock()
				return
			}
			w.again = false
			w.mu.Unlock()
		}
	})
}

func (c *Client) pendingHistory() []string {
	paths, _ := filepath.Glob(filepath.Join(c.historyDir, "*.notice"))
	age := func(path string) time.Time {
		info, err := os.Stat(path)
		if err != nil {
			return time.Time{}
		}
		return info.ModTime()
	}
	slices.SortStableFunc(paths, func(a, b string) int { return age(a).Compare(age(b)) })
	return paths
}

func (c *Client) processHistoryNotice(path string) {
	info, err := os.Stat(path)
	if err != nil {
		return
	}
	data, err := os.ReadFile(path)
	if err != nil {
		c.log.Warnf("history notice could not be read: %v", err)
		return
	}
	var notice waE2E.HistorySyncNotification
	if err = proto.Unmarshal(data, &notice); err != nil || time.Since(info.ModTime()) > historyLifetime {
		c.log.Warnf("dropping a history notice that is damaged or too old")
		_ = os.Remove(path)
		return
	}
	if c.history.attempts == nil {
		c.history.attempts = make(map[string]int)
	}
	if c.history.attempts[path] >= historyAttempts {
		return
	}
	sync, err := c.history.download(c.ctx, &notice)
	if err != nil {
		c.history.attempts[path]++
		c.log.Warnf("history download failed, keeping it for later: %v", err)
		return
	}
	refused := c.commits.refused()
	c.handleHistorySync(sync)
	// an answer of "not stored" to any marker meanwhile may be about this data
	if c.ctx.Err() != nil || !c.waitStored(nil, historyCommitTimeout) || c.commits.refused() != refused {
		c.log.Warnf("history was not stored, keeping it for later")
		return
	}
	id := filepath.Base(path)
	c.history.finished(c.ctx, id[:len(id)-len(".notice")], &notice)
	if err = os.Remove(path); err != nil {
		c.log.Warnf("history notice could not be removed: %v", err)
	}
}

func (c *Client) downloadHistory(ctx context.Context, notice *waE2E.HistorySyncNotification) (*events.HistorySync, error) {
	data, err := c.inner.DownloadHistorySync(ctx, notice, true)
	if err != nil {
		return nil, err
	}
	return &events.HistorySync{Data: data, Notification: notice}, nil
}

// confirmHistory tells the phone the data arrived and removes it from the server.
func (c *Client) confirmHistory(ctx context.Context, id string, notice *waE2E.HistorySyncNotification) {
	if err := c.inner.SendProtocolMessageReceipt(ctx, id, types.ReceiptTypeHistorySync); err != nil {
		c.log.Warnf("history receipt failed: %v", err)
	}
	if notice.GetDirectPath() != "" {
		err := c.inner.DeleteMedia(ctx, wa.MediaHistory, notice.GetDirectPath(), notice.GetFileEncSHA256(), notice.GetEncHandle())
		if err != nil {
			c.log.Warnf("history data could not be removed from the server: %v", err)
		}
	}
}
