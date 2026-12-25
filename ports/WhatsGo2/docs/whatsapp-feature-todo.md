# WhatsGo: WhatsApp features still to do

Ordered by priority. P0 items lose data or break something people already use; P1 items are
features people expect from any WhatsApp client; P2 and P3 are polish and less common features.
Written 2026-11-27, updated 2026-12-04. Ticked items have code in place; not all were tried.

## P0: bugs that lose content

None open. Checked on 2026-12-04 by reading the code, not by reproducing each bug, except the
database upgrade:

- [x] View-once media survives rotation: the opened content is held in the view model.
- [x] Sound stickers keep their sound: it is stored on the sticker.
- [x] Long text on a photo or video is shrunk to fit.
- [x] Reused animated stickers are held to the size limit.
- [x] Sound durations are rounded up. Not checked with a resent or forwarded sticker.
- [x] Database upgrades pass `AppDatabaseMigrationTest` on a phone and on the CI emulator.

## P1: core WhatsApp features that are missing

- [x] **Message reactions**: react to a message, show reactions under bubbles, see who reacted.
- [ ] **Push notifications**: reply and mark as read from a notification, grouped by chat.
- [x] **@mentions in groups**: suggest members while typing, highlight mentions, notify on mention.
- [x] **Link previews**: title, description and image for links in sent and received messages.
- [ ] **Reply to a status**: reply from the status viewer, shown in the chat as a status quote.
- [ ] **Status privacy**: choose who sees your statuses (contacts, contacts except, only share with).
- [ ] **Mute statuses** from a contact, and hide them in a "Muted" section.
- [ ] **Status viewer controls**: hold to pause, swipe down to close, react to a status.
- [x] **Status video length**: trim videos longer than 60 seconds before posting, as WhatsApp does.
- [ ] **Photo editing for statuses**: reuse the chat attachment editor (crop, draw, text).
- [ ] **New group** and **new community** from the new chat screen.
- [ ] **Starred messages**: star, list starred messages per chat and across chats.
- [ ] **Search inside media, links and documents** for a chat (the "Media, links and docs" page).
- [x] **History sync choice when linking**: let people pick recent (as now), full, or a number of
      days before linking (`RequireFullSync` and `HistorySyncConfig` in the engine). It only applies
      at link time.
- [x] **Load older messages on demand**: when you scroll past the oldest synced message, ask the
      phone for the earlier ones (on-demand history sync). Today the chat simply ends there.
- [x] **History sync progress** on the chat list, with chats appearing as they arrive.

## P2: expected, less urgent

- [x] **Polls**: create, vote, see results.
- [ ] **Share location** (current and live) and **share a contact card**.
- [ ] **Chat backup and restore** to a file the user keeps.
- [ ] **Chat lock** with the device screen lock.
- [ ] **Broadcast lists**.
- [ ] **Voice message transcripts**.
- [ ] **Read the phone's address book** (with permission) so that new contacts appear in the new
      chat list before WhatsApp syncs them, and add a "New contact" form.
- [ ] **Message info for received group messages** and per-member delivery for media.
- [x] **Edit history**: show the previous text of an edited message.
- [ ] **Two-step verification** status in settings.

## P3: polish

- [ ] **Screen sharing** in calls.
- [ ] **Scheduled and pinned-chat reordering**.
- [ ] **Animated emoji** and a full emoji set with search in the emoji panel.
- [ ] **Sticker packs**: install, reorder and delete whole packs.
- [ ] **Text formatting** while typing (bold, italic, strikethrough, monospace, lists, quotes).
- [ ] **Larger screens**: list and detail side by side on tablets and foldables.

## Known risks in recently added features

These were built without a second account to test against, so they need a real check:

- Editing photo, video and document captions (the edit is sent as a copy of the original media).
- Statuses posted before the app connects (history sync) and statuses deleted by contacts.
- Voice statuses: WhatsApp's own apps may expect extra fields to show the background colour.
- Status view counts depend on read receipts; contacts who turned read receipts off never appear.
