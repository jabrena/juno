# Runs Juno-generated Thumb-2 under QEMU (an MPS2 machine with the board's Cortex-M4, M7 or M33), for QemuRunIT
# (./mvnw -pl juno-compiler -am -Pqemu verify). arduino-cli builds each program as a sketch for the emulated Arduino
# platform in platform/: see run.sh, platform.txt and cores/emulator. QemuRunIT retains the named image so Docker can
# reuse the toolchain layers across Maven JVMs; harness-only changes rebuild only the small layers at the end.
FROM debian:bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl qemu-system-arm \
    && rm -rf /var/lib/apt/lists/*

# The UNO R4's core provides the ARM compiler and the ArduinoCore-API sources the emulated platform builds with.
ARG ARDUINO_CLI_VERSION=1.3.1
ARG RENESAS_CORE=arduino:renesas_uno@1.6.0
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=Linux_64bit ;; \
        arm64) asset=Linux_ARM64 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL "https://github.com/arduino/arduino-cli/releases/download/v${ARDUINO_CLI_VERSION}/arduino-cli_${ARDUINO_CLI_VERSION}_${asset}.tar.gz" \
        | tar -xz -C /usr/local/bin arduino-cli \
    && arduino-cli core update-index \
    && arduino-cli core install "${RENESAS_CORE}"

ENV ARDUINO_DIRECTORIES_USER=/harness/sketchbook
COPY platform /harness/sketchbook/hardware/juno/emulated
RUN cp -r /root/.arduino15/packages/arduino/hardware/renesas_uno/*/cores/arduino/api \
        /harness/sketchbook/hardware/juno/emulated/cores/emulator/api
COPY run.sh /harness/
RUN chmod +x /harness/run.sh

WORKDIR /work
CMD ["sleep", "infinity"]
