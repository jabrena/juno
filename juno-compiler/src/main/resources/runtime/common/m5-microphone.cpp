// The microphone shares the codec and I2S pins with the speaker (Chain Captain): stop the speaker first.
static void juno_m5_microphone_release_speaker() {
  if (M5.Speaker.isRunning()) {
    M5.Speaker.end();
  }
}
extern "C" int32_t juno_m5_microphone_begin() {
  juno_m5_begin(false);
  juno_m5_microphone_release_speaker();
  return M5.Mic.begin() ? 1 : 0;
}

extern "C" void juno_m5_microphone_end() {
  juno_m5_begin(false);
  M5.Mic.end();
}

extern "C" int32_t juno_m5_microphone_is_recording() {
  juno_m5_begin(false);
  return static_cast<int32_t>(M5.Mic.isRecording());
}

extern "C" int32_t juno_m5_microphone_record(int16_t* samples, int32_t sample_count, int32_t sample_rate) {
  juno_m5_begin(false);
  if (samples == nullptr || sample_count <= 0 || sample_rate <= 0) return 0;
  juno_m5_microphone_release_speaker();
  return M5.Mic.record(samples, static_cast<size_t>(sample_count), static_cast<uint32_t>(sample_rate), false) ? 1 : 0;
}
// End of microphone runtime.

