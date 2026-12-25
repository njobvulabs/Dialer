package engine

import (
	"bytes"
	"encoding/binary"
	"encoding/json"
	"os"
	"strings"
	"testing"
)

func testFrame(t *testing.T, name string) []byte {
	t.Helper()
	data, err := os.ReadFile("testdata/" + name + ".webp")
	if err != nil {
		t.Fatal(err)
	}
	return data
}

func chunkIDs(t *testing.T, data []byte) string {
	t.Helper()
	chunks, err := parseWebP(data)
	if err != nil {
		t.Fatal(err)
	}
	ids := make([]string, len(chunks))
	for i, chunk := range chunks {
		ids[i] = strings.TrimSpace(chunk.id)
	}
	return strings.Join(ids, " ")
}

func testAnimation(t *testing.T) []byte {
	t.Helper()
	animation := NewStickerAnimation(32, 32)
	for i, name := range []string{"frame_alpha", "frame_opaque", "frame_lossless"} {
		if err := animation.AddFrame(testFrame(t, name), int64(100+i)); err != nil {
			t.Fatalf("%s: %v", name, err)
		}
	}
	data, err := animation.Encode()
	if err != nil {
		t.Fatal(err)
	}
	return data
}

func TestStickerAnimationLayout(t *testing.T) {
	data := testAnimation(t)
	if got := chunkIDs(t, data); got != "VP8X ANIM ANMF ANMF ANMF" {
		t.Fatalf("chunks %q", got)
	}
	if !IsAnimatedWebP(data) || IsAnimatedWebP(testFrame(t, "frame_alpha")) {
		t.Fatal("animation detected wrongly")
	}
	if int(binary.LittleEndian.Uint32(data[4:8]))+8 != len(data) {
		t.Fatal("RIFF size does not match the file")
	}
	chunks, _ := parseWebP(data)
	header := chunks[0].data
	if header[0] != webpFlagAnimation|webpFlagAlpha || get24(header[4:7]) != 31 || get24(header[7:10]) != 31 {
		t.Fatalf("header %x", header)
	}
	for i, frame := range chunks[2:] {
		if get24(frame.data[12:15]) != 100+i || frame.data[15] != webpFrameNoBlend {
			t.Fatalf("frame %d header %x", i, frame.data[:16])
		}
	}
	// the alpha plane must stay in front of its picture inside the frame
	if string(chunks[2].data[16:20]) != "ALPH" {
		t.Fatalf("first sub-chunk is %q", chunks[2].data[16:20])
	}
}

func TestStickerAnimationRejectsBadFrames(t *testing.T) {
	still := testFrame(t, "frame_opaque")
	if err := NewStickerAnimation(64, 64).AddFrame(still, 100); err == nil {
		t.Fatal("accepted a frame smaller than the canvas")
	}
	animation := NewStickerAnimation(32, 32)
	for name, frame := range map[string][]byte{
		"empty": nil, "text": []byte("not an image"), "truncated": still[:len(still)-4],
		"animation": testAnimation(t),
	} {
		if err := animation.AddFrame(frame, 100); err == nil {
			t.Fatalf("accepted %s", name)
		}
	}
	if err := animation.AddFrame(still, 0); err == nil {
		t.Fatal("accepted a frame without a duration")
	}
	if _, err := animation.Encode(); err == nil {
		t.Fatal("encoded an animation without frames")
	}
}

func stickerJSON(t *testing.T, data []byte) stickerMetadata {
	t.Helper()
	chunks, err := parseWebP(data)
	if err != nil {
		t.Fatal(err)
	}
	for _, chunk := range chunks {
		if chunk.id == "EXIF" {
			payload := chunk.data[len(stickerExifHeader):]
			if int(binary.LittleEndian.Uint32(chunk.data[14:18])) != len(payload) {
				t.Fatal("EXIF length does not match the metadata")
			}
			var metadata stickerMetadata
			if err := json.Unmarshal(payload, &metadata); err != nil {
				t.Fatal(err)
			}
			return metadata
		}
	}
	t.Fatal("no EXIF chunk")
	return stickerMetadata{}
}

func TestSetStickerMetadata(t *testing.T) {
	for name, source := range map[string][]byte{
		"simple lossy":    testFrame(t, "frame_opaque"),
		"simple lossless": testFrame(t, "frame_lossless"),
		"extended":        testFrame(t, "frame_alpha"),
		"animated":        testAnimation(t),
	} {
		t.Run(name, func(t *testing.T) {
			tagged, err := SetStickerMetadata(source, "Pack", "Me", "😀, 🎉 ✨ 🚀")
			if err != nil {
				t.Fatal(err)
			}
			again, err := SetStickerMetadata(tagged, "Other", "You", "🐈")
			if err != nil {
				t.Fatal(err)
			}
			if got := chunkIDs(t, again); !strings.HasPrefix(got, "VP8X") || strings.Count(got, "EXIF") != 1 {
				t.Fatalf("chunks %q", got)
			}
			chunks, _ := parseWebP(again)
			if chunks[0].data[0]&webpFlagEXIF == 0 || get24(chunks[0].data[4:7]) != 31 {
				t.Fatalf("header %x", chunks[0].data)
			}
			if IsAnimatedWebP(again) != IsAnimatedWebP(source) {
				t.Fatal("metadata changed the animation flag")
			}
			first := stickerJSON(t, tagged)
			if first.PackName != "Pack" || first.Publisher != "Me" || strings.Join(first.Emojis, "|") != "😀|🎉|✨" {
				t.Fatalf("metadata %+v", first)
			}
			second := stickerJSON(t, again)
			if second.PackName != "Other" || second.PackID == first.PackID || stickerEmojis(again) != "🐈" {
				t.Fatalf("metadata %+v", second)
			}
		})
	}
}

func TestStickerMetadataDefaults(t *testing.T) {
	tagged, err := SetStickerMetadata(testFrame(t, "frame_opaque"), "", "", "  ")
	if err != nil {
		t.Fatal(err)
	}
	if stickerEmojis(tagged) != defaultEmoji {
		t.Fatalf("emojis %q", stickerEmojis(tagged))
	}
	if stickerEmojis(testFrame(t, "frame_opaque")) != "" || stickerEmojis(nil) != "" {
		t.Fatal("found emojis without metadata")
	}
	if _, err := SetStickerMetadata(bytes.Repeat([]byte{1}, 40), "a", "b", ""); err == nil {
		t.Fatal("accepted data that is not WebP")
	}
}
