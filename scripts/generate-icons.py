#!/usr/bin/env python3
"""Render original shuttle icons using the Python standard library."""
import struct
import zlib
from pathlib import Path

root = Path(__file__).resolve().parent.parent
targets = list((root / "mobile/android/app/src/main/res").glob("mipmap-*/ic_launcher.png"))
targets += list((root / "mobile/ios/Runner/Assets.xcassets/AppIcon.appiconset").glob("*.png"))


def rect(x, y, left, top, right, bottom, radius):
    dx = max(left + radius - x, 0, x - (right - radius))
    dy = max(top + radius - y, 0, y - (bottom - radius))
    return left <= x <= right and top <= y <= bottom and dx * dx + dy * dy <= radius * radius


def color(x, y):
    t = (x + y) / 200
    c = (int(12 + 8*t), int(112 - 35*t), int(107 - 28*t))
    if rect(x,y,27,70,37,81,3) or rect(x,y,63,70,73,81,3):
        c = (12, 52, 54)
    if rect(x,y,24,20,76,75,10):
        c = (247, 250, 245)
    if rect(x,y,30,29,70,51,5):
        c = (18, 72, 74)
    if rect(x,y,32,56,68,59,1):
        c = (242, 165, 74)
    if rect(x,y,30,63,38,69,2) or rect(x,y,62,63,70,69,2):
        c = (18, 72, 74)
    return bytes(c)


def png(size):
    def chunk(kind, data):
        return struct.pack(">I",len(data)) + kind + data + struct.pack(">I",zlib.crc32(kind+data)&0xffffffff)
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        for x in range(size):
            raw.extend(color((x+.5)*100/size, (y+.5)*100/size))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR",struct.pack(">IIBBBBB",size,size,8,2,0,0,0)) + chunk(b"IDAT",zlib.compress(raw,9)) + chunk(b"IEND",b"")


cache = {}
for path in targets:
    size = struct.unpack(">I",path.read_bytes()[16:20])[0]
    if size not in cache:
        cache[size] = png(size)
    path.write_bytes(cache[size])
print(f"Rendered {len(targets)} icons.")
