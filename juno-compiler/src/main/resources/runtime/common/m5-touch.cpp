// The touch panel through M5GFX, which reports the points in the display's coordinates for its current rotation.
static constexpr int32_t JUNO_M5_TOUCH_POINTS = 5;
static lgfx::touch_point_t juno_m5_touch_points[JUNO_M5_TOUCH_POINTS];

extern "C" int32_t juno_m5_touch_sample() {
  juno_m5_begin(false);
  return M5.Display.getTouch(juno_m5_touch_points, JUNO_M5_TOUCH_POINTS);
}

extern "C" int32_t juno_m5_touch_x(int32_t index) {
  return juno_m5_touch_points[index].x;
}

extern "C" int32_t juno_m5_touch_y(int32_t index) {
  return juno_m5_touch_points[index].y;
}
