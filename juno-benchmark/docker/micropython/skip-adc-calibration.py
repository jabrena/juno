"""Usage: skip-adc-calibration.py <MicroPython ESP32_GENERIC_S3 v1.29.0 firmware> <output>

ESP-IDF calibrates the ESP32-S3's ADC while the firmware starts, and its read routine waits for a conversion QEMU never
finishes, so the released firmware hangs before the prompt. The Arduino sketches skip the calibration with a linker flag;
a released binary has to be patched: the routine returns 0 at once, and the image gets its new checksum and SHA-256.
Nothing the benchmark runs is changed. The bytes at the address are checked, so another release fails here.
"""
import hashlib
import struct
import sys

APPLICATION = 0x10000
# After the routine's "entry a1, 48" at 0x4210bea8.
ADDRESS = 0x4210BEAB
EXPECTED = bytes.fromhex("8105f7cc")
# movi.n a2, 0; retw.n
REPLACEMENT = bytes.fromhex("0c021df0")

with open(sys.argv[1], "rb") as source:
    image = bytearray(source.read())
patched = False
checksum = 0xEF
position = APPLICATION + 24
for _ in range(image[APPLICATION + 1]):
    address, length = struct.unpack("<II", image[position:position + 8])
    position += 8
    if address <= ADDRESS < address + length:
        start = position + ADDRESS - address
        if image[start:start + 4] != EXPECTED:
            sys.exit("skip-adc-calibration.py: unexpected code at the ADC read routine: another firmware release?")
        image[start:start + 4] = REPLACEMENT
        patched = True
    for value in image[position:position + length]:
        checksum ^= value
    position += length
if not patched:
    sys.exit("skip-adc-calibration.py: the ADC read routine is not in the image")
# The checksum is the last byte of the 16-byte block after the segments; the SHA-256 of everything so far follows it.
end = APPLICATION + (position - APPLICATION) // 16 * 16 + 15
image[end] = checksum
image[end + 1:end + 33] = hashlib.sha256(image[APPLICATION:end + 1]).digest()
with open(sys.argv[2], "wb") as target:
    target.write(image)
