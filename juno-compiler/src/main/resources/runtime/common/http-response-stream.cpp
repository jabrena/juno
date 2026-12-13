
// java.net.http's BodyHandlers.ofInputStream(): open sends the request and reads the status line and the headers;
// the body stays on the connection, read through the one InputStream the program registers (common/streams.cpp),
// a piece at a time into the program's own buffer, so a body of any size needs no buffer of the board's. The board
// keeps one such body open: a later open, the body's end, or closing the stream closes the connection.
extern "C" void juno_input_stream_register_closable(int32_t handle, int32_t (*available)(int32_t),
                                                    int32_t (*read)(int32_t),
                                                    int32_t (*readBytes)(int32_t, uint8_t*, int32_t, int32_t),
                                                    void (*close)(int32_t));

struct JunoHttpOpenBody {
  void* client;
  int (*available)(void*);
  int (*read)(void*);
  bool (*connected)(void*);
  void (*stop)(void*);
  bool chunked;
  bool known;
  // The bytes left: of the body when its length is known, else of the current chunk.
  int32_t remaining;
  // 0 = reading a chunk's hex size, 1 = its data, 2 = the CRLF after it, 3 = the last chunk was read.
  int32_t chunkState;
  int32_t chunkSize;
  bool chunkExtension;
};

static JunoHttpOpenBody juno_http_open_body = {nullptr, nullptr, nullptr, nullptr, nullptr, false, false, 0, 0, 0,
                                               false};

template <typename Client>
static int juno_http_body_available(void* client) {
  return static_cast<Client*>(client)->available();
}

template <typename Client>
static int juno_http_body_read_byte(void* client) {
  return static_cast<Client*>(client)->read();
}

template <typename Client>
static bool juno_http_body_connected(void* client) {
  return static_cast<Client*>(client)->connected();
}

template <typename Client>
static void juno_http_body_stop(void* client) {
  static_cast<Client*>(client)->stop();
}

static void juno_http_body_close_job(void*) {
  JunoHttpOpenBody& body = juno_http_open_body;
  if (body.client != nullptr) body.stop(body.client);
  body.client = nullptr;
}

// Closes the open body, if any: its connection is not read again.
static void juno_http_body_close() {
  if (juno_http_open_body.client == nullptr) return;
  JunoHttpGuard guard;
  juno_io_offload(juno_http_body_close_job, nullptr);
}

struct JunoHttpOpenJob {
  const char* method;
  const char* host;
  int32_t port;
  const char* path;
  const uint8_t* requestHeadersBuffer;
  int32_t requestHeadersLength;
  const uint8_t* requestBodyBuffer;
  int32_t requestBodyLength;
  uint8_t* headersBuffer;
  int32_t headersBufferLength;
  int32_t* statusAndHeadersLength;
  void* client;
  int32_t result;
};

// Sends the request and reads the response up to its blank line, as juno_http_request does, leaving the body.
template <typename Client>
static void juno_http_open_job(void* argument) {
  JunoHttpOpenJob* job = static_cast<JunoHttpOpenJob*>(argument);
  Client& client = *static_cast<Client*>(job->client);
  job->statusAndHeadersLength[0] = 0;
  job->statusAndHeadersLength[1] = 0;
  job->result = -2;
  if (!juno_http_connect(client, job->host, job->port)) {
    client.stop();
    return;
  }
  juno_http_send(client, job->method, job->host, job->path, nullptr, job->requestHeadersBuffer,
                 job->requestHeadersLength, job->requestBodyBuffer, job->requestBodyLength);
  const unsigned long deadline = millis() + juno_http_timeout_ms;
  const bool noResponseBody = juno_http_method_is(job->method, "HEAD") || juno_http_method_is(job->method, "CONNECT");
  bool inStatusLine = true;
  int32_t statusLinePhase = 0;
  int32_t statusValue = 0;
  int32_t headersWritten = 0;
  char recent[4] = {0, 0, 0, 0};
  bool chunked = false;
  int32_t chunkedMatch = 0;
  const char* chunkedMarker = "chunked";
  bool hasContentLength = false;
  bool inContentLengthValue = false;
  int32_t contentLength = 0;
  int32_t contentLengthMatch = 0;
  const char* contentLengthMarker = "content-length:";
  bool headersDone = false;
  int availableBytes = 0;
  while (!headersDone) {
    if (availableBytes == 0) availableBytes = client.available();
    if (availableBytes <= 0) {
      availableBytes = 0;
      if (!client.connected()) break;
      if (static_cast<long>(millis() - deadline) >= 0) break;
      juno_io_wait(1);
      continue;
    }
    int value = client.read();
    if (value < 0) break;
    availableBytes--;
    char c = static_cast<char>(value);
    if (inStatusLine) {
      if (statusLinePhase == 0) {
        if (c == ' ') statusLinePhase = 1;
      } else if (statusLinePhase == 1) {
        if (c >= '0' && c <= '9') statusValue = statusValue * 10 + (c - '0');
        else statusLinePhase = 2;
      }
      if (c == '\n') inStatusLine = false;
      continue;
    }
    char lower = (c >= 'A' && c <= 'Z') ? static_cast<char>(c - 'A' + 'a') : c;
    if (lower == chunkedMarker[chunkedMatch]) {
      chunkedMatch++;
      if (chunkedMarker[chunkedMatch] == 0) chunked = true;
    } else {
      chunkedMatch = (lower == chunkedMarker[0]) ? 1 : 0;
    }
    if (inContentLengthValue) {
      if (c >= '0' && c <= '9') contentLength = contentLength * 10 + (c - '0');
      else if (c != ' ') inContentLengthValue = false;
    } else if (lower == contentLengthMarker[contentLengthMatch]) {
      contentLengthMatch++;
      if (contentLengthMarker[contentLengthMatch] == 0) {
        inContentLengthValue = true;
        hasContentLength = true;
        contentLength = 0;
      }
    } else {
      contentLengthMatch = (lower == contentLengthMarker[0]) ? 1 : 0;
    }
    recent[0] = recent[1];
    recent[1] = recent[2];
    recent[2] = recent[3];
    recent[3] = c;
    if (headersWritten < job->headersBufferLength) job->headersBuffer[headersWritten] = static_cast<uint8_t>(c);
    headersWritten++;
    headersDone = recent[0] == '\r' && recent[1] == '\n' && recent[2] == '\r' && recent[3] == '\n';
  }
  job->statusAndHeadersLength[0] = statusValue;
  job->statusAndHeadersLength[1] = headersWritten < job->headersBufferLength ? headersWritten
                                                                             : job->headersBufferLength;
  if (!headersDone) {
    // No complete response within the timeout: status 0, as juno_http_request reports it, and nothing to read.
    client.stop();
    job->result = statusValue == 0 ? -1 : -2;
    return;
  }
  JunoHttpOpenBody& body = juno_http_open_body;
  body.client = &client;
  body.available = juno_http_body_available<Client>;
  body.read = juno_http_body_read_byte<Client>;
  body.connected = juno_http_body_connected<Client>;
  body.stop = juno_http_body_stop<Client>;
  body.chunked = !noResponseBody && chunked;
  body.known = noResponseBody || (!chunked && hasContentLength);
  body.remaining = noResponseBody ? 0 : (body.known ? contentLength : 0);
  body.chunkState = 0;
  body.chunkSize = 0;
  body.chunkExtension = false;
  job->result = body.known ? body.remaining : -1;
  if (body.known && body.remaining == 0) {
    // An empty body (a 204, a HEAD) is complete at the blank line.
    client.stop();
    body.client = nullptr;
  }
}

template <typename Client>
static int32_t juno_http_open(Client& client, const char* host, int32_t port, const char* method, const char* target,
                              const uint8_t* requestHeadersBuffer, int32_t requestHeadersLength,
                              const uint8_t* requestBodyBuffer, int32_t requestBodyLength,
                              uint8_t* headersBuffer, int32_t headersBufferLength, int32_t* statusAndHeadersLength) {
  statusAndHeadersLength[0] = 0;
  statusAndHeadersLength[1] = 0;
  if (host == nullptr || method == nullptr || target == nullptr || requestHeadersLength < 0
      || requestBodyLength < -1 || headersBufferLength < 0) {
    return -2;
  }
  juno_http_body_close();
  JunoHttpOpenJob job = {method, host, port, target, requestHeadersBuffer, requestHeadersLength,
                         requestBodyBuffer, requestBodyLength, headersBuffer, headersBufferLength,
                         statusAndHeadersLength, &client, -2};
  JunoHttpGuard guard(&client, [](void* handle) {
    static_cast<Client*>(handle)->stop();
  });
  juno_io_offload(juno_http_open_job<Client>, &job);
  // A timeout leaves status 0 and no body to read: the client reports it as a timeout or as status 0.
  return job.result;
}

struct JunoHttpReadJob {
  uint8_t* buffer;
  int32_t length;
  int32_t result;
};

// Whether the body has nothing more to give: its length was read, or its last chunk.
static bool juno_http_body_ended(const JunoHttpOpenBody& body) {
  return body.chunked ? body.chunkState == 3 : (body.known && body.remaining == 0);
}

// Reads up to job->length body bytes: waits for the first within the timeout, then takes only what has arrived.
static void juno_http_body_read_job(void* argument) {
  JunoHttpReadJob* job = static_cast<JunoHttpReadJob*>(argument);
  JunoHttpOpenBody& body = juno_http_open_body;
  int32_t count = 0;
  const unsigned long deadline = millis() + juno_http_timeout_ms;
  while (count < job->length && !juno_http_body_ended(body)) {
    if (body.available(body.client) <= 0) {
      if (count > 0 || !body.connected(body.client)) break;
      if (static_cast<long>(millis() - deadline) >= 0) break;
      juno_io_wait(1);
      continue;
    }
    int value = body.read(body.client);
    if (value < 0) break;
    char c = static_cast<char>(value);
    if (!body.chunked) {
      job->buffer[count++] = static_cast<uint8_t>(value);
      if (body.known) body.remaining--;
      continue;
    }
    switch (body.chunkState) {
      case 0:
        if (c == '\r') break;
        if (c == '\n') {
          body.remaining = body.chunkSize;
          body.chunkSize = 0;
          body.chunkExtension = false;
          body.chunkState = body.remaining == 0 ? 3 : 1;
          break;
        }
        if (body.chunkExtension) break;
        if (c >= '0' && c <= '9') body.chunkSize = body.chunkSize * 16 + (c - '0');
        else if (c >= 'a' && c <= 'f') body.chunkSize = body.chunkSize * 16 + (c - 'a' + 10);
        else if (c >= 'A' && c <= 'F') body.chunkSize = body.chunkSize * 16 + (c - 'A' + 10);
        else body.chunkExtension = true;
        break;
      case 1:
        job->buffer[count++] = static_cast<uint8_t>(value);
        body.remaining--;
        if (body.remaining == 0) body.chunkState = 2;
        break;
      case 2:
        if (c == '\n') body.chunkState = 0;
        break;
      default:
        break;
    }
  }
  job->result = count > 0 ? count : -1;
  if (count == 0 || juno_http_body_ended(body)) {
    // The end of the body, or nothing more within the timeout: free the connection now, not at close.
    body.stop(body.client);
    body.client = nullptr;
  }
}

static int32_t juno_http_body_read_bytes(int32_t, uint8_t* buffer, int32_t offset, int32_t length) {
  if (juno_http_open_body.client == nullptr || buffer == nullptr || offset < 0 || length <= 0) {
    return length == 0 && juno_http_open_body.client != nullptr ? 0 : -1;
  }
  JunoHttpReadJob job = {buffer + offset, length, -1};
  JunoHttpGuard guard;
  juno_io_offload(juno_http_body_read_job, &job);
  return job.result;
}

static int32_t juno_http_body_read(int32_t handle) {
  uint8_t value;
  return juno_http_body_read_bytes(handle, &value, 0, 1) == 1 ? value : -1;
}

// The bytes that can be read without waiting: none for a chunked body, whose framing the count would include.
static int32_t juno_http_body_available_bytes(int32_t) {
  JunoHttpOpenBody& body = juno_http_open_body;
  if (body.client == nullptr || body.chunked) return 0;
  int32_t ready = body.available(body.client);
  if (ready < 0) ready = 0;
  return body.known && ready > body.remaining ? body.remaining : ready;
}

static void juno_http_body_close_stream(int32_t) {
  juno_http_body_close();
}

extern "C" void juno_http_response_stream(int32_t handle) {
  juno_input_stream_register_closable(handle, juno_http_body_available_bytes, juno_http_body_read,
                                      juno_http_body_read_bytes, juno_http_body_close_stream);
}
