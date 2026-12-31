
extern "C" uint32_t juno_http_server_current_device();
extern "C" void juno_http_server_set_current_device(uint32_t device);

static uint32_t juno_http_server_current_slot() {
  uint32_t device = juno_http_server_current_device();
  return device >= JUNO_IO_HTTP_FIRST && device < JUNO_IO_HTTP_FIRST + JUNO_HTTP_SERVER_MAX_WORKERS
      ? device - JUNO_IO_HTTP_FIRST : 0u;
}

// Bytes of a response collected before they are sent. A transport may raise it (ESP32's HTTPS transport, to keep a normal
// response in one TLS record); every worker's buffer is sized from it.
#ifndef JUNO_HTTP_SERVER_RESPONSE_CAPACITY
#define JUNO_HTTP_SERVER_RESPONSE_CAPACITY 512
#endif

struct JunoHttpServerState {
  char method[8];
  char path[96];
  int32_t contentLength;
  bool requestKeepAlive;
${JUNO_HTTP_SERVER_HEADER_STATE}
  const uint8_t* requestData;
  int32_t requestLength;
  int32_t requestPosition;
  int32_t requestUnread;
  uint8_t responseBuffer[JUNO_HTTP_SERVER_RESPONSE_CAPACITY];
  int32_t responseLength;
  bool responseOpen;
  bool responseKeepAlive;
  bool responseFailed;
  bool responseUnbounded;
};

static JunoHttpServerState juno_http_server_states[JUNO_HTTP_SERVER_MAX_WORKERS] = {};

static JunoHttpServerState& juno_http_server_state() {
  return juno_http_server_states[juno_http_server_current_slot()];
}

#define juno_http_server_method_buf (juno_http_server_state().method)
#define juno_http_server_path_buf (juno_http_server_state().path)
#define juno_http_server_content_length_value (juno_http_server_state().contentLength)
#define juno_http_server_request_keep_alive (juno_http_server_state().requestKeepAlive)
${JUNO_HTTP_SERVER_HEADER_MACROS}
#define juno_http_server_request_data (juno_http_server_state().requestData)
#define juno_http_server_request_length (juno_http_server_state().requestLength)
#define juno_http_server_request_position (juno_http_server_state().requestPosition)
#define juno_http_server_request_unread (juno_http_server_state().requestUnread)
#define juno_http_server_response_buffer (juno_http_server_state().responseBuffer)
#define juno_http_server_response_length (juno_http_server_state().responseLength)
#define juno_http_server_response_open (juno_http_server_state().responseOpen)
#define juno_http_server_response_keep_alive (juno_http_server_state().responseKeepAlive)
#define juno_http_server_response_failed (juno_http_server_state().responseFailed)
#define juno_http_server_response_unbounded (juno_http_server_state().responseUnbounded)

// Set by the request parser and consumed by the response shim. It remains true while a connection is reused: an
// HTTP/1.1 one unless it sent Connection: close, an HTTP/1.0 one (ApacheBench's ab -k) only if it sent
// Connection: Keep-Alive.
static constexpr int32_t JUNO_HTTP_SERVER_DISCONNECTED_POLLS = 3;
static constexpr int32_t JUNO_HTTP_SERVER_MAX_HEADER_BYTES = 2048;
static constexpr unsigned long JUNO_HTTP_SERVER_IDLE_MS = 1000;

// Whether the client is still connected, asked while a request is read. A transport whose library cannot be relied on
// to tell overloads this for its client type (ESP32's does); the rest ask the client.
template <typename Client>
static bool juno_http_server_transport_connected(Client& client) {
  return client.connected();
}

// How long a new connection may stay silent before its first request: JUNO_HTTP_SERVER_IDLE_MS, unless the transport
// overloads this for its client type (the TLS transport does, for connections that have just finished a handshake).
template <typename Client>
static unsigned long juno_http_server_first_request_idle_ms(Client&, unsigned long plainMillis) {
  return plainMillis;
}

// Whether another connection is queued on the listener, for servers whose core can tell without accepting it (ESP32's
// and the Pico's WiFiServer::hasClient()). The second overloads answer for the rest (UNO R4 WiFiS3, Portenta Mbed).
template <typename Server>
static auto juno_http_server_pending_client(Server* server, int) -> decltype(server->hasClient(), bool()) {
  return server != nullptr && server->hasClient();
}

template <typename Server>
static bool juno_http_server_pending_client(Server*, long) {
  return false;
}

template <typename Server>
static constexpr auto juno_http_server_detects_pending(Server* server, int) -> decltype(server->hasClient(), bool()) {
  return true;
}

template <typename Server>
static constexpr bool juno_http_server_detects_pending(Server*, long) {
  return false;
}

// How long a reused (keep-alive) connection may stay silent before its next request. A server that can see a queued
// client waits JUNO_HTTP_SERVER_KEEP_ALIVE_MS and gives the idle connection up as soon as one queues; one that cannot
// waits only JUNO_HTTP_SERVER_IDLE_MS, since every idle connection holds a worker the queued clients wait behind.
// Responses advertise it as Keep-Alive: timeout=..., so clients stop reusing a connection the server is about to drop.
static constexpr unsigned long JUNO_HTTP_SERVER_KEEP_ALIVE_MS = 5000;
static unsigned long juno_http_server_keep_alive_idle_ms() {
  return juno_http_server_detects_pending(juno_http_server_instance, 0) ? JUNO_HTTP_SERVER_KEEP_ALIVE_MS
                                                                         : JUNO_HTTP_SERVER_IDLE_MS;
}

// Set when a worker gives up its idle connection for a queued client, and cleared when a worker starts on a new
// connection, so a second idle worker keeps its connection instead of closing it for the same queued client. The claim
// lapses after JUNO_HTTP_SERVER_YIELD_CLAIM_MS in case that client left before it was accepted.
static constexpr unsigned long JUNO_HTTP_SERVER_YIELD_CLAIM_MS = 100;
static constexpr unsigned long JUNO_HTTP_SERVER_PENDING_POLL_MS = 5;
static volatile bool juno_http_server_yield_claimed = false;
static volatile unsigned long juno_http_server_yield_claimed_at = 0;

static void juno_http_server_transport_release(uint32_t slot);
static bool juno_http_server_transport_flush(uint32_t slot);

static void juno_http_server_release() {
  uint32_t device = juno_http_server_current_device();
  uint32_t slot = juno_http_server_current_slot();
  juno_http_server_transport_release(slot);
  if (device != 0u) {
    juno_http_release(device);
    juno_http_server_set_current_device(0u);
  }
}

// Cancelled while it waits for a request: drop the client, so the next accept() starts afresh.
static void juno_http_server_abort(void*) {
  juno_http_server_request_keep_alive = false;
  juno_http_server_client(juno_http_server_current_slot()).stop();
  juno_http_server_release();
}

static void juno_http_server_end_job(void*) {
  if (juno_http_server_instance == nullptr) return;
  juno_http_server_instance->end();
  juno_http_server_instance = nullptr;
}

// Closes the listener. A worker that is reading a request keeps its own client, and finds no listener after it.
extern "C" void juno_http_server_end() {
  juno_io_offload(juno_http_server_end_job, nullptr);
}

// A worker that stops serving gives back the connection it kept open for a next request, with its lease: a server
// started later needs both.
extern "C" void juno_http_server_disconnect() {
  if (juno_http_server_current_device() != 0u) juno_io_offload(juno_http_server_abort, nullptr);
}

struct JunoHttpServerAcceptJob {
  uint8_t* bodyBuffer;
  int32_t bodyBufferLength;
  int32_t result;
};

static int32_t juno_http_server_accept_request(uint8_t* bodyBuffer, int32_t bodyBufferLength);
// Set once a JDK HttpExchange registers its request body, which then learns each accepted body's length and how many
// of its bytes accept() left unread: a body larger than the buffer is read on from the client as the program reads it.
static void (*juno_http_server_request_received)(const uint8_t* bodyBuffer, int32_t length, int32_t unread) = nullptr;

static void juno_http_server_accept_job(void* argument) {
  auto* job = static_cast<JunoHttpServerAcceptJob*>(argument);
  job->result = juno_http_server_accept_request(job->bodyBuffer, job->bodyBufferLength);
}

extern "C" int32_t juno_http_server_accept(uint8_t* bodyBuffer, int32_t bodyBufferLength) {
  if (juno_http_server_current_device() == 0u) {
    juno_http_server_set_current_device(juno_http_acquire(nullptr, juno_http_server_abort));
  }
  JunoHttpServerAcceptJob job = {bodyBuffer, bodyBufferLength, -1};
  juno_io_offload(juno_http_server_accept_job, &job);
  return job.result;
}

static int32_t juno_http_server_accept_request(uint8_t* bodyBuffer, int32_t bodyBufferLength) {
  // There are more HTTP leases than a transport may have client slots (the UNO R4 and Portenta transports keep one). A
  // worker whose lease has no slot of its own would share slot 0's client and request state with the worker answering
  // it, and read, clear or close that connection (a browser's 404 for "/"): it gives the lease back and waits instead.
  uint32_t device = juno_http_server_current_device();
  if (device < JUNO_IO_HTTP_FIRST || device >= JUNO_IO_HTTP_FIRST + JUNO_HTTP_SERVER_MAX_WORKERS) {
    if (device != 0u) juno_http_release(device);
    juno_http_server_set_current_device(0u);
    return -1;
  }
  uint32_t slot = juno_http_server_current_slot();
  if (!juno_http_server_next_client(slot)) return -1;
  JunoHttpClient& client = juno_http_server_client(slot);
  // A connection kept open by the previous response is reused; any other one was just accepted.
  const bool reused = juno_http_server_request_keep_alive;
  if (!reused) juno_http_server_yield_claimed = false;
${JUNO_HTTP_SERVER_HEADER_RESET}  juno_http_server_content_length_value = -1;

  int32_t methodLength = 0;
  int32_t pathLength = 0;
  int32_t requestLinePhase = 0; // 0 = method, 1 = path, 2 = skip rest of the line
  bool gotRequestLine = false;
  bool inBody = false;
  char recent[4] = {0, 0, 0, 0};
  bool hasContentLength = false;
  bool inContentLengthValue = false;
  int32_t contentLength = 0;
  int32_t contentLengthMatch = 0;
  const char* contentLengthMarker = "content-length:";
  int32_t written = 0;
  bool complete = false;
  int32_t disconnectedPolls = 0;
  int32_t headerBytes = 0;
  int32_t versionMinor = -1; // 1 for HTTP/1.1, 0 for HTTP/1.0, -1 for anything else
  bool connectionClose = false;
  bool connectionKeepAlive = false;
  int32_t versionMatch = 0;
  int32_t connectionCloseMatch = 0;
  int32_t connectionKeepAliveMatch = 0;
  const char* versionMarker = "HTTP/1.";
  const char* connectionCloseMarker = "connection: close";
  const char* connectionKeepAliveMarker = "connection: keep-alive";
  const unsigned long idleMillis = reused
      ? juno_http_server_keep_alive_idle_ms() : juno_http_server_first_request_idle_ms(client, JUNO_HTTP_SERVER_IDLE_MS);

  // A client may send its request in several TCP segments, and on the UNO R4 WiFi available(), connected() and read()
  // are each a round trip to the WiFi module that can fail once without the peer having gone. So a gap in the data, a
  // failed read or a single "not connected" only waits for more; the peer counts as gone after several in a row.
  // Browsers open spare connections that may never send a request; worker admission remains bounded:
  // a connection silent for JUNO_HTTP_SERVER_IDLE_MS is dropped, so it cannot hold up the requests queued behind it.
  // Elapsed time is measured by subtraction, which stays correct when millis() wraps around (every ~49.7 days);
  // comparing against started + 5000 would overflow near the wrap and end the wait at once.
  const unsigned long started = millis();
  bool receivedAny = false;
  unsigned long lastPendingPoll = started;
  while (millis() - started < 5000) {
    if (!client.available()) {
      if (!receivedAny && millis() - started >= idleMillis) break;
      // An idle reused connection must not keep a queued client waiting: close it and let this worker accept that one.
      if (reused && !receivedAny && millis() - lastPendingPoll >= JUNO_HTTP_SERVER_PENDING_POLL_MS) {
        lastPendingPoll = millis();
        bool claimed = juno_http_server_yield_claimed
            && millis() - juno_http_server_yield_claimed_at < JUNO_HTTP_SERVER_YIELD_CLAIM_MS;
        if (!claimed && juno_http_server_pending_client(juno_http_server_instance, 0)) {
          juno_http_server_yield_claimed = true;
          juno_http_server_yield_claimed_at = millis();
          break;
        }
      }
      if (!juno_http_server_transport_connected(client) && ++disconnectedPolls >= JUNO_HTTP_SERVER_DISCONNECTED_POLLS) {
        break;
      }
      juno_io_wait(1);
      continue;
    }
    int value = client.read();
    if (value < 0) {
      juno_io_wait(1);
      continue;
    }
    disconnectedPolls = 0;
    receivedAny = true;
    char c = static_cast<char>(value);
    if (!inBody && ++headerBytes > JUNO_HTTP_SERVER_MAX_HEADER_BYTES) break;

    if (!gotRequestLine) {
      if (requestLinePhase == 0) {
        if (c == ' ') {
          requestLinePhase = 1;
        } else if (methodLength < static_cast<int32_t>(sizeof(juno_http_server_method_buf)) - 1) {
          juno_http_server_method_buf[methodLength++] = c;
        }
      } else if (requestLinePhase == 1) {
        if (c == ' ') {
          requestLinePhase = 2;
        } else if (pathLength < static_cast<int32_t>(sizeof(juno_http_server_path_buf)) - 1) {
          juno_http_server_path_buf[pathLength++] = c;
        }
      } else if (c == '\n') {
        if (versionMatch != 8) versionMinor = -1;
        gotRequestLine = true;
        // The request line's CRLF starts the blank-line match, so a request with no headers ends too.
        recent[2] = '\r';
        recent[3] = '\n';
      } else if (versionMatch >= 0 && versionMatch < 7 && c == versionMarker[versionMatch]) {
        versionMatch++;
      } else if (versionMatch == 7 && (c == '0' || c == '1')) {
        versionMinor = c - '0';
        versionMatch = 8;
      } else if (c != '\r') {
        versionMatch = -1;
      }
      continue;
    }

    if (!inBody) {
      char lower = (c >= 'A' && c <= 'Z') ? static_cast<char>(c - 'A' + 'a') : c;
      if (connectionCloseMatch < 17 && lower == connectionCloseMarker[connectionCloseMatch]) {
        connectionCloseMatch++;
        if (connectionCloseMatch == 17) {
          connectionClose = true;
          connectionCloseMatch = 0;
        }
      } else {
        connectionCloseMatch = lower == connectionCloseMarker[0] ? 1 : 0;
      }
      if (connectionKeepAliveMatch < 22 && lower == connectionKeepAliveMarker[connectionKeepAliveMatch]) {
        connectionKeepAliveMatch++;
        if (connectionKeepAliveMatch == 22) {
          connectionKeepAlive = true;
          connectionKeepAliveMatch = 0;
        }
      } else {
        connectionKeepAliveMatch = lower == connectionKeepAliveMarker[0] ? 1 : 0;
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
${JUNO_HTTP_SERVER_HEADER_CAPTURE}      recent[0] = recent[1];
      recent[1] = recent[2];
      recent[2] = recent[3];
      recent[3] = c;
      if (recent[0] == '\r' && recent[1] == '\n' && recent[2] == '\r' && recent[3] == '\n') {
        inBody = true;
        if (!hasContentLength || contentLength <= 0) {
          complete = true;
          break;
        }
      }
      continue;
    }

    if (written < bodyBufferLength) bodyBuffer[written] = static_cast<uint8_t>(c);
    written++;
    if (written >= contentLength) {
      complete = true;
      break;
    }
    if (written == bodyBufferLength && juno_http_server_request_received != nullptr) {
      // The rest stays with the client, for the program's request body stream to read.
      complete = true;
      break;
    }
  }
  if (!complete) {
    // A request cut off before its headers (or declared body) ended must not reach the program: its partial path
    // would be answered as if the client had asked for it, e.g. a 404 for a uuid that does exist.
    juno_http_server_request_keep_alive = false;
    client.stop();
    // Cleared before the release: without a lease these name slot 0, whose request another worker may be reading.
    juno_http_server_method_buf[0] = '\0';
    juno_http_server_path_buf[0] = '\0';
    juno_http_server_release();
    return -1;
  }
  juno_http_server_method_buf[methodLength] = '\0';
  juno_http_server_path_buf[pathLength] = '\0';
  juno_http_server_request_keep_alive =
      !connectionClose && (versionMinor == 1 || (versionMinor == 0 && connectionKeepAlive));
  if (hasContentLength) juno_http_server_content_length_value = contentLength;
  int32_t received = written < bodyBufferLength ? written : bodyBufferLength;
  if (juno_http_server_request_received != nullptr) {
    int32_t unread = hasContentLength && contentLength > written ? contentLength - written : 0;
    juno_http_server_request_received(bodyBuffer, received, unread);
  }
  return received;
}

${JUNO_HTTP_SERVER_HEADER_LOOKUP}extern "C" int32_t juno_http_server_content_length() {
  return juno_http_server_content_length_value;
}

// The request buffers are already null-terminated and outlive the call, so they are returned as-is
// rather than copied into the arena.
extern "C" int32_t juno_http_server_method() {
  return static_cast<int32_t>(reinterpret_cast<intptr_t>(juno_http_server_method_buf));
}

extern "C" int32_t juno_http_server_path() {
  return static_cast<int32_t>(reinterpret_cast<intptr_t>(juno_http_server_path_buf));
}

struct JunoHttpServerRespondJob {
  int32_t status;
  const char* contentType;
  const char* body;
  int32_t bodyLength;
};

static void juno_http_server_respond_job(void* argument) {
  auto* job = static_cast<JunoHttpServerRespondJob*>(argument);
  int32_t status = job->status;
  const char* contentType = job->contentType;
  const char* body = job->body;
  int32_t bodyLength = job->bodyLength;
  JunoHttpClient& client = juno_http_server_client(juno_http_server_current_slot());
  client.print("HTTP/1.1 ");
  client.print(status);
  client.print(" \r\nContent-Type: ");
  client.print(contentType);
  client.print("\r\nContent-Length: ");
  client.print(bodyLength);
  client.print("\r\nConnection: close\r\n\r\n");
  client.write(reinterpret_cast<const uint8_t*>(body), static_cast<size_t>(bodyLength));
  client.stop();
  juno_http_server_request_keep_alive = false;
  juno_http_server_release();
}

static void juno_http_server_respond_bytes(int32_t status, const char* contentType,
                                             const char* body, int32_t bodyLength) {
  JunoHttpServerRespondJob job = {status, contentType, body, bodyLength};
  juno_io_offload(juno_http_server_respond_job, &job);
}

extern "C" void juno_http_server_respond(int32_t status, const char* contentType, const char* body) {
  juno_http_server_respond_bytes(status, contentType, body, static_cast<int32_t>(strlen(body)));
}
