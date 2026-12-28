package engine

import (
	"context"
	"errors"
	"fmt"
	"sync/atomic"
	"time"

	wa "github.com/polymorfa/hypermeow"
	waBinary "github.com/polymorfa/hypermeow/binary"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

const (
	pushSyncTimeout  = 45 * time.Second
	pushQuiet        = 800 * time.Millisecond
	pushQuietLimit   = 5 * time.Second
	pushStoreTimeout = 15 * time.Second
)

func (c *Client) RegisterPushToken(token string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	if token == "" {
		return fmt.Errorf("missing push token")
	}
	ctx, cancel := c.operationContext(45 * time.Second)
	defer cancel()
	if err := c.inner.RegisterForPushNotifications(ctx, &wa.FCMPushConfig{Token: token}); err != nil {
		return stableError(err)
	}
	return stableError(c.inner.SetPassive(ctx, false))
}

func (c *Client) SyncForPush(pn string) (int64, error) {
	if err := c.requireLogin(); err != nil {
		return 0, err
	}
	ctx, cancel := c.operationContext(pushSyncTimeout)
	defer cancel()
	refused := c.commits.refused()
	var messages atomic.Int64
	arrived := make(chan struct{}, 1)
	synced := make(chan error, 1)
	handler := c.inner.AddEventHandler(func(evt interface{}) {
		if _, ok := evt.(*events.Message); ok {
			messages.Add(1)
			select {
			case arrived <- struct{}{}:
			default:
			}
			return
		}
		if done, err := pushSyncOutcome(evt); done {
			select {
			case synced <- err:
			default:
			}
		}
	})
	defer c.inner.RemoveEventHandler(handler)

	if !c.inner.IsConnected() {
		c.pushReason.Store(true)
		defer c.pushReason.Store(false)
		if err := c.Reconnect(); err != nil {
			return 0, stableError(err)
		}
		select {
		case err := <-synced:
			if err != nil {
				return messages.Load(), err
			}
		case <-ctx.Done():
			return messages.Load(), stableError(ctx.Err())
		}
	}

	var exchange error
	if pn != "" {
		exchange = c.exchangePushNonce(ctx, pn)
	}
	waitQuiet(ctx, arrived, pushQuiet, pushQuietLimit)
	if !c.waitStored(nil, pushStoreTimeout) || c.commits.refused() != refused {
		return messages.Load(), errors.New("messages were not stored")
	}
	if exchange != nil {
		return messages.Load(), fmt.Errorf("push exchange failed: %w", exchange)
	}
	return messages.Load(), nil
}

func pushSyncOutcome(evt interface{}) (bool, error) {
	if _, ok := evt.(*events.OfflineSyncCompleted); ok {
		return true, nil
	}
	state, reason, ok := connectionState(evt)
	if !ok || state == "connected" || state == "degraded" {
		return false, nil
	}
	return true, fmt.Errorf("sync ended early: %s %s", state, reason)
}

func waitQuiet(ctx context.Context, activity <-chan struct{}, quiet, limit time.Duration) {
	idle := time.NewTimer(quiet)
	defer idle.Stop()
	deadline := time.NewTimer(limit)
	defer deadline.Stop()
	for {
		select {
		case <-activity:
			idle.Reset(quiet)
		case <-idle.C:
			return
		case <-deadline.C:
			return
		case <-ctx.Done():
			return
		}
	}
}

func (c *Client) exchangePushNonce(ctx context.Context, pn string) error {
	internal := c.inner.DangerousInternals()
	response, err := internal.SendIQ(ctx, wa.DangerousInfoQuery{
		Namespace: "urn:xmpp:whatsapp:push",
		Type:      "get",
		To:        types.ServerJID,
		Content:   []waBinary.Node{{Tag: "pn", Content: pn}},
	})
	if err != nil {
		return err
	}
	cat, ok := response.GetOptionalChildByTag("cat")
	if !ok {
		return errors.New("response has no cat element")
	}
	if _, ok := cat.Content.([]byte); !ok {
		return errors.New("unexpected cat content")
	}
	return internal.SendNode(ctx, waBinary.Node{Tag: "ib", Content: []waBinary.Node{{Tag: "cat", Content: cat.Content}}})
}
