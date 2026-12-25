package engine

import (
	"bytes"
	"io"
	"os"
	"testing"
)

func TestDownloadProgressFileReportsStepsAndCapsAt99(t *testing.T) {
	tmp, err := os.CreateTemp(t.TempDir(), "dl")
	if err != nil {
		t.Fatal(err)
	}
	defer tmp.Close()
	var got []int64
	f := &downloadProgressFile{File: tmp, total: 100, lastPct: -1, report: func(p int64) { got = append(got, p) }}
	for i := 0; i < 120; i++ { // writes past the expected size (MAC, padding)
		if _, err := f.Write([]byte{1}); err != nil {
			t.Fatal(err)
		}
	}
	if len(got) == 0 || got[len(got)-1] != 99 {
		t.Fatalf("last report = %v, want 99", got)
	}
	for i := 1; i < len(got); i++ {
		if got[i]-got[i-1] < 2 {
			t.Fatalf("reports too close together: %v", got)
		}
	}
}

func TestDownloadProgressFileUnknownSizeIsSilent(t *testing.T) {
	tmp, err := os.CreateTemp(t.TempDir(), "dl")
	if err != nil {
		t.Fatal(err)
	}
	defer tmp.Close()
	called := false
	f := &downloadProgressFile{File: tmp, total: 0, lastPct: -1, report: func(int64) { called = true }}
	_, _ = f.Write([]byte("abc"))
	if called {
		t.Fatal("reported progress without a known size")
	}
}

func TestDownloadProgressFileCountsIOCopy(t *testing.T) {
	tmp, err := os.CreateTemp(t.TempDir(), "dl")
	if err != nil {
		t.Fatal(err)
	}
	defer tmp.Close()
	var got []int64
	f := &downloadProgressFile{File: tmp, total: 1 << 20, lastPct: -1, report: func(p int64) { got = append(got, p) }}
	// hidden behind a plain Reader, as a network response body is
	body := struct{ io.Reader }{bytes.NewReader(make([]byte, 1<<20))}
	if _, err := io.Copy(f, body); err != nil {
		t.Fatal(err)
	}
	if len(got) < 2 || got[len(got)-1] != 99 {
		t.Fatalf("reports = %v, want several ending at 99", got)
	}
}
