package engine

// WebP container handling for stickers. The app encodes each picture or video frame as a still
// WebP; this file joins frames into an animation and attaches the sticker pack metadata.
// Container layout: https://developers.google.com/speed/webp/docs/riff_container

import (
	"bytes"
	"crypto/sha256"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"strings"
)

const (
	webpFlagAnimation = 0x02
	webpFlagEXIF      = 0x08
	webpFlagAlpha     = 0x10
	// the frame replaces the canvas instead of being blended over the previous one
	webpFrameNoBlend = 0x02

	webpMaxDimension = 16384
	webpMaxDuration  = 1<<24 - 1
	maxStickerEmojis = 3
	defaultEmoji     = "\U0001F970"
)

var errInvalidWebP = errors.New("E_INVALID_WEBP: not a valid WebP image")

type webpChunk struct {
	id   string
	data []byte
}

func parseWebP(data []byte) ([]webpChunk, error) {
	if len(data) < 12 || string(data[0:4]) != "RIFF" || string(data[8:12]) != "WEBP" {
		return nil, errInvalidWebP
	}
	end := uint64(binary.LittleEndian.Uint32(data[4:8])) + 8
	if end > uint64(len(data)) {
		return nil, errInvalidWebP
	}
	var chunks []webpChunk
	for off := uint64(12); off+8 <= end; {
		size := uint64(binary.LittleEndian.Uint32(data[off+4 : off+8]))
		if off+8+size > end {
			return nil, errInvalidWebP
		}
		chunks = append(chunks, webpChunk{id: string(data[off : off+4]), data: data[off+8 : off+8+size]})
		off += 8 + size + size%2
	}
	if len(chunks) == 0 {
		return nil, errInvalidWebP
	}
	return chunks, nil
}

func appendChunk(out *bytes.Buffer, chunk webpChunk) {
	out.WriteString(chunk.id)
	var size [4]byte
	binary.LittleEndian.PutUint32(size[:], uint32(len(chunk.data)))
	out.Write(size[:])
	out.Write(chunk.data)
	if len(chunk.data)%2 == 1 {
		out.WriteByte(0)
	}
}

func writeWebP(chunks []webpChunk) []byte {
	var body bytes.Buffer
	body.WriteString("WEBP")
	for _, chunk := range chunks {
		appendChunk(&body, chunk)
	}
	out := make([]byte, 8, 8+body.Len())
	copy(out, "RIFF")
	binary.LittleEndian.PutUint32(out[4:], uint32(body.Len()))
	return append(out, body.Bytes()...)
}

func put24(b []byte, v int) { b[0], b[1], b[2] = byte(v), byte(v>>8), byte(v>>16) }

func get24(b []byte) int { return int(b[0]) | int(b[1])<<8 | int(b[2])<<16 }

// bitstreamInfo reads the size of a VP8 or VP8L image and whether VP8L says it uses alpha.
func bitstreamInfo(chunk webpChunk) (width, height int, alpha bool, err error) {
	d := chunk.data
	switch chunk.id {
	case "VP8 ":
		if len(d) < 10 || d[3] != 0x9d || d[4] != 0x01 || d[5] != 0x2a {
			return 0, 0, false, errInvalidWebP
		}
		return int(binary.LittleEndian.Uint16(d[6:8]) & 0x3fff),
			int(binary.LittleEndian.Uint16(d[8:10]) & 0x3fff), false, nil
	case "VP8L":
		if len(d) < 5 || d[0] != 0x2f {
			return 0, 0, false, errInvalidWebP
		}
		bits := binary.LittleEndian.Uint32(d[1:5])
		return int(bits&0x3fff) + 1, int(bits>>14&0x3fff) + 1, bits>>28&1 == 1, nil
	}
	return 0, 0, false, errInvalidWebP
}

func vp8x(flags byte, width, height int) webpChunk {
	data := make([]byte, 10)
	data[0] = flags
	put24(data[4:7], width-1)
	put24(data[7:10], height-1)
	return webpChunk{id: "VP8X", data: data}
}

// StickerAnimation joins still WebP frames of one size into a looping animated WebP.
type StickerAnimation struct {
	width, height int
	frames        []webpChunk
	alpha         bool
}

// NewStickerAnimation starts an animation with a canvas of the given size.
func NewStickerAnimation(width, height int64) *StickerAnimation {
	return &StickerAnimation{width: int(width), height: int(height)}
}

// AddFrame appends a still WebP shown for durationMs. The frame must cover the whole canvas.
func (a *StickerAnimation) AddFrame(still []byte, durationMs int64) error {
	if a.width < 1 || a.height < 1 || a.width > webpMaxDimension || a.height > webpMaxDimension {
		return fmt.Errorf("%w: bad canvas size", errInvalidWebP)
	}
	if durationMs < 1 || durationMs > webpMaxDuration {
		return fmt.Errorf("%w: bad frame duration", errInvalidWebP)
	}
	chunks, err := parseWebP(still)
	if err != nil {
		return err
	}
	var image bytes.Buffer
	bitstreams, alpha := 0, false
	for _, chunk := range chunks {
		switch chunk.id {
		case "ALPH":
			alpha = true
			appendChunk(&image, chunk)
		case "VP8 ", "VP8L":
			width, height, lossless, err := bitstreamInfo(chunk)
			if err != nil {
				return err
			}
			if width != a.width || height != a.height {
				return fmt.Errorf("%w: frame is %dx%d, canvas is %dx%d", errInvalidWebP, width, height, a.width, a.height)
			}
			alpha = alpha || lossless
			bitstreams++
			appendChunk(&image, chunk)
		case "ANIM", "ANMF":
			return fmt.Errorf("%w: frames must be still images", errInvalidWebP)
		}
	}
	if bitstreams != 1 {
		return errInvalidWebP
	}
	header := make([]byte, 16)
	put24(header[6:9], a.width-1)
	put24(header[9:12], a.height-1)
	put24(header[12:15], int(durationMs))
	header[15] = webpFrameNoBlend
	a.frames = append(a.frames, webpChunk{id: "ANMF", data: append(header, image.Bytes()...)})
	a.alpha = a.alpha || alpha
	return nil
}

// Encode returns the finished animation.
func (a *StickerAnimation) Encode() ([]byte, error) {
	if len(a.frames) == 0 {
		return nil, fmt.Errorf("%w: no frames", errInvalidWebP)
	}
	flags := byte(webpFlagAnimation)
	if a.alpha {
		flags |= webpFlagAlpha
	}
	chunks := []webpChunk{
		vp8x(flags, a.width, a.height),
		// transparent background, loop forever
		{id: "ANIM", data: make([]byte, 6)},
	}
	return writeWebP(append(chunks, a.frames...)), nil
}

// IsAnimatedWebP reports whether data is a WebP with more than a single still picture.
func IsAnimatedWebP(data []byte) bool {
	chunks, err := parseWebP(data)
	return err == nil && chunks[0].id == "VP8X" && len(chunks[0].data) >= 10 &&
		chunks[0].data[0]&webpFlagAnimation != 0
}

type stickerMetadata struct {
	PackID    string   `json:"sticker-pack-id"`
	PackName  string   `json:"sticker-pack-name"`
	Publisher string   `json:"sticker-pack-publisher"`
	Emojis    []string `json:"emojis"`
}

// A little-endian TIFF header with one tag (0x5741, undefined type) that points at the JSON
// following it. Bytes 14 to 17 hold the JSON length.
var stickerExifHeader = []byte{
	0x49, 0x49, 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00, 0x01, 0x00, 0x41,
	0x57, 0x07, 0x00, 0x00, 0x00, 0x00, 0x00, 0x16, 0x00, 0x00, 0x00,
}

func splitEmojis(value string) []string {
	emojis := strings.FieldsFunc(value, func(r rune) bool {
		return r == ' ' || r == ',' || r == ';' || r == '\n' || r == '\t'
	})
	if len(emojis) == 0 {
		return []string{defaultEmoji}
	}
	if len(emojis) > maxStickerEmojis {
		emojis = emojis[:maxStickerEmojis]
	}
	return emojis
}

func stickerExif(packName, publisher, emojis string) ([]byte, error) {
	// stickers with the same pack name and author belong to the same pack
	sum := sha256.Sum256([]byte(packName + "\x00" + publisher))
	payload, err := json.Marshal(stickerMetadata{
		PackID:    hex.EncodeToString(sum[:16]),
		PackName:  packName,
		Publisher: publisher,
		Emojis:    splitEmojis(emojis),
	})
	if err != nil {
		return nil, err
	}
	exif := append(append([]byte{}, stickerExifHeader...), payload...)
	binary.LittleEndian.PutUint32(exif[14:18], uint32(len(payload)))
	return exif, nil
}

// SetStickerMetadata returns the sticker with its pack name, author and emojis (separated by
// spaces or commas) replaced.
func SetStickerMetadata(webp []byte, packName, publisher, emojis string) ([]byte, error) {
	chunks, err := parseWebP(webp)
	if err != nil {
		return nil, err
	}
	exif, err := stickerExif(packName, publisher, emojis)
	if err != nil {
		return nil, err
	}
	// Metadata needs the extended format, so give a simple file its VP8X header.
	if chunks[0].id != "VP8X" {
		width, height, alpha, err := bitstreamInfo(chunks[0])
		if err != nil {
			return nil, err
		}
		var flags byte
		if alpha {
			flags = webpFlagAlpha
		}
		chunks = append([]webpChunk{vp8x(flags, width, height)}, chunks...)
	}
	if len(chunks[0].data) < 10 {
		return nil, errInvalidWebP
	}
	header := append([]byte{}, chunks[0].data...)
	header[0] |= webpFlagEXIF
	result := []webpChunk{{id: "VP8X", data: header}}
	var trailing []webpChunk
	for _, chunk := range chunks[1:] {
		switch chunk.id {
		case "EXIF":
		case "XMP ":
			trailing = append(trailing, chunk)
		default:
			result = append(result, chunk)
		}
	}
	result = append(result, webpChunk{id: "EXIF", data: exif})
	return writeWebP(append(result, trailing...)), nil
}

// stickerEmojis reads the emojis stored in a sticker's metadata, or "" if it has none.
func stickerEmojis(webp []byte) string {
	chunks, err := parseWebP(webp)
	if err != nil {
		return ""
	}
	for _, chunk := range chunks {
		if chunk.id != "EXIF" {
			continue
		}
		// a lone brace byte can occur in the binary header before the JSON
		start := bytes.Index(chunk.data, []byte(`{"`))
		if start < 0 {
			return ""
		}
		var metadata stickerMetadata
		if json.NewDecoder(bytes.NewReader(chunk.data[start:])).Decode(&metadata) != nil {
			return ""
		}
		return strings.Join(metadata.Emojis, "")
	}
	return ""
}
