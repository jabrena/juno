#include <esp_private/periph_ctrl.h>
#include <hal/spi_ll.h>

// The CoreP4X's card socket. M5Unified powers it, and after M5.begin the SPI peripheral may still be clocked from the
// 480 MHz PLL. The core's SPI.begin records the 40 MHz crystal as its source without selecting it, so every clock
// would be 12 times too fast and the peripheral would run above its input limit: the card then gets garbled commands.
// Select the crystal once, before the first transfer. 20 MHz divides it exactly, so the core keeps that source.
static bool juno_core_p4x_sd_begin(SdFat32& card, int32_t chipSelectPin) {
  static bool started = false;
  if (!started) {
    juno_m5_begin(false);
    if (!SPI.begin()) return false;
    PERIPH_RCC_ATOMIC() {
      spi_ll_enable_clock(SPI2_HOST, false);
      spi_ll_set_clk_source(&GPSPI2, SPI_CLK_SRC_XTAL);
      spi_ll_enable_clock(SPI2_HOST, true);
    }
    started = true;
  }
  return card.begin(SdSpiConfig(chipSelectPin, SHARED_SPI | USER_SPI_BEGIN, SD_SCK_MHZ(20)));
}
