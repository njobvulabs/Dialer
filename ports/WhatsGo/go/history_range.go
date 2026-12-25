package engine

import (
	waStore "github.com/polymorfa/hypermeow/store"
	"google.golang.org/protobuf/proto"
)

// SetHistoryRange chooses how much chat history the phone sends when it is linked. It must be
// called before linking starts. full false asks for recent history, as WhatsApp Web does.
// full true asks for older history too: days > 0 limits it to that many days, 0 means all.
func (c *Client) SetHistoryRange(full bool, days int64) {
	waStore.DeviceProps.RequireFullSync = proto.Bool(full)
	if full && days > 0 {
		waStore.DeviceProps.HistorySyncConfig.FullSyncDaysLimit = proto.Uint32(uint32(days))
	} else {
		waStore.DeviceProps.HistorySyncConfig.FullSyncDaysLimit = nil
	}
}
