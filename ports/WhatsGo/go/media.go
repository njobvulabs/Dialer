package engine

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

// ---------------------------------------------------------------------------
// Upload progress + cancel
// ---------------------------------------------------------------------------

// CancelUpload aborts an in-flight send started with the same localID.
func (c *Client) CancelUpload(localID string) {
	if v, ok := c.uploadCancels.Load(localID); ok {
		v.(context.CancelFunc)()
	}
}

func (c *Client) beginUpload(localID string) (context.Context, func()) {
	ctx, cancel := c.operationContext(15 * time.Minute)
	if localID != "" {
		c.uploadCancels.Store(localID, cancel)
	}
	return ctx, func() {
		if localID != "" {
			c.uploadCancels.Delete(localID)
		}
		cancel()
	}
}

// progressFile wraps the encrypted temp file whatsmeow streams to the server.
// Reads after the final Seek(0) are the real network upload, so bytes read
// ~= bytes sent. A video is read once before that, to make its streaming sidecar.
type progressFile struct {
	f       *os.File
	seeks   int
	skip    int // rewinds followed by a read that is not the upload
	total   int64
	read    int64
	lastPct int64
	report  func(pct int64)
}

func (p *progressFile) Read(b []byte) (int, error) {
	n, err := p.f.Read(b)
	if n > 0 && p.seeks > p.skip && p.total > 0 {
		p.read += int64(n)
		pct := p.read * 100 / p.total
		if pct > 99 {
			pct = 99
		}
		if pct >= p.lastPct+2 {
			p.lastPct = pct
			p.report(pct)
		}
	}
	return n, err
}

func (p *progressFile) Write(b []byte) (int, error) { return p.f.Write(b) }

func (p *progressFile) Seek(off int64, whence int) (int64, error) {
	if off == 0 && whence == io.SeekStart {
		p.seeks++
		p.read = 0
		p.lastPct = -2
		if st, err := p.f.Stat(); err == nil {
			p.total = st.Size()
		}
	}
	return p.f.Seek(off, whence)
}

// uploadFile streams filePath through encrypt -> temp file -> upload.
// Never loads the whole file in RAM. Temp file lives next to the source
// (app cache dir) because Android has no writable default TMPDIR.
//
// Channel media is public: it goes up unencrypted, so the response has no keys, and the
// message must be sent with the response's Handle.
func (c *Client) uploadFile(ctx context.Context, chat types.JID, localID, filePath string, mt whatsmeow.MediaType) (whatsmeow.UploadResponse, string, error) {
	var zero whatsmeow.UploadResponse
	c.inner.WaitForConnection(reconnectWait)

	src, err := os.Open(filePath)
	if err != nil {
		return zero, "", err
	}
	defer src.Close()

	head := make([]byte, 512)
	n, _ := io.ReadFull(src, head)
	mimetype := http.DetectContentType(head[:n])
	if _, err = src.Seek(0, io.SeekStart); err != nil {
		return zero, "", err
	}

	report := func(p int64) {
		if localID != "" {
			c.emit(func() { c.cb.OnUploadProgress(localID, p) })
		}
	}
	if chat.Server == types.NewsletterServer {
		// the source is hashed first, then rewound: only the second read counts as progress
		resp, err := c.inner.UploadNewsletterReader(ctx, &progressFile{f: src, lastPct: -2, report: report}, mt)
		return resp, mimetype, err
	}

	tmp, err := os.CreateTemp(filepath.Dir(filePath), ".upload-*")
	if err != nil {
		return zero, "", err
	}
	defer func() {
		tmp.Close()
		os.Remove(tmp.Name())
	}()

	pf := &progressFile{f: tmp, lastPct: -2, report: report}
	if mt == whatsmeow.MediaVideo {
		pf.skip = 1
	}

	resp, err := c.inner.UploadReader(ctx, src, pf, mt)
	return resp, mimetype, err
}

var errChannelViewOnce = errors.New("channels do not support view once")

func result(id string, ts int64) string { return fmt.Sprintf("%s|%d", id, ts) }

// ---------------------------------------------------------------------------
// Senders. localID = Kotlin temp message id, used for progress + cancel.
// ---------------------------------------------------------------------------

func (c *Client) SendImageMessage(chatJid, filePath, caption string, thumbnail []byte, localID string) (string, error) {
	return c.sendMediaMessage(chatJid, filePath, caption, thumbnail, whatsmeow.MediaImage, localID, false)
}

func (c *Client) SendVideoMessage(chatJid, filePath, caption string, thumbnail []byte, localID string) (string, error) {
	return c.sendMediaMessage(chatJid, filePath, caption, thumbnail, whatsmeow.MediaVideo, localID, false)
}

// SendViewOnceMedia sends the protocol wrapper and the media's view-once flag.
func (c *Client) SendViewOnceMedia(chatJid, filePath, localID string, video bool) (string, error) {
	mediaType := whatsmeow.MediaImage
	if video {
		mediaType = whatsmeow.MediaVideo
	}
	return c.sendMediaMessage(chatJid, filePath, "", nil, mediaType, localID, true)
}

func (c *Client) SendAudioMessage(chatJid, filePath string, seconds int64, ptt bool, waveform []byte, mimeType, localID string) (string, error) {
	return c.sendAudioMessage(chatJid, filePath, seconds, ptt, waveform, mimeType, localID, false)
}

// SendViewOnceVoice sends an Opus voice note with the view-once envelope and flag.
func (c *Client) SendViewOnceVoice(chatJid, filePath string, seconds int64, waveform []byte, localID string) (string, error) {
	return c.sendAudioMessage(chatJid, filePath, seconds, true, waveform, "", localID, true)
}

func (c *Client) sendAudioMessage(chatJid, filePath string, seconds int64, ptt bool, waveform []byte, mimeType, localID string, viewOnce bool) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	if viewOnce && jid.Server == types.NewsletterServer {
		return "", errChannelViewOnce
	}
	ctx, done := c.beginUpload(localID)
	defer done()
	fwd := c.messageContext(jid, localID)

	up, sniffed, err := c.uploadFile(ctx, jid, localID, filePath, whatsmeow.MediaAudio)
	if err != nil {
		return "", stableError(err)
	}
	mimetype := mimeType
	if mimetype == "" {
		mimetype = sniffed
	}
	if ptt || mimetype == "application/ogg" {
		mimetype = "audio/ogg; codecs=opus"
	}
	audio := &waE2E.AudioMessage{
		URL:           proto.String(up.URL),
		DirectPath:    proto.String(up.DirectPath),
		MediaKey:      up.MediaKey,
		Mimetype:      proto.String(mimetype),
		FileEncSHA256: up.FileEncSHA256,
		FileSHA256:    up.FileSHA256,
		FileLength:    proto.Uint64(up.FileLength),
		Seconds:       proto.Uint32(uint32(seconds)),
		PTT:           proto.Bool(ptt),
		ContextInfo:   fwd,
	}
	if len(waveform) > 0 {
		audio.Waveform = waveform
	}
	msg := &waE2E.Message{AudioMessage: audio}
	if viewOnce {
		msg = wrapViewOnceMedia(msg)
	}
	sent, err := c.inner.SendMessage(ctx, jid, msg, whatsmeow.SendRequestExtra{MediaHandle: up.Handle})
	if err != nil {
		c.log.Errorf("audio send failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

func (c *Client) SendDocumentMessage(chatJid, filePath, fileName, mimeType, caption, localID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	ctx, done := c.beginUpload(localID)
	defer done()
	fwd := c.messageContext(jid, localID)

	up, sniffed, err := c.uploadFile(ctx, jid, localID, filePath, whatsmeow.MediaDocument)
	if err != nil {
		return "", stableError(err)
	}
	if mimeType == "" {
		mimeType = sniffed
	}
	if fileName == "" {
		fileName = "document"
	}
	msg := documentContent(&waE2E.DocumentMessage{
		URL:           proto.String(up.URL),
		DirectPath:    proto.String(up.DirectPath),
		MediaKey:      up.MediaKey,
		Mimetype:      proto.String(mimeType),
		Title:         proto.String(fileName),
		FileName:      proto.String(fileName),
		Caption:       proto.String(caption),
		FileEncSHA256: up.FileEncSHA256,
		FileSHA256:    up.FileSHA256,
		FileLength:    proto.Uint64(up.FileLength),
		ContextInfo:   fwd,
	})
	sent, err := c.inner.SendMessage(ctx, jid, msg, whatsmeow.SendRequestExtra{MediaHandle: up.Handle})
	if err != nil {
		c.log.Errorf("document send failed: %v", err)
		return "", stableError(err)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

func (c *Client) sendMediaMessage(chatJid, filePath, caption string, thumbnail []byte, mediaType whatsmeow.MediaType, localID string, viewOnce bool) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	if viewOnce && jid.Server == types.NewsletterServer {
		return "", errChannelViewOnce
	}
	ctx, done := c.beginUpload(localID)
	defer done()
	fwd := c.messageContext(jid, localID)

	up, mimetype, err := c.uploadFile(ctx, jid, localID, filePath, mediaType)
	if err != nil {
		return "", stableError(err)
	}

	var msg *waE2E.Message
	switch mediaType {
	case whatsmeow.MediaImage:
		msg = &waE2E.Message{
			ImageMessage: &waE2E.ImageMessage{
				URL:           proto.String(up.URL),
				DirectPath:    proto.String(up.DirectPath),
				MediaKey:      up.MediaKey,
				Mimetype:      proto.String(mimetype),
				FileEncSHA256: up.FileEncSHA256,
				FileSHA256:    up.FileSHA256,
				FileLength:    proto.Uint64(up.FileLength),
				Caption:       proto.String(caption),
				JPEGThumbnail: thumbnail,
				ContextInfo:   fwd,
			},
		}
	case whatsmeow.MediaVideo:
		msg = &waE2E.Message{
			VideoMessage: &waE2E.VideoMessage{
				URL:           proto.String(up.URL),
				DirectPath:    proto.String(up.DirectPath),
				MediaKey:      up.MediaKey,
				Mimetype:      proto.String(mimetype),
				FileEncSHA256: up.FileEncSHA256,
				FileSHA256:    up.FileSHA256,
				FileLength:    proto.Uint64(up.FileLength),
				Caption:       proto.String(caption),
				JPEGThumbnail: thumbnail,
				ContextInfo:   fwd,
			},
		}
	default:
		return "", fmt.Errorf("unsupported media type")
	}

	if viewOnce {
		msg = wrapViewOnceMedia(msg)
	}

	sent, err := c.inner.SendMessage(ctx, jid, msg, whatsmeow.SendRequestExtra{MediaHandle: up.Handle})
	if err != nil {
		c.log.Errorf("media send failed: %v", err)
		return "", stableError(err)
	}
	if !viewOnce {
		c.keepSentMedia(sent.ID, msg)
	}
	return result(sent.ID, sent.Timestamp.Unix()), nil
}

// documentContent wraps a captioned document the way WhatsApp's own apps send it, so that
// they show the caption.
func documentContent(doc *waE2E.DocumentMessage) *waE2E.Message {
	msg := &waE2E.Message{DocumentMessage: doc}
	if doc.GetCaption() == "" {
		return msg
	}
	return &waE2E.Message{DocumentWithCaptionMessage: &waE2E.FutureProofMessage{Message: msg}}
}

func wrapViewOnceMedia(msg *waE2E.Message) *waE2E.Message {
	if msg.ImageMessage != nil {
		msg.ImageMessage.ViewOnce = proto.Bool(true)
	}
	if msg.VideoMessage != nil {
		msg.VideoMessage.ViewOnce = proto.Bool(true)
	}
	if msg.AudioMessage != nil {
		msg.AudioMessage.ViewOnce = proto.Bool(true)
	}
	return &waE2E.Message{ViewOnceMessageV2: &waE2E.FutureProofMessage{Message: msg}}
}

func mediaPath(mediaDir, name string) (string, error) {
	clean := filepath.Clean(name)
	if name == "" || clean == "." || filepath.IsAbs(clean) || clean == ".." ||
		strings.HasPrefix(clean, ".."+string(filepath.Separator)) {
		return "", fmt.Errorf("invalid media name")
	}
	return filepath.Join(mediaDir, clean), nil
}

func (c *Client) DownloadMedia(ref []byte, name string) error {
	var media enginepb.MediaRef
	if err := proto.Unmarshal(ref, &media); err != nil {
		return fmt.Errorf("invalid media reference: %w", err)
	}
	if media.MediaType == "" || media.FileLength < 0 {
		return fmt.Errorf("invalid media reference")
	}
	return c.downloadMediaFields(media.MediaType, media.Url, media.DirectPath,
		media.MediaKey, media.FileEncSha256, media.FileSha256, media.FileLength, name)
}

func (c *Client) downloadMediaFields(mediaType, url, directPath string, mediaKey, fileEncSHA256, fileSHA256 []byte, fileLength int64, name string) error {
	outPath, err := mediaPath(c.mediaDir, name)
	if err != nil {
		return err
	}
	var downloadable whatsmeow.DownloadableMessage
	switch mediaType {
	case "image":
		downloadable = &waE2E.ImageMessage{
			URL:           proto.String(url),
			DirectPath:    proto.String(directPath),
			MediaKey:      mediaKey,
			FileEncSHA256: fileEncSHA256,
			FileSHA256:    fileSHA256,
			FileLength:    proto.Uint64(uint64(fileLength)),
		}
	case "video":
		downloadable = &waE2E.VideoMessage{
			URL:           proto.String(url),
			DirectPath:    proto.String(directPath),
			MediaKey:      mediaKey,
			FileEncSHA256: fileEncSHA256,
			FileSHA256:    fileSHA256,
			FileLength:    proto.Uint64(uint64(fileLength)),
		}
	case "audio", "voice":
		downloadable = &waE2E.AudioMessage{
			URL:           proto.String(url),
			DirectPath:    proto.String(directPath),
			MediaKey:      mediaKey,
			FileEncSHA256: fileEncSHA256,
			FileSHA256:    fileSHA256,
			FileLength:    proto.Uint64(uint64(fileLength)),
		}
	case "sticker":
		downloadable = &waE2E.StickerMessage{
			URL: proto.String(url), DirectPath: proto.String(directPath), MediaKey: mediaKey,
			FileEncSHA256: fileEncSHA256, FileSHA256: fileSHA256, FileLength: proto.Uint64(uint64(fileLength)),
		}
	case "document":
		downloadable = &waE2E.DocumentMessage{
			URL: proto.String(url), DirectPath: proto.String(directPath), MediaKey: mediaKey,
			FileEncSHA256: fileEncSHA256, FileSHA256: fileSHA256, FileLength: proto.Uint64(uint64(fileLength)),
		}
	default:
		return fmt.Errorf("unsupported media type: %s", mediaType)
	}

	if err := os.MkdirAll(filepath.Dir(outPath), 0700); err != nil {
		return err
	}
	ctx, cancel := c.operationContext(10 * time.Minute)
	c.downloadCancels.Store(name, cancel)
	defer func() { c.downloadCancels.Delete(name); cancel() }()
	tmp, err := os.CreateTemp(filepath.Dir(outPath), "."+filepath.Base(outPath)+".part-*")
	if err != nil {
		return err
	}
	defer os.Remove(tmp.Name())
	defer tmp.Close()
	counted := &downloadProgressFile{File: tmp, total: fileLength, lastPct: -1, report: func(p int64) {
		c.emit(func() { c.cb.OnDownloadProgress(name, p) })
	}}
	if err = c.inner.DownloadToFile(ctx, downloadable, counted); err != nil {
		return stableError(err)
	}
	if err = tmp.Sync(); err != nil {
		return err
	}
	if err = tmp.Close(); err != nil {
		return err
	}
	if err = os.Rename(tmp.Name(), outPath); err != nil {
		return err
	}
	return nil
}

// downloadProgressFile counts the encrypted bytes hypermeow writes while downloading and
// reports a percentage of the expected size. It stops at 99: decrypting and checking the
// file still follow, and the finished download is reported by DownloadMedia returning.
type downloadProgressFile struct {
	*os.File
	total   int64
	written int64
	lastPct int64
	report  func(int64)
}

func (f *downloadProgressFile) Write(p []byte) (int, error) {
	n, err := f.File.Write(p)
	f.count(n)
	return n, err
}

// ReadFrom keeps io.Copy, which hypermeow downloads with, going through Write:
// the embedded file's own ReadFrom would write past the counter.
func (f *downloadProgressFile) ReadFrom(r io.Reader) (int64, error) {
	return io.Copy(struct{ io.Writer }{f}, r)
}

// Seek back to the start happens before a retry, which counts from nothing again.
func (f *downloadProgressFile) Seek(off int64, whence int) (int64, error) {
	if off == 0 && whence == io.SeekStart {
		f.written, f.lastPct = 0, -1
	}
	return f.File.Seek(off, whence)
}

func (f *downloadProgressFile) count(n int) {
	if n <= 0 || f.total <= 0 || f.report == nil {
		return
	}
	f.written += int64(n)
	pct := f.written * 100 / f.total
	if pct > 99 {
		pct = 99
	}
	if pct-f.lastPct >= 2 {
		f.lastPct = pct
		f.report(pct)
	}
}

// CancelDownload aborts a media download by the relative name passed to DownloadMedia.
func (c *Client) CancelDownload(name string) {
	if v, ok := c.downloadCancels.Load(name); ok {
		v.(context.CancelFunc)()
	}
}
