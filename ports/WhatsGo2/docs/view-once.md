# View once in WhatsGo

This page explains how view-once messages work in WhatsGo, and what can break when
hypermeow is updated.

## The problem in one line

WhatsApp did not send view-once content to WhatsGo, because WhatsGo logged in as
**WhatsApp Web**.

Instead of the message, it sent an empty notice:

```xml
<message id="...">
  <unavailable type="view_once"/>
</message>
```

hypermeow reports this as `events.UndecryptableMessage`. Nothing failed to
decrypt. There was simply nothing to decrypt.

## How it works now

```text
WhatsApp server
      │  sends the real message, because we log in as Android
      ▼
hypermeow          decrypts it and removes the view-once wrapper
      ▼
go/messages.go     names it "image_once", "video_once", "voice_once" or "text_once"
      ▼
ChatSession.kt     stores it and saves the attachment on the phone
      ▼
Chat bubble        opens it, as often as you like when the setting is on
```

### Step 1: log in as Android

File: `go/identity.go`

```go
func (c *Client) useAndroidLogin() {
	c.inner.GetClientPayload = func() *waWa6.ClientPayload {
		payload := c.inner.Store.GetClientPayload() // a fresh copy
		if c.inner.Store.ID != nil {                // only after linking
			payload.UserAgent.Platform = waWa6.ClientPayload_UserAgent_ANDROID.Enum()
			payload.WebInfo = nil
		}
		return payload
	}
}
```

| Moment | Identity used |
|---|---|
| Linking (QR or pair code) | Web |
| Every login after linking | Android |

Do **not** change the global `store.BaseClientPayload`. hypermeow also reads it for
pairing and channels.

### Step 2: keep statuses working

An Android login receives statuses as `<status>` stanzas. hypermeow decrypts them
since [its pull request 68](https://github.com/polymorfa/hypermeow/pull/68), so
WhatsGo needs no patch.

hypermeow marks a status posted to a group with `Info.IsGroupStatus`. Group
statuses are not shown yet. This stops them appearing as group messages
(`go/actions.go`):

```go
if e.Info.IsGroupStatus {
	return
}
```

### Step 3: recognise a view-once message

A view-once message is a normal message inside a wrapper, or one with a
`viewOnce` flag:

```text
viewOnceMessageV2
  └── message
        └── imageMessage { viewOnce: true, mediaKey, directPath, ... }
```

hypermeow removes the wrapper and sets `e.IsViewOnce`. `go/messages.go` checks
both:

```go
if e.IsViewOnce || img.GetViewOnce() || vid.GetViewOnce() {
	mediaType += "_once"
	caption, thumbnail = "", nil
}
```

| Message type stored | Meaning |
|---|---|
| `image_once` | ready to open |
| `image_once_opened` | already used, content erased |
| `image_once_unavailable` | WhatsApp sent only the empty notice |

The same pattern applies to `video`, `voice` and `text`.

### Step 4: save and open

File: `app/src/main/java/com/whatsgo/app/core/ChatSession.kt`

The setting **Settings → Chats → Unlimited view once** is on by default.

| | Setting on | Setting off |
|---|---|---|
| Received photo, video, voice | saved as it arrives | downloaded when opened |
| Opening it | any number of times | once, then erased |
| What you send | kept, can be reopened | erased after sending |
| Save to gallery or music | yes | no |
| Screenshots in the viewer | allowed | blocked |

Saved files live in the app's private folder `files/media/view_once_saved/`. A
download is written to a `.part` file first, so a broken download is never shown:

```kotlin
downloadViewOnce(entry, kind, partial)
viewOnceFiles.withLock {
    val target = File(viewOnceSavedDir, base + viewOnceFileSuffix(kind, entry.mediaMimetype))
    check(partial.renameTo(target)) { "could not keep the download" }
    if (dao.keepViewOnce(messageId, kind.wireType, target.path) == 1) target
    else { target.delete(); null }
}
```

When a message or chat is deleted, `sweepViewOnceFiles()` removes files that no
message uses any more.

### Step 5: show who opened it

A `played` receipt means someone opened a view-once message, or played a voice note.
It is kept in the `message_receipts` table.

| Receipt | Shown as |
|---|---|
| From a recipient of your message | "Opened" or "Played" on the bubble, and by whom in Message info |
| From your other device (`played_self`) | "Opened" or "Played" on the received bubble |
| Opening a received message in WhatsGo | the same, stored under the jid `self` |

With unlimited viewing the message stays openable after it shows as opened.
WhatsGo does not send `played` receipts. Receipts are not read from the history sync.

## Challenges with future hypermeow updates

### 1. How to update

Run in `go/`:

```bash
go get github.com/polymorfa/hypermeow@<new version>
go mod tidy && go mod vendor
go vet ./... && go test ./...
```

Commit `go.mod`, `go.sum` and `vendor/` together. An update can also change the
engine's database, so test it over an existing linked session.

### 2. Status handling may change

WhatsGo depends on two things from hypermeow:

| Needed | If it breaks |
|---|---|
| `<status>` stanzas are decrypted | statuses stop arriving |
| `Info.IsGroupStatus` is set | group statuses appear as group messages |

`status_stanza_test.go` checks both.

### 3. The login hook may change

We use `Client.GetClientPayload`. hypermeow's own comment says it should not be
used for WhatsApp, so it could be removed or ignored.

| What you see | Likely cause |
|---|---|
| Build error on `GetClientPayload` | the hook was renamed or removed |
| Builds, but view-once shows "unavailable" | the hook is no longer called |
| `identity_test.go` fails | the payload fields changed |

The test calls the hook directly, so it **cannot** tell whether hypermeow still
calls it. Check that line in hypermeow's `handshake.go`:

```go
if cli.GetClientPayload != nil {
	clientPayload = cli.GetClientPayload()
}
```

### 4. New message wrappers

WhatsApp can add a new view-once format. The message may then disappear without
any error. Today hypermeow knows these:

```go
ViewOnceMessage
ViewOnceMessageV2
ViewOnceMessageV2Extension
```

To find a new one, run a **debug build** and read the log:

```bash
adb logcat -s GoLog | grep "no displayable content"
```

```text
Message ABC123 has no displayable content: viewOnce=false shape={someNewWrapper{message{imageMessage{...}}}}
```

Only field names are logged, never message content. If you find a new wrapper,
handle it in `go/messages.go` (`hasViewOnceEnvelope`) and add a case to
`go/text_view_once_test.go`.

### 5. WhatsApp can change the rules

This is the biggest risk, and no hypermeow update protects against it. WhatsApp
could:

- reject the Android login,
- stop sending view-once content to linked devices,
- restrict or ban accounts that use it.

**To go back to the web login**, remove this line in `go/client.go`:

```go
c.useAndroidLogin()
```

View-once content will then show as unavailable again.

### 6. Other libraries move too

- `meowcaller` (calls) depends on hypermeow. A new version may not compile with it.
- `proto/` field changes can break `go/messages.go`.
- WhatsApp rejects old client versions (`client_outdated`), so updates cannot be
  postponed for ever.

## Checklist after an update

Automatic, in `go/`:

```bash
go vet ./... && go test ./...
```

| Test file | Protects |
|---|---|
| `identity_test.go` | web login for linking, Android after |
| `status_stanza_test.go` | statuses handled, group statuses hidden |
| `text_view_once_test.go` | known text view-once formats |
| `messages_test.go` | view-once media handling |

Then rebuild the engine and app (see the main `README.md`).

By hand, on a real phone with a spare number:

- [ ] Link a new device by QR and by pair code.
- [ ] Receive a view-once photo, video, voice note and text.
- [ ] Open each one twice.
- [ ] Turn the setting off: a new message opens only once.
- [ ] Send a view-once message and reopen it.
- [ ] Contact statuses appear; group statuses do not appear as chat messages.
- [ ] Group messages, channels and calls work.

## Open questions

Seen during testing in November 2026 and not yet explained:

- Some "unavailable view-once" notices still arrive after connecting, even with the
  Android login. Several matched messages already stored, which were not
  overwritten. Others matched no stored message.
- Some group messages failed to decrypt with "no sender key". This was seen with
  an earlier status patch; it has not been checked since moving to upstream.

## Privacy

The sender expects a view-once message to disappear, and is not told that it was
kept. Do not share saved content without their permission.
