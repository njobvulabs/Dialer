package engine

import (
	"context"
	"fmt"
	"time"

	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/types/events"
)

const loginTimeout = 4 * time.Minute

func (c *Client) beginLogin() (context.Context, func()) {
	c.loginMu.Lock()
	if c.loginCancel != nil {
		c.loginCancel()
	}
	ctx, cancel := context.WithTimeout(c.ctx, loginTimeout)
	c.loginCancel = cancel
	c.loginCtx = ctx
	c.loginMu.Unlock()
	return ctx, func() {
		c.loginMu.Lock()
		if c.loginCtx == ctx {
			c.loginCancel = nil
			c.loginCtx = nil
		}
		c.loginMu.Unlock()
		cancel()
	}
}

// CancelLogin stops a QR or phone-pairing attempt without closing the client.
func (c *Client) CancelLogin() {
	c.loginMu.Lock()
	if c.loginCancel != nil {
		c.loginCancel()
	}
	c.loginCancel = nil
	c.loginCtx = nil
	c.loginMu.Unlock()
}

func loginChannelError(item wa.QRChannelItem) error {
	switch item.Event {
	case "timeout":
		return ErrQRTimeout
	case "err-client-outdated":
		return fmt.Errorf("E_CLIENT_OUTDATED: pairing rejected by server")
	case "err-scanned-without-multidevice":
		return fmt.Errorf("E_PAIRING: enable linked devices and scan again")
	case "error":
		if item.Error != nil {
			return fmt.Errorf("E_PAIRING: %w", item.Error)
		}
		return fmt.Errorf("E_PAIRING: QR channel error")
	default:
		return fmt.Errorf("E_PAIRING: QR channel %s", item.Event)
	}
}

func waitConnected(ctx context.Context, connected <-chan struct{}) error {
	select {
	case <-connected:
		return nil
	case <-ctx.Done():
		return stableError(ctx.Err())
	}
}

func (c *Client) StartQrLogin() error {
	if c.closed.Load() {
		return ErrClosed
	}
	if c.inner.Store.ID != nil {
		return stableError(c.Reconnect())
	}
	ctx, done := c.beginLogin()
	defer done()
	connected := make(chan struct{}, 1)
	handlerID := c.inner.AddEventHandler(func(evt interface{}) {
		if _, ok := evt.(*events.Connected); ok {
			select {
			case connected <- struct{}{}:
			default:
			}
		}
	})
	defer c.inner.RemoveEventHandler(handlerID)
	qr, err := c.inner.GetQRChannel(ctx)
	if err != nil {
		return stableError(err)
	}
	if err = c.inner.Connect(); err != nil {
		return stableError(err)
	}
	for {
		select {
		case <-ctx.Done():
			return stableError(ctx.Err())
		case item, ok := <-qr:
			if !ok {
				return fmt.Errorf("E_PAIRING: QR channel closed")
			}
			switch item.Event {
			case "code":
				code := item.Code
				c.emit(func() { c.cb.OnQrCode(code) })
			case "success":
				return waitConnected(ctx, connected)
			default:
				return loginChannelError(item)
			}
		}
	}
}

func (c *Client) StartPairingLogin(phoneDigits string) error {
	if c.closed.Load() {
		return ErrClosed
	}
	if c.inner.Store.ID != nil {
		return stableError(c.Reconnect())
	}
	ctx, done := c.beginLogin()
	defer done()
	connected := make(chan struct{}, 1)
	paired := make(chan error, 1)
	handlerID := c.inner.AddEventHandler(func(evt interface{}) {
		switch e := evt.(type) {
		case *events.Connected:
			select {
			case connected <- struct{}{}:
			default:
			}
		case *events.PairSuccess:
			select {
			case paired <- nil:
			default:
			}
		case *events.PairError:
			select {
			case paired <- e.Error:
			default:
			}
		}
	})
	defer c.inner.RemoveEventHandler(handlerID)
	if !c.inner.IsConnected() {
		qr, err := c.inner.GetQRChannel(ctx)
		if err != nil {
			return stableError(err)
		}
		if err = c.inner.Connect(); err != nil {
			return stableError(err)
		}
		ready := false
		for !ready {
			select {
			case <-ctx.Done():
				return stableError(ctx.Err())
			case item, ok := <-qr:
				if !ok {
					return fmt.Errorf("E_PAIRING: QR channel closed")
				}
				if item.Event == "code" {
					ready = true
				} else if item.Event != "success" {
					return loginChannelError(item)
				}
			}
		}
	}
	code, err := c.inner.PairPhone(ctx, phoneDigits, true, wa.PairClientChrome, "Chrome (Linux)")
	if err != nil {
		return stableError(err)
	}
	c.emit(func() { c.cb.OnPairingCode(code) })
	select {
	case err = <-paired:
		if err != nil {
			return fmt.Errorf("E_PAIRING: %w", err)
		}
	case <-ctx.Done():
		return stableError(ctx.Err())
	}
	return waitConnected(ctx, connected)
}
