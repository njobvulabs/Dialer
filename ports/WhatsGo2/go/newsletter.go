package engine

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"time"

	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

type channelJSON struct {
	JID         string `json:"jid"`
	Name        string `json:"name"`
	Description string `json:"description"`
	Subscribers int64  `json:"subscribers"`
	Verified    bool   `json:"verified"`
	Muted       bool   `json:"muted"`
	PictureURL  string `json:"pictureUrl"`
	// Role is "owner", "admin", "subscriber" or "guest"; empty when WhatsApp didn't say.
	Role   string `json:"role"`
	Invite string `json:"invite"`
	// Reactions is which reactions followers may use: "all", "basic", "none" or "blocklist".
	Reactions string `json:"reactions"`
	CreatedAt int64  `json:"createdAt"`
}

const waMediaHost = "https://mmg.whatsapp.net"

func channelFrom(n *types.NewsletterMetadata) channelJSON {
	out := channelJSON{
		JID:         n.ID.String(),
		Name:        n.ThreadMeta.Name.Text,
		Description: n.ThreadMeta.Description.Text,
		Subscribers: int64(n.ThreadMeta.SubscriberCount),
		Verified:    n.ThreadMeta.VerificationState == types.NewsletterVerificationStateVerified,
		PictureURL:  channelPicURL(n),
		Invite:      n.ThreadMeta.InviteCode,
		Reactions:   strings.ToLower(string(n.ThreadMeta.Settings.ReactionCodes.Value)),
	}
	if created := n.ThreadMeta.CreationTime.Time; !created.IsZero() {
		out.CreatedAt = created.Unix()
	}
	if n.ViewerMeta != nil {
		out.Muted = n.ViewerMeta.Mute == types.NewsletterMuteOn
		out.Role = string(n.ViewerMeta.Role)
	}
	return out
}

func channelResult(n *types.NewsletterMetadata) (string, error) {
	if n == nil || n.ID.IsEmpty() {
		return "", fmt.Errorf("channel not found")
	}
	b, err := json.Marshal(channelFrom(n))
	return string(b), err
}

// parseChannelJID accepts only channel addresses.
func parseChannelJID(value string) (types.JID, error) {
	jid, err := parseJID(value)
	if err != nil {
		return types.EmptyJID, err
	}
	if jid.Server != types.NewsletterServer {
		return types.EmptyJID, ErrInvalidJID
	}
	return jid, nil
}

func (c *Client) GetSubscribedChannelsJSON() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	list, err := c.subscribedChannels(ctx)
	if err != nil {
		return "", stableError(err)
	}
	out := make([]channelJSON, 0, len(list))
	for _, n := range list {
		if n == nil || n.ThreadMeta.Name.Text == "" {
			continue
		}
		out = append(out, channelFrom(n))
	}
	b, err := json.Marshal(out)
	return string(b), err
}

func (c *Client) LoadChannelHistory(chatJID string, count int64) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseChannelJID(chatJID)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	msgs, err := c.inner.GetNewsletterMessages(ctx, jid,
		&wa.GetNewsletterMessagesParams{Count: int(count)})
	if err != nil {
		return stableError(err)
	}
	for _, m := range msgs {
		message := m
		if !c.emit(func() { c.dispatchChannelMessage(jid, message) }) {
			return ErrClosed
		}
	}
	return nil
}

func (c *Client) SubscribeChannelLive(chatJID string) (int64, error) {
	if err := c.requireLogin(); err != nil {
		return 0, err
	}
	jid, err := parseChannelJID(chatJID)
	if err != nil {
		return 0, err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	d, err := c.inner.NewsletterSubscribeLiveUpdates(ctx, jid)
	if err != nil {
		return 0, stableError(err)
	}
	return int64(d.Seconds()), nil
}

func (c *Client) handleChannelLive(e *events.NewsletterLiveUpdate) {
	for _, m := range e.Messages {
		c.dispatchChannelMessage(e.JID, m)
	}
}

func (c *Client) dispatchChannelMessage(jid types.JID, m *types.NewsletterMessage) {
	if m == nil || m.Message == nil {
		return
	}
	id := m.MessageID
	if id == "" {
		id = fmt.Sprintf("nl_%d", m.MessageServerID)
	}
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{Chat: jid, Sender: jid},
			ID:            id,
			Timestamp:     m.Timestamp,
		},
		RawMessage: m.Message,
	}
	// channel posts arrive wrapped (captioned documents, for one), like any other message
	c.dispatchMessage(evt.UnwrapRaw())
}

func (c *Client) GetChannelInfoJSON(chatJID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseChannelJID(chatJID)
	if err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	n, err := c.channelMetadata(ctx, jid.String(), types.NewsletterKeyTypeJID, true)
	if err != nil {
		return "", stableError(err)
	}
	return channelResult(n)
}

// GetChannelByInviteJSON looks up a channel from its link or the code at the end of it.
// The result carries no role or mute setting.
func (c *Client) GetChannelByInviteJSON(link string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	code := channelInviteCode(link)
	if code == "" {
		return "", fmt.Errorf("invalid channel link")
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	n, err := c.channelMetadata(ctx, code, types.NewsletterKeyTypeInvite, false)
	if err != nil {
		return "", stableError(err)
	}
	return channelResult(n)
}

// channelInviteCode takes the code out of a channel link, with or without its scheme, a
// trailing post number or a query. It returns "" when there is none.
func channelInviteCode(link string) string {
	code := strings.TrimSpace(link)
	if i := strings.IndexAny(code, "?#"); i >= 0 {
		code = code[:i]
	}
	for _, scheme := range []string{"https://", "http://"} {
		code = strings.TrimPrefix(code, scheme)
	}
	code = strings.TrimPrefix(code, "www.")
	if rest, ok := strings.CutPrefix(code, "whatsapp.com/channel/"); ok {
		code, _, _ = strings.Cut(rest, "/")
	}
	for _, r := range code {
		if !(r >= 'a' && r <= 'z' || r >= 'A' && r <= 'Z' || r >= '0' && r <= '9' || r == '-' || r == '_') {
			return ""
		}
	}
	return code
}

// channelAction runs one change against a channel.
func (c *Client) channelAction(chatJID string, action func(context.Context, types.JID) error) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseChannelJID(chatJID)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(action(ctx, jid))
}

func (c *Client) FollowChannel(chatJID string) error {
	return c.channelMutation(chatJID, mexFollowChannel)
}

func (c *Client) UnfollowChannel(chatJID string) error {
	return c.channelMutation(chatJID, mexUnfollowChannel)
}

// DeleteChannel permanently deletes a channel this account owns.
func (c *Client) DeleteChannel(chatJID string) error {
	return c.channelAction(chatJID, func(ctx context.Context, jid types.JID) error {
		data, err := c.mexQuery(ctx, mexDeleteChannel, channelIDVariables(jid))
		if err != nil {
			return err
		}
		return checkChannelDeleted(data, jid)
	})
}

func (c *Client) SetChannelMuted(chatJID string, muted bool) error {
	if muted {
		return c.channelMutation(chatJID, mexMuteChannel)
	}
	return c.channelMutation(chatJID, mexUnmuteChannel)
}

// channelMutation runs a change that only needs the channel's address.
func (c *Client) channelMutation(chatJID, operation string) error {
	return c.channelAction(chatJID, func(ctx context.Context, jid types.JID) error {
		_, err := c.mexQuery(ctx, operation, channelIDVariables(jid))
		return err
	})
}

func channelIDVariables(jid types.JID) map[string]any {
	return map[string]any{"newsletter_id": jid.String()}
}

func checkChannelDeleted(data json.RawMessage, jid types.JID) error {
	var reply struct {
		Deleted *struct {
			ID    string `json:"id"`
			State struct {
				Type string `json:"type"`
			} `json:"newsletter_state"`
		} `json:"xwa2_newsletter_delete_v2"`
	}
	if err := json.Unmarshal(data, &reply); err != nil {
		return fmt.Errorf("read channel deletion reply: %w", err)
	}
	if reply.Deleted == nil || reply.Deleted.ID != jid.String() || !strings.EqualFold(reply.Deleted.State.Type, "deleted") {
		return fmt.Errorf("WhatsApp did not confirm the channel was deleted")
	}
	return nil
}

func (c *Client) subscribedChannels(ctx context.Context) ([]*types.NewsletterMetadata, error) {
	data, err := c.mexQuery(ctx, mexSubscribedChannels, map[string]any{})
	if err != nil {
		return nil, err
	}
	var reply struct {
		Channels []*types.NewsletterMetadata `json:"xwa2_newsletter_subscribed"`
	}
	if err := json.Unmarshal(data, &reply); err != nil {
		return nil, fmt.Errorf("read channel list: %w", err)
	}
	return reply.Channels, nil
}

// channelMetadata looks a channel up by its address or invite code.
func (c *Client) channelMetadata(ctx context.Context, key string, keyType types.NewsletterKeyType,
	viewer bool) (*types.NewsletterMetadata, error) {
	data, err := c.mexQuery(ctx, mexChannelMetadata, map[string]any{
		"fetch_creation_time":   true,
		"fetch_full_image":      true,
		"fetch_viewer_metadata": viewer,
		"input":                 map[string]any{"key": key, "type": keyType},
	})
	if err != nil {
		return nil, err
	}
	var reply struct {
		Channel *types.NewsletterMetadata `json:"xwa2_newsletter"`
	}
	if err := json.Unmarshal(data, &reply); err != nil {
		return nil, fmt.Errorf("read channel details: %w", err)
	}
	return reply.Channel, nil
}

// The notice a person accepts before creating their first channel.
const (
	channelTermsNotice = "20601218"
	channelTermsStage  = "5"
)

// CreateChannel creates a channel owned by this account. picture is a JPEG and may be empty.
// Only call it after the person agreed to WhatsApp's channel terms: it accepts them.
func (c *Client) CreateChannel(name, description string, picture []byte) (string, error) {
	name = strings.TrimSpace(name)
	if name == "" {
		return "", fmt.Errorf("a channel needs a name")
	}
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(60 * time.Second)
	defer cancel()
	if err := c.inner.AcceptTOSNotice(ctx, channelTermsNotice, channelTermsStage); err != nil {
		return "", stableError(err)
	}
	data, err := c.mexQuery(ctx, mexCreateChannel, map[string]any{
		"newsletter_input": wa.CreateNewsletterParams{
			Name: name, Description: strings.TrimSpace(description), Picture: picture,
		},
	})
	if err != nil {
		return "", stableError(err)
	}
	var reply struct {
		Channel *types.NewsletterMetadata `json:"xwa2_newsletter_create"`
	}
	if err := json.Unmarshal(data, &reply); err != nil {
		return "", fmt.Errorf("read new channel: %w", err)
	}
	return channelResult(reply.Channel)
}

func channelPicURL(n *types.NewsletterMetadata) string {
	if p := n.ThreadMeta.Picture; p != nil {
		if p.URL != "" {
			return p.URL
		}
		if p.DirectPath != "" {
			return waMediaHost + p.DirectPath
		}
	}
	if n.ThreadMeta.Preview.URL != "" {
		return n.ThreadMeta.Preview.URL
	}
	if n.ThreadMeta.Preview.DirectPath != "" {
		return waMediaHost + n.ThreadMeta.Preview.DirectPath
	}
	return ""
}
