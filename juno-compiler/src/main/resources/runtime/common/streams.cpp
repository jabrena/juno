
// Board-side InputStreams. Juno lowers every java.io.InputStream call to these functions, keyed by the stream's
// handle: a runtime that backs an InputStream registers its handle here with its own hooks, and any other handle goes
// on to the classpath resources, the socket runtime, then the SD card's files, whichever of them the program links.
// Resources stay out of the table: a program may link any number of them, and a web page's files used to take the places
// the server's workers need for their request bodies.
struct JunoInputStream {
  int32_t handle;
  int32_t (*available)(int32_t);
  int32_t (*read)(int32_t);
  int32_t (*readBytes)(int32_t, uint8_t*, int32_t, int32_t);
  // What closing the stream does, or nullptr for nothing.
  void (*close)(int32_t);
};

static constexpr int32_t JUNO_INPUT_STREAM_CAPACITY = 4;
static JunoInputStream juno_input_streams[JUNO_INPUT_STREAM_CAPACITY];
static int32_t juno_input_stream_count = 0;

extern "C" int32_t juno_resource_owns(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_resource_available(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_resource_read(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_resource_read_bytes(int32_t handle, uint8_t* buffer, int32_t offset, int32_t length)
    __attribute__((weak));
extern "C" int32_t juno_socket_stream_owns(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_socket_stream_read(int32_t handle, uint8_t* payload, int32_t offset, int32_t length)
    __attribute__((weak));
extern "C" int32_t juno_sd_file_available(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_sd_file_read(int32_t handle) __attribute__((weak));
extern "C" int32_t juno_sd_file_read_bytes(int32_t handle, uint8_t* buffer, int32_t offset, int32_t length)
    __attribute__((weak));
extern "C" void juno_sd_file_close(int32_t handle) __attribute__((weak));

extern "C" void juno_input_stream_register_closable(int32_t handle, int32_t (*available)(int32_t),
                                                    int32_t (*read)(int32_t),
                                                    int32_t (*readBytes)(int32_t, uint8_t*, int32_t, int32_t),
                                                    void (*close)(int32_t)) {
  // A stream registered again under the same handle replaces its hooks instead of taking another place.
  for (int32_t index = 0; index < juno_input_stream_count; index++) {
    if (juno_input_streams[index].handle == handle) {
      juno_input_streams[index] = {handle, available, read, readBytes, close};
      return;
    }
  }
  if (juno_input_stream_count == JUNO_INPUT_STREAM_CAPACITY) {
    Serial.print("[juno] too many input streams: at most ");
    Serial.println(JUNO_INPUT_STREAM_CAPACITY);
    juno_panic();
    return;
  }
  juno_input_streams[juno_input_stream_count++] = {handle, available, read, readBytes, close};
}

extern "C" void juno_input_stream_register(int32_t handle, int32_t (*available)(int32_t), int32_t (*read)(int32_t),
                                           int32_t (*readBytes)(int32_t, uint8_t*, int32_t, int32_t)) {
  juno_input_stream_register_closable(handle, available, read, readBytes, nullptr);
}

static const JunoInputStream* juno_input_stream(int32_t handle) {
  for (int32_t index = 0; index < juno_input_stream_count; index++) {
    if (handle != 0 && juno_input_streams[index].handle == handle) return &juno_input_streams[index];
  }
  return nullptr;
}

static bool juno_input_stream_is_resource(int32_t handle) {
  return juno_resource_owns != nullptr && juno_resource_owns(handle);
}

static bool juno_input_stream_is_socket(int32_t handle) {
  return juno_socket_stream_owns != nullptr && juno_socket_stream_owns(handle);
}

extern "C" void juno_input_stream_init(int32_t) {
}

extern "C" int32_t juno_input_stream_available(int32_t handle) {
  if (const JunoInputStream* stream = juno_input_stream(handle)) return stream->available(handle);
  if (juno_input_stream_is_resource(handle)) return juno_resource_available(handle);
  return juno_sd_file_available != nullptr ? juno_sd_file_available(handle) : 0;
}

extern "C" int32_t juno_input_stream_read(int32_t handle) {
  if (const JunoInputStream* stream = juno_input_stream(handle)) return stream->read(handle);
  if (juno_input_stream_is_resource(handle)) return juno_resource_read(handle);
  if (juno_input_stream_is_socket(handle)) {
    uint8_t value;
    return juno_socket_stream_read(handle, &value, 0, 1) == 1 ? value : -1;
  }
  return juno_sd_file_read != nullptr ? juno_sd_file_read(handle) : -1;
}

extern "C" int32_t juno_input_stream_read_bytes(int32_t handle, uint8_t* buffer, int32_t offset, int32_t length) {
  if (const JunoInputStream* stream = juno_input_stream(handle)) return stream->readBytes(handle, buffer, offset, length);
  if (juno_input_stream_is_resource(handle)) return juno_resource_read_bytes(handle, buffer, offset, length);
  if (juno_input_stream_is_socket(handle)) return juno_socket_stream_read(handle, buffer, offset, length);
  return juno_sd_file_read_bytes != nullptr ? juno_sd_file_read_bytes(handle, buffer, offset, length) : -1;
}

extern "C" void juno_input_stream_close(int32_t handle) {
  if (const JunoInputStream* stream = juno_input_stream(handle)) {
    if (stream->close != nullptr) stream->close(handle);
    return;
  }
  if (juno_input_stream_is_resource(handle) || juno_input_stream_is_socket(handle)) return;
  if (juno_sd_file_close != nullptr) juno_sd_file_close(handle);
}
