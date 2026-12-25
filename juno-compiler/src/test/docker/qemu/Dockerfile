# Runs Juno-generated Thumb-2 under QEMU (an MPS2 machine with the board's Cortex-M4, M7 or M33), for QemuRunIT
# (./mvnw -pl juno-compiler -am -Pqemu verify). The image carries a tiny bare-metal harness instead of
# the Arduino core: see run.sh, startup.cpp and Arduino.h. QemuRunIT retains the named image so Docker can
# reuse this toolchain layer across Maven JVMs; harness-only changes rebuild only the small COPY layer below.
FROM debian:bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends qemu-system-arm gcc-arm-none-eabi \
        libnewlib-arm-none-eabi \
    && rm -rf /var/lib/apt/lists/*

COPY Arduino.h Arduino_LED_Matrix.h startup.cpp link.ld run.sh /harness/
RUN chmod +x /harness/run.sh

WORKDIR /work
CMD ["sleep", "infinity"]
