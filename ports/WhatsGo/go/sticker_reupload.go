package engine

import (
	"encoding/hex"
	"fmt"
	"strings"
	"time"
)

func (c *Client) RequestStickerReupload(hashesHex string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	var hashes [][]byte
	for _, item := range strings.Split(hashesHex, ",") {
		hash, err := hex.DecodeString(strings.TrimSpace(item))
		if err != nil || len(hash) != 32 {
			return fmt.Errorf("invalid sticker hash")
		}
		hashes = append(hashes, hash)
	}
	message, err := c.inner.BuildStickerReuploadRequest(hashes)
	if err != nil {
		return err
	}
	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	_, err = c.inner.SendPeerMessage(ctx, message)
	return stableError(err)
}
