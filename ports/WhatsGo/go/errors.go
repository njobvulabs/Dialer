package engine

import (
	"context"
	"errors"
	"fmt"
	"time"
)

var (
	ErrNotLoggedInLocal = errors.New("E_NOT_LOGGED_IN: not logged in")
	ErrTimeout          = errors.New("E_TIMEOUT: operation timed out")
	ErrUnknownCall      = errors.New("E_UNKNOWN_CALL: unknown or expired call id")
	ErrCallsDisabled    = errors.New("E_CALLS_DISABLED: calls are turned off")
	ErrClosed           = errors.New("E_CLOSED: client closed")
	ErrInvalidJID       = errors.New("E_INVALID_JID: invalid JID")
	ErrQRTimeout        = errors.New("E_QR_TIMEOUT: pairing timed out")
	ErrCancelled        = errors.New("E_CANCELLED: operation cancelled")
)

func (c *Client) requireLogin() error {
	if c.closed.Load() || c.ctx.Err() != nil {
		return ErrClosed
	}
	if c.inner == nil || c.inner.Store == nil || c.inner.Store.ID == nil {
		return ErrNotLoggedInLocal
	}
	return nil
}

func (c *Client) operationContext(timeout time.Duration) (context.Context, context.CancelFunc) {
	return context.WithTimeout(c.ctx, timeout)
}

func stableError(err error) error {
	if err == nil {
		return nil
	}
	if errors.Is(err, context.DeadlineExceeded) {
		return fmt.Errorf("%w: %v", ErrTimeout, err)
	}
	if errors.Is(err, context.Canceled) {
		return fmt.Errorf("%w: %v", ErrCancelled, err)
	}
	return err
}
