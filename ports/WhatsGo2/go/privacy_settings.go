package engine

import (
	"encoding/json"
	"fmt"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

// privacyChoices are the values this app lets each account-wide privacy setting take. The server also
// knows "contact_blacklist" (My contacts except...), which needs a list of people, so it is only
// ever read, never set.
var privacyChoices = map[types.PrivacySettingType][]types.PrivacySetting{
	types.PrivacySettingTypeLastSeen: {types.PrivacySettingAll, types.PrivacySettingContacts, types.PrivacySettingNone},
	types.PrivacySettingTypeOnline:   {types.PrivacySettingAll, types.PrivacySettingMatchLastSeen},
	types.PrivacySettingTypeProfile:  {types.PrivacySettingAll, types.PrivacySettingContacts, types.PrivacySettingNone},
	types.PrivacySettingTypeStatus:   {types.PrivacySettingAll, types.PrivacySettingContacts, types.PrivacySettingNone},
	types.PrivacySettingTypeGroupAdd: {types.PrivacySettingAll, types.PrivacySettingContacts, types.PrivacySettingNone},
}

// privacyAllowed reports whether name is a setting this app edits and value is one of its choices.
func privacyAllowed(name, value string) bool {
	for _, choice := range privacyChoices[types.PrivacySettingType(name)] {
		if string(choice) == value {
			return true
		}
	}
	return false
}

// privacyJSON lists the settings this app edits, keyed by their names on the server.
func privacyJSON(s types.PrivacySettings) (string, error) {
	data, err := json.Marshal(map[string]string{
		string(types.PrivacySettingTypeLastSeen): string(s.LastSeen),
		string(types.PrivacySettingTypeOnline):   string(s.Online),
		string(types.PrivacySettingTypeProfile):  string(s.Profile),
		string(types.PrivacySettingTypeStatus):   string(s.Status),
		string(types.PrivacySettingTypeGroupAdd): string(s.GroupAdd),
	})
	return string(data), err
}

// GetPrivacySettings reads who can see your last seen, online status, profile photo, about and who
// can add you to groups, as JSON like {"last":"contacts","online":"all",...}. It asks the server
// each time, so it shows changes made on your phone.
func (c *Client) GetPrivacySettings() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	settings, err := c.inner.TryFetchPrivacySettings(ctx, true)
	if err != nil {
		return "", stableError(err)
	}
	return privacyJSON(*settings)
}

// SetPrivacySetting changes one of the settings listed by GetPrivacySettings to one of its choices.
func (c *Client) SetPrivacySetting(name, value string) error {
	if !privacyAllowed(name, value) {
		return fmt.Errorf("privacy setting %q cannot be %q", name, value)
	}
	if err := c.requireLogin(); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	_, err := c.inner.SetPrivacySetting(ctx, types.PrivacySettingType(name), types.PrivacySetting(value))
	return stableError(err)
}
