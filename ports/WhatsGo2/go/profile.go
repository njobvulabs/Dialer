package engine

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"strings"
	"time"

	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/appstate"
	"github.com/polymorfa/hypermeow/types"
)

func (c *Client) GetOwnPhone() string {
	value, _ := c.GetOwnPhoneChecked()
	return value
}

func (c *Client) GetOwnPhoneChecked() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	return c.inner.Store.ID.User, nil
}

func (c *Client) GetOwnName() string {
	value, _ := c.GetOwnNameChecked()
	return value
}

func (c *Client) GetOwnNameChecked() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	if name := c.inner.Store.PushName; name != "" {
		return name, nil
	}
	return c.ownNameFromContacts(), nil
}

// GetOwnUsername returns your WhatsApp username, or "" when you haven't set one.
func (c *Client) GetOwnUsername() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	own := c.inner.Store.ID.ToNonAD()
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	users, err := c.inner.GetUserInfo(ctx, []types.JID{own})
	if err != nil {
		return "", stableError(err)
	}
	for _, u := range users {
		if u.Username != "" {
			return u.Username, nil
		}
	}
	for _, jid := range c.aliasJIDs(own, c.inner.Store.GetLID()) {
		if info, err := c.inner.Store.Contacts.GetContact(ctx, jid); err == nil && info.Username != "" {
			return info.Username, nil
		}
	}
	return "", nil
}

// ownNameFromContacts is the fallback when the push-name setting hasn't synced yet: the
// name WhatsApp attached to messages you sent from your phone, saved in the contact store.
func (c *Client) ownNameFromContacts() string {
	st := c.inner.Store
	if st == nil || st.Contacts == nil || st.ID == nil {
		return ""
	}
	ctx, cancel := c.operationContext(5 * time.Second)
	defer cancel()
	for _, jid := range []types.JID{st.ID.ToNonAD(), st.GetLID().ToNonAD()} {
		if jid.IsEmpty() {
			continue
		}
		info, err := st.Contacts.GetContact(ctx, jid)
		if err != nil {
			continue
		}
		if info.PushName != "" {
			return info.PushName
		}
		if info.FullName != "" {
			return info.FullName
		}
	}
	return ""
}

// syncOwnNameIfMissing re-fetches the critical_block app state (which carries the push-name
// setting) when the name never arrived, e.g. the initial sync after linking was cut short.
// A successful fetch dispatches PushNameSetting, which reports the name to Kotlin.
func (c *Client) syncOwnNameIfMissing() {
	if c.inner == nil || c.inner.Store == nil || c.inner.Store.ID == nil || c.inner.Store.PushName != "" {
		return
	}
	if !c.ownNameSyncStarted.CompareAndSwap(false, true) {
		return
	}
	c.goBackground("own name sync", func() {
		ctx, cancel := c.operationContext(60 * time.Second)
		defer cancel()
		if err := c.inner.FetchAppState(ctx, appstate.WAPatchCriticalBlock, true, false); err != nil {
			c.log.Warnf("own name: critical_block resync failed: %v", err)
			c.ownNameSyncStarted.Store(false) // try again on the next connect
		}
		if c.inner.Store.PushName == "" {
			if name := c.ownNameFromContacts(); name != "" {
				c.emit(func() { c.cb.OnOwnName(name) })
			}
		}
	})
}

func (c *Client) GetOwnJID() string {
	value, _ := c.GetOwnJIDChecked()
	return value
}

func (c *Client) GetOwnJIDChecked() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	return c.inner.Store.ID.String(), nil
}

func (c *Client) FetchOwnProfilePictureURL() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid := c.inner.Store.ID.ToNonAD()
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetProfilePictureInfo(ctx, jid, &wa.GetProfilePictureParams{})
	if err != nil {
		if errors.Is(err, wa.ErrProfilePictureNotSet) || errors.Is(err, wa.ErrProfilePictureUnauthorized) {
			return "", nil
		}
		return "", stableError(err)
	}
	if info == nil {
		return "", nil
	}
	return info.URL, nil
}

func (c *Client) GetContactName(jid string) string {
	value, _ := c.GetContactNameChecked(jid)
	return value
}

func (c *Client) GetContactNameChecked(jid string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	j, err := parseJID(jid)
	if err != nil {
		return "", err
	}
	name, _ := c.bestContactName(j)
	return name, nil
}

func (c *Client) GetSavedContactsJSON() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	all, err := c.inner.Store.Contacts.GetAllContacts(ctx)
	if err != nil {
		return "", stableError(err)
	}
	type row struct {
		Jid  string `json:"jid"`
		Name string `json:"name"`
	}
	out := make([]row, 0, len(all))
	for jid, info := range all {
		name := info.FullName
		if name == "" {
			name = info.FirstName
		}
		if name == "" {
			continue // skip push-name-only entries
		}
		out = append(out, row{jid.String(), name})
		// a contact filed under a hidden (LID) address must also name the phone-number chat
		if pn := c.normJID(jid); pn != jid && all[pn].FullName == "" && all[pn].FirstName == "" {
			out = append(out, row{pn.String(), name})
		}
	}
	b, err := json.Marshal(out)
	return string(b), err
}

func (c *Client) GetGroupName(jid string) string {
	value, _ := c.GetGroupNameChecked(jid)
	return value
}

func (c *Client) GetGroupNameChecked(jid string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	parsed, err := parseJID(jid)
	if err != nil {
		return "", err
	}
	if parsed.Server != types.GroupServer {
		return "", ErrInvalidJID
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetGroupInfo(ctx, parsed)
	if err != nil {
		return "", stableError(err)
	}
	if info == nil {
		return "", fmt.Errorf("E_NOT_FOUND: group not found")
	}
	return info.Name, nil
}

func (c *Client) IsGroupJID(jid string) bool {
	parsed, err := parseJID(jid)
	if err != nil {
		return false
	}
	return parsed.Server == types.GroupServer
}

func (c *Client) GetProfilePictureURL(jidStr string) (string, error) {
	return c.profilePicURL(jidStr, true)
}

// GetProfilePictureURLFull returns the full-resolution picture URL (Preview:false).
// Works for users and groups.
func (c *Client) GetProfilePictureURLFull(jidStr string) (string, error) {
	return c.profilePicURL(jidStr, false)
}

func (c *Client) profilePicURL(jidStr string, preview bool) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(jidStr)
	if err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetProfilePictureInfo(
		ctx,
		jid,
		&wa.GetProfilePictureParams{Preview: preview},
	)
	if err != nil {
		if errors.Is(err, wa.ErrProfilePictureNotSet) ||
			errors.Is(err, wa.ErrProfilePictureUnauthorized) {
			return "", nil
		}
		return "", stableError(err)
	}
	if info == nil || info.URL == "" {
		return "", nil
	}
	return info.URL, nil
}

func (c *Client) GetContactAbout(jidStr string) string {
	value, _ := c.GetContactAboutChecked(jidStr)
	return value
}

func (c *Client) GetContactAboutChecked(jidStr string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(jidStr)
	if err != nil {
		return "", err
	}
	nonAD := jid.ToNonAD()
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetUserInfo(ctx, []types.JID{nonAD})
	if err != nil {
		return "", stableError(err)
	}
	if ui, ok := info[nonAD]; ok {
		return ui.Status, nil
	}
	return "", nil
}

func (c *Client) SetOwnAbout(about string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	data, err := c.mexQuery(ctx, mexUpdateAbout, map[string]any{
		"input": types.SetStatusInput{Text: &about},
	})
	if err != nil {
		return stableError(err)
	}
	return checkAboutUpdated(data)
}

func (c *Client) SetOwnAvatar(jpegPath string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(60 * time.Second)
	defer cancel()
	if jpegPath == "" {
		_, err := c.inner.SetGroupPhoto(ctx, types.EmptyJID, nil)
		return stableError(err)
	}
	data, err := os.ReadFile(jpegPath)
	if err != nil {
		return err
	}
	_, err = c.inner.SetGroupPhoto(ctx, types.EmptyJID, data)
	return stableError(err)
}

func (c *Client) SetOwnName(name string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SendAppState(ctx, appstate.BuildSettingPushName(name)))
}

func checkAboutUpdated(data json.RawMessage) error {
	var reply struct {
		Update *struct {
			Result string `json:"result"`
		} `json:"xwa2_update_text_status"`
	}
	if err := json.Unmarshal(data, &reply); err != nil {
		return fmt.Errorf("read about reply: %w", err)
	}
	if reply.Update == nil || !strings.EqualFold(reply.Update.Result, "success") {
		return fmt.Errorf("WhatsApp did not confirm the new about text")
	}
	return nil
}
