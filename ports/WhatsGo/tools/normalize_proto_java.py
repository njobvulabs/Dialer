#!/usr/bin/env python3
"""Remove protoc's trailing whitespace from checked-in Java Lite output."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
for path in (root / 'app/src/main/java/com/whatsgo/app/proto').glob('*.java'):
    lines = [line.rstrip() for line in path.read_text().splitlines()]
    while lines and not lines[-1]:
        lines.pop()
    path.write_text('\n'.join(lines) + '\n')
