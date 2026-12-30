
// HttpsServer on the UNO Q. The listener on Linux only carries bytes, so the TLS session runs here on the MCU, with the
// BearSSL library (JunoBearSSL) that the Maven plugin hands to arduino-cli, over the accepted bridge connection.
#include <bearssl.h>
#include <stdio.h>

static constexpr unsigned long JUNO_HTTPS_HANDSHAKE_MILLIS = 10000;
// A client that sends nothing for this long during its handshake is dropped: the others wait behind it.
static constexpr unsigned long JUNO_HTTPS_SILENCE_MILLIS = 3000;
static constexpr unsigned long JUNO_HTTPS_WRITE_STALL_MILLIS = 5000;
static constexpr unsigned long JUNO_HTTPS_CLOSE_MILLIS = 2000;
// A client that has just finished a handshake may take a while to send its request.
static constexpr unsigned long JUNO_HTTPS_FIRST_REQUEST_MILLIS = 3000;
static constexpr size_t JUNO_HTTPS_DER_CAPACITY = 2048;
static constexpr size_t JUNO_HTTPS_CHAIN_LENGTH = 3;
// Each cached session takes 100 bytes; a resumed session skips the key exchange on the next connection.
static constexpr size_t JUNO_HTTPS_SESSION_CACHE_BYTES = 8 * 100;

extern "C" int z_impl_sys_csrand_get(void* target, uint32_t length);

static bool juno_https_configured = false;
static br_ssl_server_context juno_https_server;
static unsigned char juno_https_io[BR_SSL_BUFSIZE_BIDI];
static br_ssl_session_cache_lru juno_https_cache;
static unsigned char juno_https_cache_store[JUNO_HTTPS_SESSION_CACHE_BYTES];
static unsigned char juno_https_certificate_der[JUNO_HTTPS_DER_CAPACITY];
static br_x509_certificate juno_https_chain[JUNO_HTTPS_CHAIN_LENGTH];
static br_skey_decoder_context juno_https_key;

// The connection the shared request parser reads from: the plain bridge client after begin(), or a BearSSL server
// session over it after beginTls(). The engine is driven by hand, one socket transfer at a time.
class JunoHttpsServerClient {
 public:
  // Starts on the client the listener has just handed over: true once it can be read, after the handshake with TLS.
  bool open() {
    secure = false;
    socketFailed = false;
    if (!juno_https_configured) return true;
    while (handshake == RUNNING) juno_io_wait(2);
    bool opened = handshake == DONE;
    handshake = NONE;
    if (!opened) {
      socket().stop();
      return false;
    }
    secure = true;
    return true;
  }

  // Marks the handshake as running, before the listener's thread is told to do it.
  void expectHandshake() {
    abandoned = false;
    handshake = RUNNING;
  }

  // The key exchange needs more stack than a carrier has, so the listener's thread does it.
  void shakeHands() {
    handshake = negotiate() ? DONE : FAILED;
  }

  // Whether the connection finished a TLS handshake, rather than being served as plain HTTP.
  bool isSecure() const {
    return secure;
  }

  int available() {
    if (!secure) return socket().available();
    while (!(state() & (BR_SSL_RECVAPP | BR_SSL_CLOSED)) && pump()) {
    }
    if (!(state() & BR_SSL_RECVAPP)) return 0;
    size_t length;
    br_ssl_engine_recvapp_buf(engine(), &length);
    return static_cast<int>(length);
  }

  bool connected() {
    if (!secure) return socket().connected();
    unsigned current = state();
    return (current & BR_SSL_RECVAPP) || (!(current & BR_SSL_CLOSED) && socket().connected());
  }

  // Whether the client has finished, with nothing of it left to read. A TLS client says so before it disconnects.
  bool peerClosed() {
    return available() <= 0 && !connected();
  }

  int read() {
    if (!secure) return socket().read();
    if (available() <= 0) return -1;
    size_t length;
    int value = br_ssl_engine_recvapp_buf(engine(), &length)[0];
    br_ssl_engine_recvapp_ack(engine(), 1);
    return value;
  }

  // Over TLS the bytes collect in the engine's record, which leaves when it fills or the response is flushed.
  size_t write(const uint8_t* data, size_t length) {
    if (!secure) return socket().write(data, length);
    size_t written = 0;
    while (written < length && waitFor(BR_SSL_SENDAPP, JUNO_HTTPS_WRITE_STALL_MILLIS)) {
      size_t room;
      unsigned char* target = br_ssl_engine_sendapp_buf(engine(), &room);
      size_t chunk = length - written < room ? length - written : room;
      memcpy(target, data + written, chunk);
      br_ssl_engine_sendapp_ack(engine(), chunk);
      written += chunk;
    }
    return written;
  }

  size_t print(const char* text) {
    return write(reinterpret_cast<const uint8_t*>(text), strlen(text));
  }

  size_t print(int32_t value) {
    char digits[12];
    snprintf(digits, sizeof(digits), "%ld", static_cast<long>(value));
    return print(digits);
  }

  // Sends the record being filled; false once the client has gone.
  bool flushOutput() {
    if (!secure) return true;
    br_ssl_engine_flush(engine(), 0);
    while ((state() & BR_SSL_SENDREC) && pump()) {
    }
    return !(state() & (BR_SSL_CLOSED | BR_SSL_SENDREC));
  }

  void stop() {
    abandoned = true;
    while (handshake == RUNNING) k_msleep(1);
    handshake = NONE;
    if (secure) {
      flushOutput();
      br_ssl_engine_close(engine());
      // Sends the close_notify; the engine reports closed once it has left and the client's has come.
      const unsigned long started = millis();
      while (millis() - started < JUNO_HTTPS_CLOSE_MILLIS && (state() & BR_SSL_SENDREC) && pump()) {
      }
      secure = false;
    }
    socket().stop();
  }

 private:
  enum Handshake { NONE, RUNNING, DONE, FAILED };

  volatile Handshake handshake = NONE;
  // Set when the worker stops waiting for a handshake.
  volatile bool abandoned = false;
  bool secure = false;
  bool socketFailed = false;

  static JunoTcpClient& socket();

  static br_ssl_engine_context* engine() {
    return &juno_https_server.eng;
  }

  unsigned state() {
    return socketFailed ? BR_SSL_CLOSED : br_ssl_engine_current_state(engine());
  }

  // Moves one batch between the socket and the engine; true when bytes moved.
  bool pump() {
    unsigned current = state();
    if (current & BR_SSL_CLOSED) return false;
    size_t length;
    if (current & BR_SSL_SENDREC) {
      unsigned char* data = br_ssl_engine_sendrec_buf(engine(), &length);
      size_t written = socket().write(data, length);
      if (written == 0u) {
        socketFailed = true;
        return false;
      }
      br_ssl_engine_sendrec_ack(engine(), written);
      return true;
    }
    if ((current & BR_SSL_RECVREC) && socket().available() > 0) {
      unsigned char* data = br_ssl_engine_recvrec_buf(engine(), &length);
      int received = socket().read(data, length);
      if (received > 0) {
        br_ssl_engine_recvrec_ack(engine(), static_cast<size_t>(received));
        return true;
      }
    }
    return false;
  }

  // Pumps until the engine can do one of {@code wanted}; false when it closes or takes longer than that.
  bool waitFor(unsigned wanted, unsigned long longest) {
    const unsigned long started = millis();
    while (millis() - started < longest) {
      unsigned current = state();
      if (current & BR_SSL_CLOSED) return false;
      if (current & wanted) return true;
      if (pump()) continue;
      if (!socket().connected()) return false;
      juno_io_wait(1);
    }
    return false;
  }

  // Runs on the listener's thread, which is none of Juno's: it must not wait through the runtime.
  bool negotiate() {
    unsigned char seed[32];
    if (z_impl_sys_csrand_get(seed, sizeof(seed)) != 0) return false;
    br_ssl_engine_inject_entropy(engine(), seed, sizeof(seed));
    if (!br_ssl_server_reset(&juno_https_server)) return false;
    const unsigned long started = millis();
    unsigned long lastProgress = started;
    while (!abandoned && millis() - started < JUNO_HTTPS_HANDSHAKE_MILLIS
        && millis() - lastProgress < JUNO_HTTPS_SILENCE_MILLIS) {
      unsigned current = state();
      if (current & BR_SSL_CLOSED) return false;
      if (current & (BR_SSL_SENDAPP | BR_SSL_RECVAPP)) return true;
      if (pump()) {
        lastProgress = millis();
        continue;
      }
      if (!socket().connected()) return false;
      k_msleep(1);
    }
    return false;
  }
};

using JunoHttpClient = JunoHttpsServerClient;
static JunoBridgeServer juno_http_server_bridge;
static JunoBridgeServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_connection;

JunoTcpClient& JunoHttpsServerClient::socket() {
  return juno_http_server_bridge.client();
}

static JunoHttpClient& juno_http_server_client(uint32_t) {
  return juno_http_server_connection;
}

static unsigned long juno_http_server_first_request_idle_ms(JunoHttpsServerClient& client, unsigned long plainMillis) {
  return client.isSecure() ? JUNO_HTTPS_FIRST_REQUEST_MILLIS : plainMillis;
}

static bool juno_http_server_transport_peer_closed(JunoHttpsServerClient& client) {
  return client.peerClosed();
}

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_instance = juno_http_server_bridge.begin(static_cast<uint16_t>(port))
      ? &juno_http_server_bridge : nullptr;
}

// Linux sizes the listener's queue itself.
extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t) {
  juno_http_server_begin(port);
}

struct JunoDerSink {
  unsigned char* target;
  size_t capacity;
  size_t length;
  bool overflow;
};

static void juno_https_append_der(void* context, const void* data, size_t length) {
  auto* sink = static_cast<JunoDerSink*>(context);
  if (length > sink->capacity - sink->length) {
    sink->overflow = true;
    return;
  }
  memcpy(sink->target + sink->length, data, length);
  sink->length += length;
}

// Writes the DER of the PEM objects of {@code text} whose name ends with {@code kind} one after another, and where each
// one ends to {@code ends}. Text that is DER already is one object. The number of objects, or 0 when one does not decode
// or fit.
static size_t juno_https_decode(const uint8_t* text, int32_t length, const char* kind, unsigned char* target,
                                size_t capacity, size_t* ends, size_t mostObjects) {
  if (text == nullptr || length <= 0) return 0;
  JunoDerSink sink = {target, capacity, 0u, false};
  size_t total = static_cast<size_t>(length);
  // A DER certificate or key starts with an ASN.1 sequence.
  if (text[0] == 0x30u) {
    juno_https_append_der(&sink, text, total);
    ends[0] = sink.length;
    return sink.overflow ? 0u : 1u;
  }
  br_pem_decoder_context decoder;
  br_pem_decoder_init(&decoder);
  size_t objects = 0u;
  bool wanted = false;
  // The decoder only sees the END line once a newline follows it, which the text need not end with.
  static const uint8_t newline = '\n';
  for (int pass = 0; pass < 2; pass++) {
    const uint8_t* source = pass == 0 ? text : &newline;
    const size_t sourceLength = pass == 0 ? total : 1u;
    size_t offset = 0u;
    while (offset < sourceLength) {
      offset += br_pem_decoder_push(&decoder, source + offset, sourceLength - offset);
      switch (br_pem_decoder_event(&decoder)) {
        case BR_PEM_BEGIN_OBJ: {
          const char* name = br_pem_decoder_name(&decoder);
          size_t nameLength = strlen(name);
          size_t kindLength = strlen(kind);
          wanted = objects < mostObjects && nameLength >= kindLength
              && strcmp(name + nameLength - kindLength, kind) == 0;
          br_pem_decoder_setdest(&decoder, wanted ? juno_https_append_der : nullptr, &sink);
          break;
        }
        case BR_PEM_END_OBJ:
          if (wanted) ends[objects++] = sink.length;
          wanted = false;
          break;
        case BR_PEM_ERROR:
          return 0;
        default:
          break;
      }
    }
  }
  return sink.overflow ? 0u : objects;
}

static bool juno_https_load_key(const uint8_t* text, int32_t length) {
  // The key decoder keeps its own copy of the key, so this one is wiped right after.
  static unsigned char der[JUNO_HTTPS_DER_CAPACITY];
  size_t end = 0u;
  bool decoded = juno_https_decode(text, length, "PRIVATE KEY", der, sizeof(der), &end, 1u) == 1u;
  if (decoded) {
    br_skey_decoder_init(&juno_https_key);
    br_skey_decoder_push(&juno_https_key, der, end);
  }
  memset(der, 0, sizeof(der));
  return decoded && br_skey_decoder_last_error(&juno_https_key) == 0;
}

extern "C" int32_t juno_http_server_begin_tls(int32_t port, const uint8_t* certificate, int32_t certificateLength,
                                                const uint8_t* privateKey, int32_t privateKeyLength) {
  size_t ends[JUNO_HTTPS_CHAIN_LENGTH];
  size_t certificates = juno_https_decode(certificate, certificateLength, "CERTIFICATE", juno_https_certificate_der,
      sizeof(juno_https_certificate_der), ends, JUNO_HTTPS_CHAIN_LENGTH);
  if (certificates == 0u || !juno_https_load_key(privateKey, privateKeyLength)) return 0;
  for (size_t index = 0u; index < certificates; index++) {
    size_t start = index == 0u ? 0u : ends[index - 1u];
    juno_https_chain[index].data = juno_https_certificate_der + start;
    juno_https_chain[index].data_len = ends[index] - start;
  }
  int keyType = br_skey_decoder_key_type(&juno_https_key);
  if (keyType == BR_KEYTYPE_EC) {
    br_ssl_server_init_full_ec(&juno_https_server, juno_https_chain, certificates, BR_KEYTYPE_EC,
        br_skey_decoder_get_ec(&juno_https_key));
  } else if (keyType == BR_KEYTYPE_RSA) {
    br_ssl_server_init_full_rsa(&juno_https_server, juno_https_chain, certificates,
        br_skey_decoder_get_rsa(&juno_https_key));
  } else {
    return 0;
  }
  br_ssl_engine_set_versions(&juno_https_server.eng, BR_TLS12, BR_TLS12);
  // A second handshake would run on a worker's stack, which is too small for it.
  br_ssl_engine_add_flags(&juno_https_server.eng, BR_OPT_NO_RENEGOTIATION);
  br_ssl_engine_set_buffer(&juno_https_server.eng, juno_https_io, sizeof(juno_https_io), 1);
  br_ssl_session_cache_lru_init(&juno_https_cache, juno_https_cache_store, sizeof(juno_https_cache_store));
  br_ssl_server_set_cache(&juno_https_server, &juno_https_cache.vtable);
  juno_https_configured = true;
  juno_http_server_begin(port);
  return 1;
}

extern "C" int32_t juno_http_server_begin_tls_with_backlog(int32_t port, const uint8_t* certificate,
                                                             int32_t certificateLength, const uint8_t* privateKey,
                                                             int32_t privateKeyLength, int32_t) {
  return juno_http_server_begin_tls(port, certificate, certificateLength, privateKey, privateKeyLength);
}

static void juno_https_shake_hands() {
  juno_http_server_connection.shakeHands();
}

static bool juno_http_server_next_client(uint32_t slot) {
  if (juno_http_server_instance == nullptr) return false;
  JunoHttpClient& client = juno_http_server_client(slot);
  if (client.connected()) return true;
  if (!juno_http_server_instance->hasClient()) return false;
  if (juno_https_configured) client.expectHandshake();
  return juno_http_server_instance->take(juno_https_configured ? juno_https_shake_hands : nullptr) && client.open();
}

static void juno_http_server_transport_release(uint32_t slot) {
  juno_http_server_client(slot).stop();
}

static bool juno_http_server_transport_flush(uint32_t slot) {
  return juno_http_server_client(slot).flushOutput();
}
