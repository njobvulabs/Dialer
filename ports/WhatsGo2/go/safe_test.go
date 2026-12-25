package engine

import (
	"testing"

	waLog "github.com/polymorfa/hypermeow/util/log"
)

func TestBackgroundPanicIsContained(t *testing.T) {
	c := &Client{log: waLog.Noop}
	c.goBackground("test", func() { panic("boom") })
	c.background.Wait() // reaching here means the process survived and Close would not hang
}
