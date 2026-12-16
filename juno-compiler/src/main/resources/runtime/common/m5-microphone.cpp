extern "C" int32_t juno_m5_microphone_begin() {
  juno_m5_begin(false);
  return M5.Mic.begin() ? 1 : 0;
}

extern "C" int32_t juno_m5_microphone_is_recording() {
  juno_m5_begin(false);
  return static_cast<int32_t>(M5.Mic.isRecording());
}

extern "C" int32_t juno_m5_microphone_record(int16_t* samples, int32_t sample_count, int32_t sample_rate) {
  juno_m5_begin(false);
  if (samples == nullptr || sample_count <= 0 || sample_rate <= 0) return 0;
  return M5.Mic.record(samples, static_cast<size_t>(sample_count), static_cast<uint32_t>(sample_rate), false) ? 1 : 0;
}

extern "C" int32_t juno_m5_power_button_is_pressed() {
  juno_m5_begin(false);
  return M5.BtnPWR.isPressed() ? 1 : 0;
}

extern "C" int32_t juno_m5_power_button_was_pressed() {
  juno_m5_begin(false);
  return M5.BtnPWR.wasPressed() ? 1 : 0;
}
