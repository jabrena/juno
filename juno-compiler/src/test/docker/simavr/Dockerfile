# Runs Juno-generated AVR code for the UNO R3 (ATmega328P) for SimavrRunIT (./mvnw -pl juno-compiler -am -Psimavr verify):
# arduino-cli builds each program with the real arduino:avr core, and simavr simulates the chip cycle by cycle.
FROM debian:bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl gcc libc6-dev libsimavr-dev libelf-dev \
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

COPY runner.c run.sh /harness/
RUN gcc -O2 /harness/runner.c -o /harness/simavr-runner -I/usr/include/simavr -lsimavr -lelf \
    && chmod +x /harness/run.sh

WORKDIR /work
CMD ["sleep", "infinity"]
