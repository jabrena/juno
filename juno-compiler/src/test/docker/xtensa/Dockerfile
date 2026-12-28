# Runs Juno-generated code for the six ESP32 boards (five Xtensa, one RISC-V) under Espressif's QEMU for XtensaRunIT
# (./mvnw -pl juno-compiler -am -Pxtensa verify). The image carries the pinned arduino:esp32 core, which builds the
# sketch, and the pinned Espressif QEMU build, which boots the merged flash image: see run.sh, merge_flash.sh and
# variant.cpp.
# XtensaRunIT retains the named image so Docker can reuse this toolchain layer across Maven JVMs.
FROM debian:bookworm-slim

# python3 and pyserial: the arduino:esp32 core's build recipes run esptool.py, which imports serial.
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl python3 python3-serial xz-utils libglib2.0-0 \
        libpixman-1-0 libgcrypt20 libslirp0 libsdl2-2.0-0 \
    && rm -rf /var/lib/apt/lists/*

# Espressif's esp-develop QEMU (ESP32-S3 machine), pinned by release tag and the SHA-256 of the Linux asset.
ARG QEMU_RELEASE=esp-develop-9.2.2-20260417
ARG QEMU_VERSION=9.2.2_20260417
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=x86_64-linux-gnu; sha256=0eecb2a34a5586c0e59110f77b9343b7b336e82fdb0e1a30e1dc1bab8a547e35 ;; \
        arm64) asset=aarch64-linux-gnu; sha256=00de5985094c14e47d1b38464a006b8ed64fd0fa7a289c56da24f3a329f65339 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL -o /tmp/qemu.tar.xz \
        "https://github.com/espressif/qemu/releases/download/${QEMU_RELEASE}/qemu-xtensa-softmmu-esp_develop_${QEMU_VERSION}-${asset}.tar.xz" \
    && echo "${sha256}  /tmp/qemu.tar.xz" | sha256sum -c - \
    && tar -xJf /tmp/qemu.tar.xz -C /opt \
    && rm /tmp/qemu.tar.xz
ENV PATH=/opt/qemu/bin:$PATH

# The RISC-V build of a later release, the first with an ESP32-P4 machine, for the M5Stack CoreP4X. It is installed
# beside the Xtensa build, so the Xtensa boards keep the release their runs were validated on.
ARG QEMU_RISCV32_RELEASE=esp-develop-9.2.2-20261109
ARG QEMU_RISCV32_VERSION=9.2.2_20261109
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=x86_64-linux-gnu; sha256=afa59465495295b8aa4f804768983fa30b0bbf33d0f68a047f9caa436b9164c0 ;; \
        arm64) asset=aarch64-linux-gnu; sha256=4038e03d6e312b2372106516855a2c72eda02b49f6480917c55e56e04d958781 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL -o /tmp/qemu.tar.xz \
        "https://github.com/espressif/qemu/releases/download/${QEMU_RISCV32_RELEASE}/qemu-riscv32-softmmu-esp_develop_${QEMU_RISCV32_VERSION}-${asset}.tar.xz" \
    && echo "${sha256}  /tmp/qemu.tar.xz" | sha256sum -c - \
    && mkdir /opt/qemu-riscv32 \
    && tar -xJf /tmp/qemu.tar.xz -C /opt/qemu-riscv32 --strip-components=1 \
    && rm /tmp/qemu.tar.xz

# The arduino:esp32 core that builds the Nano ESP32 sketch, pinned to the version the Board enum targets.
ARG ARDUINO_CLI_VERSION=1.3.1
ARG ESP32_CORE=arduino:esp32@2.0.18-arduino.5
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=Linux_64bit ;; \
        arm64) asset=Linux_ARM64 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL "https://github.com/arduino/arduino-cli/releases/download/v${ARDUINO_CLI_VERSION}/arduino-cli_${ARDUINO_CLI_VERSION}_${asset}.tar.gz" \
        | tar -xz -C /usr/local/bin arduino-cli \
    && arduino-cli core update-index \
    && arduino-cli core install "${ESP32_CORE}"

# The cores for the other boards, pinned to the versions the core-drift baselines record, and their board-manager indexes.
# They carry toolchains for every ESP32 chip and take over 10 GB while installing, so a test that runs only the Nano ESP32
# builds with --build-arg EXTRA_CORES=false (LanguageModelQemuIT does).
ARG EXTRA_CORES=true
ARG M5STACK_PACKAGE_INDEX_URL=https://static-cdn.m5stack.com/resource/arduino/package_m5stack_index.json
ARG ESPRESSIF_PACKAGE_INDEX_URL=https://espressif.github.io/arduino-esp32/package_esp32_index.json
ARG M5STACK_CORE=m5stack:esp32@3.3.10
ARG ESPRESSIF_CORE=esp32:esp32@3.3.12
RUN if [ "${EXTRA_CORES}" = "true" ]; then \
        arduino-cli config add board_manager.additional_urls "${M5STACK_PACKAGE_INDEX_URL}" \
        && arduino-cli config add board_manager.additional_urls "${ESPRESSIF_PACKAGE_INDEX_URL}" \
        && arduino-cli core update-index \
        && arduino-cli core install "${M5STACK_CORE}" "${ESPRESSIF_CORE}"; \
    fi

# The Chain Captain's runtime starts M5Unified; the same pins as the juno-arduino-cli image.
RUN if [ "${EXTRA_CORES}" = "true" ]; then \
        arduino-cli lib install M5Cardputer@1.1.1 && arduino-cli lib install M5Unified@0.3.0 \
        && arduino-cli lib install M5GFX@0.3.0; \
    fi

# The emulator variant: the core's Nano ESP32 variant with variant.cpp replaced (see that file).
COPY variant.cpp /harness/
RUN cp -r /root/.arduino15/packages/arduino/hardware/esp32/*/variants/arduino_nano_nora /harness/variant \
    && cp /harness/variant.cpp /harness/variant/variant.cpp

COPY run.sh merge_flash.sh emulator_adc.cpp emulator_fpu.cpp /harness/
RUN chmod +x /harness/run.sh /harness/merge_flash.sh

WORKDIR /work
CMD ["sleep", "infinity"]
