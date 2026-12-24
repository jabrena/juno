#!/usr/bin/env python3
"""Builds a flash image of a .NET nanoFramework ESP32 firmware with a C# program already deployed.

Usage: nanoframework-flash.py <firmware dir> <flash MiB> <bootloader offset> <output> <assembly.pe>...

The firmware directory is an unpacked nanoFramework image (bootloader.bin, nanoCLR.bin, partitions_4mb.bin and
partitions_nanoclr_4mb.csv), as nanoff would flash it. The assemblies are laid end to end, each padded to four bytes,
from the start of the partition table's "deploy" partition: the layout Visual Studio's deployment writes and nanoCLR
scans at boot. The 4 MiB partition table is used whatever the flash size, because the firmware's image headers declare
4 MiB and the bootloader would reject a larger table without rewriting them (and their appended SHA-256).
"""

import sys

PARTITION_TABLE_OFFSET = 0x8000
APP_OFFSET = 0x10000


def deploy_partition(csv_path):
    with open(csv_path, encoding="utf-8") as table:
        for line in table:
            fields = [field.strip() for field in line.split("#", 1)[0].split(",")]
            if fields and fields[0] == "deploy":
                return int(fields[3], 0), int(fields[4], 0)
    raise SystemExit(f"nanoframework-flash.py: no deploy partition in {csv_path}")


def place(image, offset, data, what):
    if offset + len(data) > len(image):
        raise SystemExit(f"nanoframework-flash.py: {what} does not fit at {offset:#x}")
    image[offset:offset + len(data)] = data


def main(arguments):
    if len(arguments) < 5:
        raise SystemExit(__doc__)
    firmware, flash_mib, bootloader_offset, output = arguments[:4]
    image = bytearray(b"\xff" * (int(flash_mib) * 1024 * 1024))

    def read(name):
        with open(f"{firmware}/{name}", "rb") as file:
            return file.read()

    place(image, int(bootloader_offset, 0), read("bootloader.bin"), "bootloader.bin")
    place(image, PARTITION_TABLE_OFFSET, read("partitions_4mb.bin"), "partitions_4mb.bin")
    place(image, APP_OFFSET, read("nanoCLR.bin"), "nanoCLR.bin")

    deploy_offset, deploy_size = deploy_partition(f"{firmware}/partitions_nanoclr_4mb.csv")
    deployment = bytearray()
    for assembly in arguments[4:]:
        with open(assembly, "rb") as file:
            data = file.read()
        if not data.startswith(b"NFMRK"):
            raise SystemExit(f"nanoframework-flash.py: {assembly} is not a nanoFramework .pe")
        deployment += data + b"\x00" * (-len(data) % 4)
    if len(deployment) > deploy_size:
        raise SystemExit("nanoframework-flash.py: the assemblies exceed the deploy partition")
    place(image, deploy_offset, deployment, "the deployment")

    with open(output, "wb") as file:
        file.write(image)
    print(f"nanoframework-flash.py: {len(deployment)} bytes of assemblies at {deploy_offset:#x}", file=sys.stderr)


if __name__ == "__main__":
    main(sys.argv[1:])
