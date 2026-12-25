package engine

import (
	"encoding/base64"
	"time"

	"github.com/polymorfa/hypermeow/appstate"
	"github.com/polymorfa/hypermeow/types/events"
)

func nonNilStickerBytes(b []byte) []byte {
	if b == nil {
		return []byte{}
	}
	return b
}

func (c *Client) handleStickerEvent(evt any) {
	if c.closed.Load() {
		return
	}
	e, ok := evt.(*events.AppState)
	if !ok || len(e.Index) == 0 || e.Index[0] != appstate.IndexFavoriteSticker || e.SyncActionValue == nil {
		return
	}
	if len(e.Index) != 2 {
		return
	}
	hash, err := base64.StdEncoding.DecodeString(e.Index[1])
	if err != nil || len(hash) != 32 {
		return
	}
	sa := e.SyncActionValue.GetStickerAction()
	if sa == nil || !sa.GetIsFavorite() {
		return
	}
	c.queue.enqueue(func() {
		c.cb.OnFavoriteSticker(sa.GetURL(), sa.GetDirectPath(), nonNilStickerBytes(sa.GetMediaKey()),
			nonNilStickerBytes(sa.GetFileEncSHA256()),
			int64(sa.GetFileLength()), sa.GetMimetype(), sa.GetIsLottie(),
			int64(sa.GetWidth()), int64(sa.GetHeight()), hash)
	})
}

// RefreshFavoriteStickers reloads the snapshot to repair favorites saved without a plaintext hash.
func (c *Client) RefreshFavoriteStickers() error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.FetchAppState(ctx, appstate.WAPatchRegularLow, true, false))
}
