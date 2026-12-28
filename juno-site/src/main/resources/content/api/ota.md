---
title: "OTA"
description: "OTA: over-the-air firmware updates through MCU.getOta(), with SHA-256 checks and rollback."
layout: page
---

`MCU.getOta()` updates the firmware over the air: the running program writes a new image into the board's inactive
flash slot, checks its SHA-256 and restarts into it. On the boards that can roll back, the new image starts pending and
must `confirm()` itself, or the bootloader boots the previous one again at the next restart.

| Board | Where the image goes | Rollback |
|---|---|---|
| LILYGO T-Display-S3, M5Stack Cardputer, M5Stack Chain Captain, M5Stack CoreP4X | The second application slot of the default partition table | ✓ |
| Portenta H7 | `UPDATE.BIN` on the QSPI flash; the bootloader (version 22 or later) copies it at the next restart | — |

The compiler rejects `getOta()` on every other board. The program brings the image itself, usually by streaming an
[HTTP or HTTPS](../internet/httpclient) body (`BodyHandlers.ofInputStream()`) through a caller-owned buffer:

```java
Ota ota = MCU.getOta();
int status = ota.begin(contentLength);
for (int read = body.read(buffer, 0, buffer.length); read > 0 && status == Ota.OK;
        read = body.read(buffer, 0, buffer.length)) {
    status = ota.write(buffer, read) == read ? Ota.OK : Ota.ERROR_WRITE;
}
status = status == Ota.OK ? ota.end(expectedSha256) : status;
if (status == Ota.OK) {
    ota.restart();
}
```

`end(sha256)` returns `Ota.ERROR_CHECKSUM` and abandons the update if the image does not match. After the restart,
`isPendingVerify()` is `true` until the new image calls `confirm()`, for example once Wi-Fi connects; `rollback()`
returns to the previous image at once. An image flashed over USB is never pending. On the Portenta H7, which keeps one
application slot, `isPendingVerify()` is always `false`, `confirm()` does nothing and `runningSlot()` is -1.

[`OtaFirmwareUpdate`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/ota/OtaFirmwareUpdate.java)
polls `firmware.json` on an update server and installs a newer `firmware.bin`, reading the server's URL and the Wi-Fi
credentials from the [SecretStore](../secrets).
[`OtaRollbackDemo`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/ota/OtaRollbackDemo.java)
never confirms itself, so the board returns to the previous image.

A program that accepts uploads can also be flashed from the build machine:
`juno:flash -Djuno.ota.host=<address>` sends the image over Wi-Fi to a board waiting in its update mode, instead of
over USB. Unit tests pass a `mock(Ota.class)`.
