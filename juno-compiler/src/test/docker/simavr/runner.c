// Runs an UNO R3 ELF on simavr (ATmega328P, 16 MHz) and copies everything the program writes to USART0 to stdout, byte
// for byte; simavr's own messages go to stderr. Stops at the sketch's [juno-exit] line, since an Arduino program never
// ends by itself.
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <simavr/sim_avr.h>
#include <simavr/sim_elf.h>
#include <simavr/avr_uart.h>

static const char EXIT_MARKER[] = "[juno-exit]\n";
static FILE* output;
static size_t matched = 0;

static void uart_out(struct avr_irq_t* irq, uint32_t value, void* param) {
  (void) irq;
  (void) param;
  char byte = (char) value;
  fputc(byte, output);
  matched = byte == EXIT_MARKER[matched] ? matched + 1 : (byte == EXIT_MARKER[0] ? 1 : 0);
}

int main(int argc, char** argv) {
  if (argc < 2) return 2;
  output = fdopen(dup(1), "w");
  dup2(2, 1);
  elf_firmware_t firmware;
  memset(&firmware, 0, sizeof firmware);
  if (elf_read_firmware(argv[1], &firmware)) {
    fprintf(stderr, "cannot load %s\n", argv[1]);
    return 2;
  }
  avr_t* avr = avr_make_mcu_by_name("atmega328p");
  avr_init(avr);
  avr->frequency = 16000000;
  avr_load_firmware(avr, &firmware);
  uint32_t flags = 0;
  avr_ioctl(avr, AVR_IOCTL_UART_GET_FLAGS('0'), &flags);
  flags &= ~AVR_UART_FLAG_STDIO;
  avr_ioctl(avr, AVR_IOCTL_UART_SET_FLAGS('0'), &flags);
  avr_irq_register_notify(avr_io_getirq(avr, AVR_IOCTL_UART_GETIRQ('0'), UART_IRQ_OUTPUT), uart_out, NULL);
  // Four minutes of the board's time.
  const avr_cycle_count_t limit = 240ull * 16000000ull;
  while (matched < sizeof EXIT_MARKER - 1) {
    int state = avr_run(avr);
    if (state == cpu_Done || state == cpu_Crashed || avr->cycle > limit) {
      fflush(output);
      fprintf(stderr, "[runner] %s before [juno-exit]\n",
              state == cpu_Crashed ? "crashed" : state == cpu_Done ? "stopped" : "cycle limit");
      return 3;
    }
  }
  fflush(output);
  return 0;
}
