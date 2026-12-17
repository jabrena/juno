extern "C" void juno_m5_audio_set_volume(int32_t volume) {
  juno_m5_begin(false);
  int32_t clamped_volume = volume < 0 ? 0 : (volume > 255 ? 255 : volume);
  M5Cardputer.Speaker.setVolume(static_cast<uint8_t>(clamped_volume));
}

// The Chain Captain's microphone and speaker share the ES8311 codec and its I2S pins, so the speaker
// may only start once the microphone task has ended.
static void juno_m5_audio_release_microphone() {
  if (M5Cardputer.Mic.isRunning()) {
    M5Cardputer.Mic.end();
  }
}

extern "C" void juno_m5_audio_tone(int32_t frequency_hz, int32_t duration_millis) {
  juno_m5_begin(false);
  juno_m5_audio_release_microphone();
  M5Cardputer.Speaker.tone(static_cast<uint16_t>(frequency_hz), static_cast<uint32_t>(duration_millis));
}

extern "C" void juno_m5_audio_stop() {
  juno_m5_begin(false);
  M5Cardputer.Speaker.stop();
}

extern "C" int32_t juno_m5_audio_play(int16_t* samples, int32_t sample_count, int32_t sample_rate) {
  juno_m5_begin(false);
  if (samples == nullptr || sample_count <= 0 || sample_rate <= 0) return 0;
  juno_m5_audio_release_microphone();
  return M5Cardputer.Speaker.playRaw(samples, static_cast<size_t>(sample_count), static_cast<uint32_t>(sample_rate),
                                     false, 1, 0, true) ? 1 : 0;
}

extern "C" int32_t juno_m5_audio_is_playing() {
  juno_m5_begin(false);
  return M5Cardputer.Speaker.isPlaying() ? 1 : 0;
}
