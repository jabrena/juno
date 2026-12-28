// Two microphones on one codec: M5Unified records them as interleaved left/right pairs into a small buffer, and a task
// copies each side into the buffer its microphone was given. A microphone that joins a running capture starts with the
// next chunk, and has to ask for the running capture's sample rate.
static constexpr int32_t JUNO_STEREO_CHUNK_FRAMES = 256;

struct JunoStereoChannel {
  int16_t* samples;
  int32_t count;
  int32_t written;
  bool begun;
  volatile bool recording;
};

static JunoStereoChannel juno_stereo_channels[2];
static int16_t juno_stereo_chunks[2][JUNO_STEREO_CHUNK_FRAMES * 2];
static int32_t juno_stereo_sample_rate;
static TaskHandle_t juno_stereo_task;

// Guards the channels and M5.Mic. Created on first use, by the one thread inside the runtime lock.
static SemaphoreHandle_t juno_stereo_lock() {
  static SemaphoreHandle_t lock = xSemaphoreCreateMutex();
  return lock;
}

static void juno_stereo_copy(const int16_t* chunk) {
  for (int32_t side = 0; side < 2; side++) {
    JunoStereoChannel& channel = juno_stereo_channels[side];
    if (!channel.recording) continue;
    for (int32_t frame = 0; frame < JUNO_STEREO_CHUNK_FRAMES && channel.written < channel.count; frame++) {
      channel.samples[channel.written++] = chunk[frame * 2 + side];
    }
    if (channel.written == channel.count) channel.recording = false;
  }
}

static void juno_stereo_capture(void*) {
  for (;;) {
    ulTaskNotifyTake(pdTRUE, portMAX_DELAY);
    int32_t queued = 0;
    int32_t oldest = 0;
    for (bool running = true; running;) {
      xSemaphoreTake(juno_stereo_lock(), portMAX_DELAY);
      // M5.Mic keeps two buffers in flight, so no samples are lost while one is copied out.
      while (queued > static_cast<int32_t>(M5.Mic.isRecording())) {
        juno_stereo_copy(juno_stereo_chunks[oldest]);
        oldest ^= 1;
        queued--;
      }
      bool wanted = juno_stereo_channels[0].recording || juno_stereo_channels[1].recording;
      while (wanted && queued < 2) {
        if (!M5.Mic.record(juno_stereo_chunks[(oldest + queued) & 1], JUNO_STEREO_CHUNK_FRAMES * 2,
                           static_cast<uint32_t>(juno_stereo_sample_rate), true)) {
          juno_stereo_channels[0].recording = juno_stereo_channels[1].recording = false;
          break;
        }
        queued++;
      }
      running = queued > 0;
      xSemaphoreGive(juno_stereo_lock());
      if (running) vTaskDelay(1);
    }
  }
}

// Stops both microphones, for the speaker: the two share the codec's clock pins.
static void juno_m5_stereo_microphone_stop() {
  xSemaphoreTake(juno_stereo_lock(), portMAX_DELAY);
  juno_stereo_channels[0].recording = juno_stereo_channels[1].recording = false;
  juno_stereo_channels[0].begun = juno_stereo_channels[1].begun = false;
  M5.Mic.end();
  xSemaphoreGive(juno_stereo_lock());
}

static bool juno_stereo_start(int32_t side) {
  if (M5.Speaker.isRunning()) M5.Speaker.end();
  if (!M5.Mic.begin()) return false;
  juno_stereo_channels[side].begun = true;
  return true;
}

extern "C" int32_t juno_m5_stereo_microphone_begin(int32_t side) {
  juno_m5_begin(false);
  xSemaphoreTake(juno_stereo_lock(), portMAX_DELAY);
  bool started = juno_stereo_start(side);
  xSemaphoreGive(juno_stereo_lock());
  return started ? 1 : 0;
}

extern "C" void juno_m5_stereo_microphone_end(int32_t side) {
  juno_m5_begin(false);
  xSemaphoreTake(juno_stereo_lock(), portMAX_DELAY);
  juno_stereo_channels[side].recording = false;
  juno_stereo_channels[side].begun = false;
  if (!juno_stereo_channels[side ^ 1].begun) M5.Mic.end();
  xSemaphoreGive(juno_stereo_lock());
}

extern "C" int32_t juno_m5_stereo_microphone_is_recording(int32_t side) {
  return juno_stereo_channels[side].recording ? 1 : 0;
}

extern "C" int32_t juno_m5_stereo_microphone_record(int32_t side, int16_t* samples, int32_t sample_count,
                                                    int32_t sample_rate) {
  juno_m5_begin(false);
  if (samples == nullptr || sample_count <= 0 || sample_rate <= 0) return 0;
  xSemaphoreTake(juno_stereo_lock(), portMAX_DELAY);
  JunoStereoChannel& channel = juno_stereo_channels[side];
  bool rate_taken = juno_stereo_channels[side ^ 1].recording && juno_stereo_sample_rate != sample_rate;
  bool started = !channel.recording && !rate_taken && juno_stereo_start(side);
  if (started && juno_stereo_task == nullptr) {
    started = xTaskCreate(juno_stereo_capture, "juno-mic", 4096, nullptr, 3, &juno_stereo_task) == pdPASS;
  }
  if (started) {
    juno_stereo_sample_rate = sample_rate;
    channel.samples = samples;
    channel.count = sample_count;
    channel.written = 0;
    channel.recording = true;
    xTaskNotifyGive(juno_stereo_task);
  }
  xSemaphoreGive(juno_stereo_lock());
  return started ? 1 : 0;
}
