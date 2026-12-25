package engine

import (
	"encoding/binary"
	"testing"
)

func TestPCM16ConversionAndBackpressure(t *testing.T) {
	ac := &activeCall{audioFrames: make(chan []byte, 4), audioDone: make(chan struct{})}
	for i := 0; i < 5; i++ {
		ac.sendAudio([]float32{-1, 0, 1})
	}
	if ac.audioDrops.Load() != 1 {
		t.Fatalf("drops = %d", ac.audioDrops.Load())
	}
	frame := <-ac.audioFrames
	if len(frame) != 6 {
		t.Fatalf("frame bytes = %d", len(frame))
	}
	if got := int16(binary.LittleEndian.Uint16(frame[:2])); got != -32767 {
		t.Fatalf("first sample = %d", got)
	}
	decoded := pcm16ToFloat32(frame)
	if len(decoded) != 3 || decoded[0] >= -0.99 || decoded[2] <= 0.99 {
		t.Fatalf("decoded = %v", decoded)
	}
	ac.stopAudio()
	ac.stopAudio()
}
