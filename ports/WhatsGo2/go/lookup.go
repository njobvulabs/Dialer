package engine

import (
	"fmt"
	"strings"
	"time"
	"unicode"
)

// LookUpPhoneNumber returns the chat address of a phone number written with its country code,
// or an empty string when the number is not on WhatsApp.
func (c *Client) LookUpPhoneNumber(phone string) (string, error) {
	digits := strings.Map(func(r rune) rune {
		if unicode.IsDigit(r) {
			return r
		}
		return -1
	}, phone)
	if len(digits) < 7 || len(digits) > 15 {
		return "", fmt.Errorf("enter the number with its country code")
	}
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(20 * time.Second)
	defer cancel()
	found, err := c.inner.IsOnWhatsApp(ctx, []string{"+" + digits})
	if err != nil {
		return "", stableError(err)
	}
	for _, r := range found {
		if r.IsIn {
			return c.normJID(r.JID).String(), nil
		}
	}
	return "", nil
}
