package engine

import "github.com/polymorfa/hypermeow/proto/waWa6"

// useAndroidLogin logs a linked session in as an Android companion, because
// WhatsApp does not send view-once content to a web companion. Linking keeps the
// web identity, and the reconnect that follows it picks up Android.
//
// Only the handshake payload changes. store.BaseClientPayload stays untouched
// because hypermeow also reads it to choose pairing and channel query formats.
func (c *Client) useAndroidLogin() {
	c.inner.GetClientPayload = func() *waWa6.ClientPayload {
		payload := c.inner.Store.GetClientPayload() // a fresh copy
		if c.inner.Store.ID != nil && !c.browserLogin.Load() {
			payload.UserAgent.Platform = waWa6.ClientPayload_UserAgent_ANDROID.Enum()
			payload.WebInfo = nil
		}
		if c.pushReason.Load() {
			payload.ConnectReason = waWa6.ClientPayload_PUSH.Enum()
		}
		return payload
	}
}

// SetBrowserLogin chooses the identity the session connects with: a web browser (true) or an
// Android companion (false, the default). A browser login is for calls, which may connect better
// that way, but WhatsApp does not send view-once content to it. Changing it reconnects at once,
// because the identity is only sent in the handshake.
func (c *Client) SetBrowserLogin(on bool) {
	if c.browserLogin.Swap(on) == on {
		return
	}
	c.identityChanged()
}

func (c *Client) identityChanged() {
	if c.closed.Load() {
		return
	}
	c.log.Warnf("login identity changed: browser=%v", c.browserLogin.Load())
	if c.inner.IsConnected() {
		c.inner.Disconnect()
		if err := c.Reconnect(); err != nil {
			c.log.Warnf("reconnect after identity change failed: %v", err)
		}
	}
}
