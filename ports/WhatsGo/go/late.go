package engine

import (
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"os"
	"path/filepath"
	"strconv"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

// A message that cannot be decrypted is asked for again, and the sender may only send it hours
// later, stamped with that later time. The time of the first delivery is kept on disk so the
// message still appears where it belongs.

func (c *Client) firstSeenPath(info types.MessageInfo) string {
	key := sha256.Sum256([]byte(info.Chat.String() + "|" + info.Sender.String() + "|" + string(info.ID)))
	return filepath.Join(c.historyDir, hex.EncodeToString(key[:])+".first")
}

// keepFirstSeen records when an unreadable message was first sent. An earlier record wins.
func (c *Client) keepFirstSeen(info types.MessageInfo) error {
	if info.ID == "" || info.Timestamp.Unix() <= 0 {
		return nil
	}
	if err := os.MkdirAll(c.historyDir, 0o700); err != nil {
		return err
	}
	file, err := os.OpenFile(c.firstSeenPath(info), os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o600)
	if errors.Is(err, os.ErrExist) {
		return nil
	} else if err != nil {
		return err
	}
	_, err = file.WriteString(strconv.FormatInt(info.Timestamp.Unix(), 10))
	return errors.Join(err, file.Sync(), file.Close())
}

// restoreFirstSeen puts the first delivery's time back on a message that was sent again.
func (c *Client) restoreFirstSeen(info *types.MessageInfo) (restored bool) {
	data, err := os.ReadFile(c.firstSeenPath(*info))
	if err != nil {
		return false
	}
	seconds, err := strconv.ParseInt(string(data), 10, 64)
	if err == nil && seconds > 0 && seconds < info.Timestamp.Unix() {
		info.Timestamp = time.Unix(seconds, 0)
	}
	return true
}
