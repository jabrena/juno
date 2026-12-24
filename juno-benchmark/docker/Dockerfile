# Images that run the benchmark's non-Java implementations in Docker (see ../run-benchmarks.sh). Each target is one
# implementation; the Juno image is built from juno-compiler/src/test/docker/xtensa, the harness the Xtensa QEMU
# conformance tests already use. C-IDF boots on the same pinned Espressif QEMU ESP32-S3 machine that Juno boots on,
# MicroPython on that QEMU's classic ESP32 machine; NanoFramework runs on nanoclr, the nanoFramework virtual device, which runs on the host CPU.
#
#   docker build --target c-idf         -t juno-benchmark/c-idf         juno-benchmark/docker
#   docker build --target micropython   -t juno-benchmark/micropython   juno-benchmark/docker
#   docker build --target nanoframework -t juno-benchmark/nanoframework juno-benchmark/docker

# --- Espressif QEMU, pinned to the release juno-compiler's Xtensa harness uses ---------------------------------------
FROM debian:bookworm-slim AS qemu
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl python3 xz-utils procps libglib2.0-0 \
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
COPY run-qemu.sh /harness/
RUN chmod +x /harness/run-qemu.sh
WORKDIR /work

# --- C on ESP-IDF v5.5 (the version of the FlintVN reference), ESP32-S3 toolchain only ------------------------------
FROM qemu AS c-idf
RUN apt-get update \
    && apt-get install -y --no-install-recommends git wget flex bison gperf cmake ninja-build ccache libffi-dev \
        libssl-dev dfu-util libusb-1.0-0 python3-venv python3-pip \
    && rm -rf /var/lib/apt/lists/*
ARG IDF_VERSION=v5.5
RUN git clone --depth 1 --branch "${IDF_VERSION}" --recursive --shallow-submodules \
        https://github.com/espressif/esp-idf.git /opt/esp-idf \
    && /opt/esp-idf/install.sh esp32s3 \
    && rm -rf /root/.espressif/dist
ENV IDF_PATH=/opt/esp-idf
COPY run-c-idf.sh /harness/
RUN chmod +x /harness/run-c-idf.sh
CMD ["/harness/run-c-idf.sh"]

# --- MicroPython v1.26.0 (the version of the FlintVN reference), ESP32_GENERIC firmware -----------------------------
# The classic ESP32 build, as on FlintVN's board: the ESP32-S3 builds put the REPL on native USB, which QEMU does not
# model, so their UART stays silent.
FROM qemu AS micropython
ARG MICROPYTHON_FIRMWARE=ESP32_GENERIC-20250809-v1.26.0.bin
ARG MICROPYTHON_SHA256=5a0544986700b51a61f69414566979a937bb7861ef9a44752bd48791c0fd30a4
RUN curl -fsSL -o /harness/micropython.bin "https://micropython.org/resources/firmware/${MICROPYTHON_FIRMWARE}" \
    && echo "${MICROPYTHON_SHA256}  /harness/micropython.bin" | sha256sum -c -
COPY run-micropython.py /harness/
CMD ["python3", "/harness/run-micropython.py"]

# --- C# on .NET nanoFramework: built with dotnet msbuild, run on the nanoclr virtual device ----------------------------
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS nanoframework
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip procps \
    && rm -rf /var/lib/apt/lists/*
# nanoclr targets .NET 8; let it run on the image's newer runtime.
ENV DOTNET_ROLL_FORWARD=Major DOTNET_CLI_TELEMETRY_OPTOUT=1 PATH=$PATH:/root/.dotnet/tools
ARG NANOCLR_VERSION=1.1.361
RUN dotnet tool install --global nanoclr --version "${NANOCLR_VERSION}"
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
COPY run-nanoframework.sh /harness/
RUN chmod +x /harness/run-nanoframework.sh
WORKDIR /work
CMD ["/harness/run-nanoframework.sh"]
