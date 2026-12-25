package engine

import (
	"time"

	"github.com/polymorfa/hypermeow/types"
)

func (c *Client) SendPresenceAvailable() error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SendPresence(ctx, types.PresenceAvailable))
}

func (c *Client) SendPresenceUnavailable() error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SendPresence(ctx, types.PresenceUnavailable))
}

func (c *Client) SubscribePresence(chatJID string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseJID(chatJID)
	if err != nil {
		return err
	}
	if jid.Server == types.GroupServer || jid.Server == types.BroadcastServer {
		return nil
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SubscribePresence(ctx, c.toLID(ctx, jid)))
}

func (c *Client) SendChatPresence(chatJID string, state string, media string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseJID(chatJID)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	jid = c.toLID(ctx, jid)
	var chatState types.ChatPresence
	switch state {
	case "composing":
		chatState = types.ChatPresenceComposing
	case "paused":
		chatState = types.ChatPresencePaused
	default:
		chatState = types.ChatPresencePaused
	}
	var mediaType types.ChatPresenceMedia
	if media == "audio" {
		mediaType = types.ChatPresenceMediaAudio
	}
	return stableError(c.inner.SendChatPresence(ctx, jid, chatState, mediaType))
}
