
// The JDK HttpExchange response: sendResponseHeaders writes the status line and headers at once, the body stream's
// bytes collect in this buffer and leave whenever it fills, and closing the stream sends the rest and ends the
// connection. A length above zero is sent as Content-Length, and -1 (no body) as Content-Length: 0; zero leaves it out,
// so the body ends when the connection closes, as a stream of unknown length (an MJPEG stream, for one) needs.
#ifndef JUNO_HTTP_SERVER_RESPONSE_CAPACITY
#define JUNO_HTTP_SERVER_RESPONSE_CAPACITY 512
#endif
static constexpr int32_t JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE = JUNO_HTTP_SERVER_RESPONSE_CAPACITY;
// The buffer must hold the capacity: a buffer smaller than it was filled past its end (#635).
static_assert(sizeof(juno_http_server_response_buffer) >= JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE,
    "the response buffer is smaller than JUNO_HTTP_SERVER_RESPONSE_CAPACITY");

struct JunoHttpServerDirectWriteJob {
  const uint8_t* payload;
  int32_t length;
  bool success;
};

struct JunoHttpServerResponseHeadJob {
  int32_t status;
  const char* contentType;
  int32_t length;
};

// How a write to the client went: the bytes it took, 0 when it took none for now, or -1 once the connection is gone.
// A transport whose client can answer without waiting overloads this for its client type (ESP32's does); any other
// client's own write() is used, and taking no bytes counts as a try that may be repeated.
template <typename Client>
static int32_t juno_http_server_transport_write(Client& client, const uint8_t* payload, size_t length) {
  return static_cast<int32_t>(client.write(payload, length));
}

// Whether the client has stopped sending (closed its end of the connection, or reset it), asked before an explicit
// flush of a response with no length. Transports that can tell without waiting overload it; the rest answer no.
template <typename Client>
static bool juno_http_server_transport_peer_closed(Client&) {
  return false;
}

// A write gives up after JUNO_HTTP_SERVER_WRITE_ATTEMPTS tries in a row that took no bytes, and only once the client has
// also taken nothing for JUNO_HTTP_SERVER_WRITE_STALL_MS: a transport whose write never waits sets that, so a full
// socket buffer is waited out for a while rather than for eight milliseconds. Between tries the worker sleeps with
// juno_io_wait, which lets the other threads run (and, on two carriers, gives the runtime lock up) meanwhile, so a client
// that stops reading holds up only its own worker (#635).
#ifndef JUNO_HTTP_SERVER_WRITE_STALL_MS
#define JUNO_HTTP_SERVER_WRITE_STALL_MS 0
#endif
static constexpr uint32_t JUNO_HTTP_SERVER_WRITE_ATTEMPTS = 8u;
static constexpr unsigned long JUNO_HTTP_SERVER_WRITE_STALL_MS_VALUE = JUNO_HTTP_SERVER_WRITE_STALL_MS;

static bool juno_http_server_write_all(JunoHttpClient& client, const uint8_t* payload, size_t length) {
  size_t written = 0;
  uint32_t idleTries = 0u;
  unsigned long lastProgress = millis();
  while (written < length) {
    int32_t count = juno_http_server_transport_write(client, payload + written, length - written);
    if (count < 0) return false;
    if (count > 0) {
      written += static_cast<size_t>(count);
      idleTries = 0u;
      lastProgress = millis();
      continue;
    }
    if (++idleTries >= JUNO_HTTP_SERVER_WRITE_ATTEMPTS
        && millis() - lastProgress >= JUNO_HTTP_SERVER_WRITE_STALL_MS_VALUE) {
      return false;
    }
    juno_io_wait(1);
  }
  return true;
}

static void juno_http_server_response_append_text(const char* text) {
  int32_t length = static_cast<int32_t>(strlen(text));
  if (length > JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE - juno_http_server_response_length) {
    juno_http_server_response_failed = true;
    return;
  }
  memcpy(juno_http_server_response_buffer + juno_http_server_response_length, text, static_cast<size_t>(length));
  juno_http_server_response_length += length;
}

static void juno_http_server_response_append_integer(int32_t value) {
  char digits[12];
  int32_t position = static_cast<int32_t>(sizeof(digits)) - 1;
  digits[position] = '\0';
  bool negative = value < 0;
  uint32_t magnitude = negative ? static_cast<uint32_t>(-(static_cast<int64_t>(value))) : static_cast<uint32_t>(value);
  do {
    digits[--position] = static_cast<char>('0' + magnitude % 10u);
    magnitude /= 10u;
  } while (magnitude != 0u);
  if (negative) digits[--position] = '-';
  juno_http_server_response_append_text(digits + position);
}

static void juno_http_server_response_head_job(void* argument) {
  auto* job = static_cast<JunoHttpServerResponseHeadJob*>(argument);
  juno_http_server_response_append_text("HTTP/1.1 ");
  juno_http_server_response_append_integer(job->status);
  juno_http_server_response_append_text(" \r\nContent-Type: ");
  juno_http_server_response_append_text(job->contentType);
  if (job->length != 0) {
    juno_http_server_response_append_text("\r\nContent-Length: ");
    juno_http_server_response_append_integer(job->length > 0 ? job->length : 0);
  }
  // Spelled Keep-Alive: HTTP/1.0 clients such as ApacheBench match the header value case-sensitively.
  if (juno_http_server_response_keep_alive) {
    juno_http_server_response_append_text("\r\nConnection: Keep-Alive\r\nKeep-Alive: timeout=");
    juno_http_server_response_append_integer(static_cast<int32_t>(juno_http_server_keep_alive_idle_ms() / 1000));
    juno_http_server_response_append_text("\r\n\r\n");
  } else {
    juno_http_server_response_append_text("\r\nConnection: close\r\n\r\n");
  }
}

static void juno_http_server_response_flush_job(void*) {
  if (juno_http_server_response_length > 0 && !juno_http_server_response_failed) {
    size_t length = static_cast<size_t>(juno_http_server_response_length);
    JunoHttpClient& client = juno_http_server_client(juno_http_server_current_slot());
    uint32_t slot = juno_http_server_current_slot();
    // A TLS transport sends its record only when flushed, so a client that has gone can show up only then.
    if (!juno_http_server_write_all(client, juno_http_server_response_buffer, length)
        || !juno_http_server_transport_flush(slot)) {
      juno_http_server_response_failed = true;
    }
  }
  juno_http_server_response_length = 0;
}

static void juno_http_server_response_flush() {
  juno_io_offload(juno_http_server_response_flush_job, nullptr);
}

static void juno_http_server_response_direct_write_job(void* argument) {
  auto* job = static_cast<JunoHttpServerDirectWriteJob*>(argument);
  size_t length = static_cast<size_t>(job->length);
  JunoHttpClient& client = juno_http_server_client(juno_http_server_current_slot());
  job->success = juno_http_server_write_all(client, job->payload, length)
      && juno_http_server_transport_flush(juno_http_server_current_slot());
}

// Large caller-owned buffers bypass the fixed response buffer when it is empty. This avoids a second copy for static
// resources while retaining the bounded buffer for small writes and partial chunks.
static bool juno_http_server_response_direct_write(const uint8_t* payload, int32_t length) {
  JunoHttpServerDirectWriteJob job = {payload, length, false};
  juno_io_offload(juno_http_server_response_direct_write_job, &job);
  return job.success;
}

// Buffers one body byte; false once the client has stopped taking bytes.
static bool juno_http_server_response_append(uint8_t value) {
  if (!juno_http_server_response_open) return true;
  if (juno_http_server_response_length == JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE) juno_http_server_response_flush();
  if (juno_http_server_response_failed) return false;
  juno_http_server_response_buffer[juno_http_server_response_length++] = value;
  return true;
}

static bool juno_http_server_response_append_bytes(const uint8_t* payload, int32_t offset, int32_t length) {
  if (!juno_http_server_response_open) return true;
  while (length > 0) {
    if (juno_http_server_response_length == 0 && length >= JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE) {
      if (!juno_http_server_response_direct_write(payload + offset, length)) {
        juno_http_server_response_failed = true;
        return false;
      }
      return true;
    }
    if (juno_http_server_response_length == JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE) juno_http_server_response_flush();
    if (juno_http_server_response_failed) return false;
    int32_t available = JUNO_HTTP_SERVER_RESPONSE_CAPACITY_VALUE - juno_http_server_response_length;
    int32_t chunk = length < available ? length : available;
    memcpy(juno_http_server_response_buffer + juno_http_server_response_length, payload + offset,
        static_cast<size_t>(chunk));
    juno_http_server_response_length += chunk;
    offset += chunk;
    length -= chunk;
  }
  return true;
}

// The body stream's writes are socket-stream calls, which check for a pending exception afterwards.
static void juno_http_server_response_raise() {
  juno_socket_raise(JUNO_SOCKET_IO, "The client closed the connection");
}

static void juno_http_server_response_end_job(void*) {
  juno_http_server_response_flush_job(nullptr);
  if (juno_http_server_response_keep_alive) return;
  juno_http_server_client(juno_http_server_current_slot()).stop();
  juno_http_server_request_keep_alive = false;
  juno_http_server_release();
}

extern "C" void juno_socket_register_output_stream(
    int32_t handle, void (*writeHook)(int32_t, const uint8_t*, int32_t, int32_t),
    void (*byteHook)(int32_t, int32_t), void (*closeHook)(int32_t), void (*flushHook)(int32_t));

static void juno_http_server_response_stream_write(int32_t, const uint8_t* payload, int32_t offset, int32_t length) {
  if (payload == nullptr || offset < 0 || length < 0) return;
  if (!juno_http_server_response_append_bytes(payload, offset, length)) {
    juno_http_server_response_raise();
  }
}

static void juno_http_server_response_stream_write_byte(int32_t, int32_t value) {
  if (!juno_http_server_response_append(static_cast<uint8_t>(value))) juno_http_server_response_raise();
}

// OutputStream.flush(): sends the buffered body now, so small writes such as Server-Sent Events reach the client at
// once instead of waiting for the buffer to fill or the response to end. A response with no length runs until the client
// goes; a client that has closed its end is gone, but writes to it can keep succeeding for a while before one fails, so
// such a stream asks first and ends at once instead of holding its worker until a later write fails (#635).
static void juno_http_server_response_stream_flush(int32_t) {
  if (!juno_http_server_response_open) return;
  if (juno_http_server_response_unbounded && !juno_http_server_response_failed
      && juno_http_server_transport_peer_closed(juno_http_server_client(juno_http_server_current_slot()))) {
    juno_http_server_response_failed = true;
  }
  juno_http_server_response_flush();
  if (juno_http_server_response_failed) juno_http_server_response_raise();
}

static void juno_http_server_response_stream_close(int32_t) {
  if (!juno_http_server_response_open) return;
  juno_http_server_response_open = false;
  juno_io_offload(juno_http_server_response_end_job, nullptr);
}

extern "C" void juno_http_server_response_stream(int32_t handle) {
  juno_socket_register_output_stream(handle, juno_http_server_response_stream_write,
      juno_http_server_response_stream_write_byte, juno_http_server_response_stream_close,
      juno_http_server_response_stream_flush);
}

extern "C" void juno_http_server_response_begin(int32_t status, const char* contentType, int32_t length) {
  juno_http_server_response_length = 0;
  juno_http_server_response_open = true;
  juno_http_server_response_failed = false;
  juno_http_server_response_unbounded = length == 0;
  // Unknown-length responses (length == 0) require connection close for framing; -1 is the JDK no-body form.
  juno_http_server_response_keep_alive = juno_http_server_request_keep_alive && length != 0;
  JunoHttpServerResponseHeadJob job = {status, contentType, length};
  juno_io_offload(juno_http_server_response_head_job, &job);
}

extern "C" void juno_http_server_response_write_byte(int32_t value) {
  juno_http_server_response_append(static_cast<uint8_t>(value));
}

// Sends a linked read-only resource without copying it into the response staging buffer.
extern "C" void juno_http_server_respond_flash(int32_t status, const char* contentType,
    const uint8_t* payload, int32_t length) {
  if (payload == nullptr || length < 0) return;
  juno_http_server_response_begin(status, contentType, length);
  if (juno_http_server_response_length > 0) juno_http_server_response_flush();
  if (length > 0 && !juno_http_server_response_direct_write(payload, length)) {
    juno_http_server_response_failed = true;
  }
  juno_http_server_response_open = false;
  juno_io_offload(juno_http_server_response_end_job, nullptr);
}
