# The pinned LLVM toolchain of Juno's LLVM backend (-Djuno.backend=llvm -Djuno.llvm.home=/opt/esp-clang): Espressif's
# LLVM fork, which has the full Xtensa backend upstream LLVM lacks. CI copies /opt/esp-clang out of this image and
# runs it on the runner, so a new version means a new tag and checksum here, which also rebuilds the image.
FROM debian:bookworm-slim

ARG ESP_CLANG_TAG=esp-22.1.4_20260825
ARG ESP_CLANG_ARCHIVE=clang-esp-22.1.4_20260825-x86_64-linux-gnu.tar.xz
# From the release's clang-esp-22.1.4_20260825-checksum.sha256.
ARG ESP_CLANG_SHA256=4700ed4eb331d70d2e8b0846a233b299f43f958d2ab824ce886764d8bd6eb0a1

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl xz-utils \
    && curl -fsSL --retry 5 -o /tmp/esp-clang.tar.xz \
        "https://github.com/espressif/llvm-project/releases/download/${ESP_CLANG_TAG}/${ESP_CLANG_ARCHIVE}" \
    && echo "${ESP_CLANG_SHA256}  /tmp/esp-clang.tar.xz" | sha256sum -c - \
    && tar -xJf /tmp/esp-clang.tar.xz -C /opt \
    && rm /tmp/esp-clang.tar.xz \
    && /opt/esp-clang/bin/clang --version \
    && apt-get purge -y curl xz-utils \
    && apt-get autoremove -y \
    && rm -rf /var/lib/apt/lists/*

CMD ["/opt/esp-clang/bin/clang", "--version"]
