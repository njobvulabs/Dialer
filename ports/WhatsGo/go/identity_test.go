package engine

import (
	"path/filepath"
	"testing"

	"github.com/polymorfa/hypermeow/proto/waWa6"
	waStore "github.com/polymorfa/hypermeow/store"
	"github.com/polymorfa/hypermeow/types"
)

func newIdentityTestClient(t *testing.T) *Client {
	t.Helper()
	dir := t.TempDir()
	c, err := NewClient(filepath.Join(dir, "session.db"), dir, &captureEventSink{}, false)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(c.Close)
	return c
}

func TestLinkingKeepsWebIdentity(t *testing.T) {
	c := newIdentityTestClient(t)
	payload := c.inner.GetClientPayload()
	if payload.GetUserAgent().GetPlatform() != waWa6.ClientPayload_UserAgent_WEB || payload.GetWebInfo() == nil {
		t.Fatalf("pairing payload = %v", payload)
	}
	if payload.GetDevicePairingData() == nil {
		t.Fatal("pairing data missing")
	}
}

func TestLinkedSessionLogsInAsAndroid(t *testing.T) {
	c := newIdentityTestClient(t)
	jid := types.NewADJID("15550000001", 0, 7)
	c.inner.Store.ID = &jid
	payload := c.inner.GetClientPayload()
	if payload.GetUserAgent().GetPlatform() != waWa6.ClientPayload_UserAgent_ANDROID || payload.GetWebInfo() != nil {
		t.Fatalf("login payload = %v", payload)
	}
	if payload.GetUsername() != 15550000001 || payload.GetDevice() != 7 {
		t.Fatalf("login identity = %v", payload)
	}
	base := waStore.BaseClientPayload
	if base.GetUserAgent().GetPlatform() != waWa6.ClientPayload_UserAgent_WEB || base.GetWebInfo() == nil {
		t.Fatalf("global payload changed: %v", base)
	}
}
