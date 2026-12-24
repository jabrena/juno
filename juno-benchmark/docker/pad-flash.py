"""Usage: pad-flash.py <output image> <flash size in MiB> <offset>=<file> [<offset>=<file> ...]

Writes an erased (0xFF) flash image of the given size with each file at its offset, the way esptool lays out a
board's flash, for images that come as separate parts (Espruino) or as one part at a fixed offset (MicroPython, TinyGo).
"""
import sys

output, size_mib = sys.argv[1], int(sys.argv[2])
image = bytearray(b"\xff" * (size_mib * 1024 * 1024))
for part in sys.argv[3:]:
    offset, path = part.split("=", 1)
    with open(path, "rb") as source:
        data = source.read()
    start = int(offset, 0)
    image[start:start + len(data)] = data
with open(output, "wb") as target:
    target.write(image)
