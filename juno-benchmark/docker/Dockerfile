# Toolchain images for the benchmark's non-Juno implementations (see ../run-benchmarks.sh); the Juno and C++ (Arduino)
# implementations run in the juno-xtensa image that maven.yaml publishes. The runner scripts are not copied in: they are
# mounted at /benchmark, so a script change never rebuilds an image, and the benchmark workflow tags every image with
# the digest of this file and fetch-nuget.sh alone. C, Rust and TinyGo boot on the same pinned Espressif QEMU as Juno;
# MicroPython and Espruino on its classic ESP32 machine; NanoFramework's ESP32 firmware on both machines.
#
# The UNO R3 runs on simavr, a cycle-accurate ATmega328P simulator, in the avr image (Juno, C++) and the tinygo image.
#
#   docker build --target <avr|c-idf|rust|tinygo|micropython|espruino|nanoframework> -t juno-benchmark/<target> juno-benchmark/docker

# --- Espressif QEMU, pinned to the release juno-compiler's Xtensa harness uses ---------------------------------------
FROM debian:bookworm-slim AS qemu
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl python3 xz-utils libglib2.0-0 \
        libpixman-1-0 libgcrypt20 libslirp0 libsdl2-2.0-0 \
    && rm -rf /var/lib/apt/lists/*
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
WORKDIR /work

# --- UNO R3: arduino-cli with the AVR core, and simavr ---------------------------------------------------------------
FROM debian:bookworm-slim AS avr
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl simavr \
    && rm -rf /var/lib/apt/lists/*
ARG ARDUINO_CLI_VERSION=1.3.1
ARG AVR_CORE=arduino:avr@1.8.6
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=Linux_64bit ;; \
        arm64) asset=Linux_ARM64 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL "https://github.com/arduino/arduino-cli/releases/download/v${ARDUINO_CLI_VERSION}/arduino-cli_${ARDUINO_CLI_VERSION}_${asset}.tar.gz" \
        | tar -xz -C /usr/local/bin arduino-cli \
    && arduino-cli core update-index \
    && arduino-cli core install "${AVR_CORE}"
WORKDIR /work

# --- C on ESP-IDF v5.5 (the version of the FlintVN reference), toolchains for the ESP32 and ESP32-S3 boards ----------
FROM qemu AS c-idf
RUN apt-get update \
    && apt-get install -y --no-install-recommends git wget flex bison gperf cmake ninja-build ccache libffi-dev \
        libssl-dev dfu-util libusb-1.0-0 python3-venv python3-pip \
    && rm -rf /var/lib/apt/lists/*
ARG IDF_VERSION=v5.5
RUN git clone --depth 1 --branch "${IDF_VERSION}" --recursive --shallow-submodules \
        https://github.com/espressif/esp-idf.git /opt/esp-idf \
    && /opt/esp-idf/install.sh esp32,esp32s3 \
    && rm -rf /root/.espressif/dist
ENV IDF_PATH=/opt/esp-idf
# The CoreP4X's ESP32-P4: the RISC-V build of a later QEMU release, the first with that chip, as in the juno-xtensa image.
# It emulates chip revision 3, which ESP-IDF v5.5 does not build for, so this chip alone uses v5.5.4, the release
# M5Stack's Arduino core is built on. Its tools live apart, so they never change the other boards' toolchains.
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
ARG IDF_P4_VERSION=v5.5.4
ENV IDF_P4_PATH=/opt/esp-idf-p4 IDF_P4_TOOLS_PATH=/opt/espressif-p4
RUN git clone --depth 1 --branch "${IDF_P4_VERSION}" --recursive --shallow-submodules \
        https://github.com/espressif/esp-idf.git "${IDF_P4_PATH}" \
    && IDF_PATH="${IDF_P4_PATH}" IDF_TOOLS_PATH="${IDF_P4_TOOLS_PATH}" "${IDF_P4_PATH}/install.sh" esp32p4 \
    && rm -rf "${IDF_P4_TOOLS_PATH}/dist"

# --- Rust on esp-hal: Espressif's Xtensa Rust toolchain (espup), QEMU and espflash -----------------------------------
FROM espressif/idf-rust:all_1.95.0.0 AS rust
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl unzip libglib2.0-0 libpixman-1-0 libgcrypt20 \
        libslirp0 libsdl2-2.0-0 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=qemu /opt/qemu /opt/qemu
ARG ESPFLASH_VERSION=4.7.0
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=x86_64; sha256=a9bf20c76ab42d0d4330bbc33707c4424d5541f5129149d889dbfa8dab476910 ;; \
        arm64) asset=aarch64; sha256=a2081c002f6050a287007a93ba01cdd4c9d111181b69d5ddf7bdb71d33841c65 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL -o /tmp/espflash.zip \
        "https://github.com/esp-rs/espflash/releases/download/v${ESPFLASH_VERSION}/espflash-${asset}-unknown-linux-musl.zip" \
    && echo "${sha256}  /tmp/espflash.zip" | sha256sum -c - \
    && unzip -o /tmp/espflash.zip -d /usr/local/bin \
    && chmod +x /usr/local/bin/espflash \
    && rm /tmp/espflash.zip
USER esp
ENV PATH=/opt/qemu/bin:$PATH

# --- Go on TinyGo 0.45 ---------------------------------------------------------------------------------------------
FROM tinygo/tinygo:0.45.0 AS tinygo
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 simavr libglib2.0-0 libpixman-1-0 libgcrypt20 libslirp0 \
        libsdl2-2.0-0 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=qemu /opt/qemu /opt/qemu
ENV PATH=/opt/qemu/bin:$PATH

# --- MicroPython v1.26.0 (the version of the FlintVN reference), classic ESP32 firmware -----------------------------
# The ESP32-S3 builds keep the REPL on native USB, which QEMU does not model, so their UART stays silent.
FROM qemu AS micropython
ARG MICROPYTHON_FIRMWARE=ESP32_GENERIC-20250809-v1.26.0.bin
ARG MICROPYTHON_SHA256=5a0544986700b51a61f69414566979a937bb7861ef9a44752bd48791c0fd30a4
RUN mkdir -p /opt/firmware \
    && curl -fsSL -o /opt/firmware/micropython.bin "https://micropython.org/resources/firmware/${MICROPYTHON_FIRMWARE}" \
    && echo "${MICROPYTHON_SHA256}  /opt/firmware/micropython.bin" | sha256sum -c -

# --- JavaScript on Espruino 2v29, built from source without Bluetooth ---------------------------------------------
# The published firmware starts the Bluetooth controller at boot, which QEMU does not model: the ESP32 build panics on
# an unmodelled register and the ESP32-S3 build asserts in BLE_INIT. Both chips are built here from the 2v29 release
# with Espruino's own ESP-IDF 4 board files (ESP32_IDF4, ESP32S3_IDF4) and toolchain (ESP-IDF v4.4.8), minus the
# BLUETOOTH library; the S3 build also drops ESPR_USE_USB_SERIAL_JTAG so its console stays on UART0, as on a board
# with a USB-to-UART bridge. Wi-Fi starts off (ESP32HARDWAREDEFAULT 0, the state ESP32.enableWifi(false) saves): QEMU
# does not model the radio either, and the ESP32-S3 hangs in RF calibration while the ESP32 runs out of heap. The
# interpreter and its compiler flags are the release's own.
FROM espressif/idf:v4.4.8 AS espruino-build
ARG ESPRUINO_COMMIT=6106910b8a3dc1253e3f8388a68d068f4c71fadf
RUN git clone --filter=blob:none https://github.com/espruino/Espruino.git /espruino \
    && git -C /espruino checkout --quiet "${ESPRUINO_COMMIT}" \
    && sed -i "/'BLUETOOTH'/d" /espruino/boards/ESP32_IDF4.py /espruino/boards/ESP32S3_IDF4.py \
    && sed -i "/^ *'DEFINES+=-DESPR_USE_USB_SERIAL_JTAG'/d" /espruino/boards/ESP32S3_IDF4.py \
    && sed -i 's/^#define ESP32HARDWAREDEFAULT 1[[:space:]]*$/#define ESP32HARDWAREDEFAULT 0/' \
        /espruino/targets/esp32/jshardwareESP32.h \
    && grep -q '^#define ESP32HARDWAREDEFAULT 0$' /espruino/targets/esp32/jshardwareESP32.h \
    && ! grep -q "'BLUETOOTH'\|^ *'DEFINES+=-DESPR_USE_USB_SERIAL_JTAG'" \
        /espruino/boards/ESP32_IDF4.py /espruino/boards/ESP32S3_IDF4.py \
    && cp -r /espruino /espruino-s3
# build <source> <board> <output>: Espruino's "proj" target packs bootloader.bin, partition-table.bin and the
# application into bin/espruino_<version>_<chip>.tgz.
RUN build() { \
        cd "$1" && make BOARD="$2" RELEASE=1 PYTHON=python proj \
        && mkdir -p "$3" && tar -xzf bin/espruino_*.tgz -C "$3" --strip-components=1 \
        && ls -l "$3"; \
    } \
    && . "$IDF_PATH/export.sh" \
    && build /espruino ESP32_IDF4 /out/esp32 \
    && build /espruino-s3 ESP32S3_IDF4 /out/esp32s3 \
    && test -f /out/esp32/espruino-esp32.bin && test -f /out/esp32s3/espruino-esp32s3.bin

FROM qemu AS espruino
# /opt/firmware/<chip>/: bootloader.bin, partition-table.bin and espruino-<chip>.bin.
COPY --from=espruino-build /out /opt/firmware

# --- C# on .NET nanoFramework: built with dotnet msbuild, deployed into its ESP32 firmware and booted on QEMU -------
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS nanoframework
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip python3 libglib2.0-0 libpixman-1-0 libgcrypt20 libslirp0 \
        libsdl2-2.0-0 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=qemu /opt/qemu /opt/qemu
# The metadata processor task targets .NET 6; let it run on the image's newer runtime.
ENV DOTNET_ROLL_FORWARD=Major DOTNET_CLI_TELEMETRY_OPTOUT=1 PATH=/opt/qemu/bin:$PATH
# The nanoFramework firmware each board boots, as nanoff would flash it: ESP32_REV0 (ESP32-CAM), ESP32_S3_OCTAL and
# ESP32_S3_QUAD (S3 boards with octal or quad PSRAM), ESP32_S3_MIN (the Cardputer, without PSRAM). Their
# native_assemblies.csv checksums match the mscorlib, Runtime.Events and System.Device.Gpio packages below.
RUN mkdir -p /opt/nanoframework/firmware \
    && for entry in \
        ESP32_REV0:1.18.0.98:c77223899510726c15780fa3ecc13825ad2e99f1bb3493fd60c479722efa2edb \
        ESP32_S3_MIN:1.18.0.98:c66f68b37dbe9822e8fcf0492419c9aa9a14c611533266fd591774dd621c1f19 \
        ESP32_S3_OCTAL:1.18.0.119:cbd427a033c7e48ef2eface690b3dbea865bc81baae9687fef25d864ce17adf5 \
        ESP32_S3_QUAD:1.18.0.119:74429948ea0baa9b72c961a8b19e0d6685da9650e8bd33a90d3756c7e1fdd9d6; do \
        target="${entry%%:*}"; rest="${entry#*:}"; version="${rest%%:*}"; sha256="${rest#*:}"; \
        curl -fsSL -o /tmp/firmware.zip \
            "https://dl.cloudsmith.io/public/net-nanoframework/nanoframework-images/raw/names/${target}/versions/${version}/${target}-${version}.zip" \
        && echo "${sha256}  /tmp/firmware.zip" | sha256sum -c - \
        && unzip -q /tmp/firmware.zip -d "/opt/nanoframework/firmware/${target}" \
        && rm /tmp/firmware.zip || exit 1; \
    done
# The nanoFramework project system (NFProjectSystem.*.targets) ships only in the Visual Studio extension, pinned here.
ARG NF_VSIX_VERSION=2022.14.3.3
ARG NF_VSIX_SHA256=fa2f8fa7b491355f41d015f347ed5c8e0bc7764b852e919f5a4e3c63c5ac2f90
RUN curl -fsSL --compressed -o /tmp/nf.vsix \
        "https://marketplace.visualstudio.com/_apis/public/gallery/publishers/nanoframework/vsextensions/nanoFramework-VS2022-Extension/${NF_VSIX_VERSION}/vspackage" \
    && echo "${NF_VSIX_SHA256}  /tmp/nf.vsix" | sha256sum -c - \
    && unzip -q /tmp/nf.vsix '$MSBuild/*' -d /tmp/vsix \
    && mkdir -p /opt/nanoframework \
    && mv '/tmp/vsix/$MSBuild/nanoFramework/v1.0' /opt/nanoframework/v1.0 \
    && rm -rf /tmp/nf.vsix /tmp/vsix
# The extension's metadata processor task targets .NET Framework; its .NET build comes from NuGet, from the 3.x line the
# extension's targets are written for (4.0 dropped parameters such as ExcludeClassByName).
ARG MDP_VERSION=3.0.104
ARG MDP_SHA256=6a8094471f345858fbbefe4fbae2e9cc2f84e1c80201879dde64873875c6337f
RUN curl -fsSL -o /tmp/mdp.nupkg \
        "https://api.nuget.org/v3-flatcontainer/nanoframework.tools.metadataprocessor.msbuildtask/${MDP_VERSION}/nanoframework.tools.metadataprocessor.msbuildtask.${MDP_VERSION}.nupkg" \
    && echo "${MDP_SHA256}  /tmp/mdp.nupkg" | sha256sum -c - \
    && unzip -q /tmp/mdp.nupkg 'lib/net6.0/*' -d /opt/nanoframework/mdp \
    && rm /tmp/mdp.nupkg
# The packages LoopAndGpioBenchmark.nfproj references (its packages.config), restored where its HintPaths point.
COPY fetch-nuget.sh /harness/
RUN chmod +x /harness/fetch-nuget.sh && mkdir -p /opt/nanoframework/packages \
    && /harness/fetch-nuget.sh nanoFramework.CoreLibrary 1.17.11 \
        cc764fea3a63c9645c81945d3a7dfcd2f18927f8e4e8a072a69a47440f30d408 \
    && /harness/fetch-nuget.sh nanoFramework.Runtime.Events 1.11.39 \
        97bcc430dae4731ca2e516c4306c9f6b51d5b0a9e36f15717b775492dcdc7fd0 \
    && /harness/fetch-nuget.sh nanoFramework.System.Device.Gpio 1.1.64 \
        ea9aac0e986cabe008eec82a2a454b25870319ac994696e7ecfdfc660f2b706d
WORKDIR /work
