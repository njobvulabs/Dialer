package engine

import "runtime/debug"

// goBackground runs work that Close waits for. A panic is logged instead of ending the app.
func (c *Client) goBackground(name string, work func()) {
	c.background.Add(1)
	go func() {
		defer c.background.Done()
		defer func() {
			if r := recover(); r != nil {
				c.log.Errorf("%s panic: %v\n%s", name, r, debug.Stack())
			}
		}()
		work()
	}()
}
