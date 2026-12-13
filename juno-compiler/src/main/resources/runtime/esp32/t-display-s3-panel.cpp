
// The LILYGO T-Display-S3's 1.9" ST7789 panel (170x320, 35 columns into the controller's 240) on the ESP32-S3's
// 8-bit i80 bus, driven through the LovyanGFX classes M5GFX ships. GPIO15 powers the panel when the board runs from a
// battery and GPIO38 is its backlight. The panel starts on first use in landscape (320x170), so a program can draw
// without calling begin() first.
class JunoTDisplayS3Panel : public lgfx::LGFX_Device {
  lgfx::Panel_ST7789 st7789;
  lgfx::Bus_Parallel8 i80;

 public:
  JunoTDisplayS3Panel() {
    auto busConfig = i80.config();
    busConfig.freq_write = 20000000;
    busConfig.pin_wr = 8;
    busConfig.pin_rd = 9;
    busConfig.pin_rs = 7;
    busConfig.pin_d0 = 39;
    busConfig.pin_d1 = 40;
    busConfig.pin_d2 = 41;
    busConfig.pin_d3 = 42;
    busConfig.pin_d4 = 45;
    busConfig.pin_d5 = 46;
    busConfig.pin_d6 = 47;
    busConfig.pin_d7 = 48;
    i80.config(busConfig);
    st7789.setBus(&i80);

    auto panelConfig = st7789.config();
    panelConfig.pin_cs = 6;
    panelConfig.pin_rst = 5;
    panelConfig.pin_busy = -1;
    panelConfig.panel_width = 170;
    panelConfig.panel_height = 320;
    panelConfig.offset_x = 35;
    panelConfig.offset_y = 0;
    panelConfig.readable = false;
    panelConfig.invert = true;
    panelConfig.rgb_order = false;
    panelConfig.dlen_16bit = false;
    panelConfig.bus_shared = false;
    st7789.config(panelConfig);
    setPanel(&st7789);
  }
};

static JunoTDisplayS3Panel juno_panel;
static bool juno_panel_started = false;

static void juno_panel_begin() {
  if (juno_panel_started) return;
  pinMode(15, OUTPUT);
  digitalWrite(15, HIGH);
  juno_panel.init();
  juno_panel.setRotation(1);
  juno_panel.fillScreen(0);
  pinMode(38, OUTPUT);
  digitalWrite(38, HIGH);
  juno_panel_started = true;
}

extern "C" void juno_m5_display_begin() {
  juno_panel_begin();
}

extern "C" int32_t juno_m5_display_width() {
  juno_panel_begin();
  return juno_panel.width();
}

extern "C" int32_t juno_m5_display_height() {
  juno_panel_begin();
  return juno_panel.height();
}

extern "C" void juno_m5_display_fill_screen(int32_t color) {
  juno_panel_begin();
  juno_panel.fillScreen(static_cast<uint16_t>(color));
}

extern "C" void juno_m5_display_draw_pixel(int32_t x, int32_t y, int32_t color) {
  juno_panel_begin();
  juno_panel.drawPixel(x, y, static_cast<uint16_t>(color));
}

extern "C" void juno_m5_display_fill_rect(int32_t x, int32_t y, int32_t width, int32_t height, int32_t color) {
  juno_panel_begin();
  juno_panel.fillRect(x, y, width, height, static_cast<uint16_t>(color));
}

extern "C" void juno_m5_display_set_cursor(int32_t x, int32_t y) {
  juno_panel_begin();
  juno_panel.setCursor(x, y);
}

extern "C" void juno_m5_display_set_text_color(int32_t foreground, int32_t background) {
  juno_panel_begin();
  juno_panel.setTextColor(static_cast<uint16_t>(foreground), static_cast<uint16_t>(background));
}

extern "C" void juno_m5_display_set_text_size(int32_t size) {
  juno_panel_begin();
  juno_panel.setTextSize(size);
}

extern "C" void juno_m5_display_print_char(int32_t character) {
  juno_panel_begin();
  juno_panel.print(static_cast<char>(character));
}

extern "C" void juno_m5_display_print(const char* text) {
  juno_panel_begin();
  juno_panel.print(text);
}

extern "C" void juno_m5_display_println(const char* text) {
  juno_panel_begin();
  juno_panel.println(text);
}
