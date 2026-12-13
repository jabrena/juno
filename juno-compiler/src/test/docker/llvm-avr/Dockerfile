# Pinned AVR-capable LLVM toolchain for the UNO R3 LLVM backend.
# The Espressif image is intentionally separate: its clang supplies Xtensa, while upstream LLVM supplies AVR.
FROM ubuntu:22.04

ARG LLVM_VERSION=22.1.4
ARG LLVM_ARCHIVE=LLVM-22.1.4-Linux-X64.tar.xz
ARG LLVM_SHA256=cdf232e3bc5d9909ddcf8cb7016802c6745a01e69a596747c684caa894a11567

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl libtinfo5 xz-utils \
    && curl -fsSL --retry 5 -o /tmp/llvm.tar.xz \
        "https://github.com/llvm/llvm-project/releases/download/llvmorg-${LLVM_VERSION}/${LLVM_ARCHIVE}" \
    && echo "${LLVM_SHA256}  /tmp/llvm.tar.xz" | sha256sum -c - \
    && mkdir -p /opt/avr-clang \
    && tar -xJf /tmp/llvm.tar.xz -C /opt/avr-clang --strip-components=1 \
    && rm /tmp/llvm.tar.xz \
    && mkdir -p /opt/avr-clang/lib \
    && cp -a /usr/lib/x86_64-linux-gnu/libtinfo.so.5* /opt/avr-clang/lib/ \
    && /opt/avr-clang/bin/clang --target=avr -mmcu=atmega328p --version \
    && apt-get purge -y curl xz-utils \
    && apt-get autoremove -y \
    && rm -rf /var/lib/apt/lists/*

CMD ["/opt/avr-clang/bin/clang", "--target=avr", "-mmcu=atmega328p", "--version"]
