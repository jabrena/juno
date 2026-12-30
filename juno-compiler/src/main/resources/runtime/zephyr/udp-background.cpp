
// ---- A UDP socket whose bytes a Zephyr thread carries to and from Linux. Each call of the bridge waits for an answer
// over a 115200 baud line, so a datagram of 250 bytes holds its caller for tens of milliseconds, and with it every
// Juno thread, as they take turns. Here the program only copies: it leaves what it sends in one ring and finds what
// arrived in another. The thread never touches the arena, so the collector need not know of it. ----
K_THREAD_STACK_DEFINE(juno_udp_stack, 4096);

class JunoBackgroundUdp {
 public:
  explicit JunoBackgroundUdp(uint32_t slot) : link(slot) {
  }

  uint8_t begin(uint16_t port) {
    startThread();
    stop();
    k_mutex_lock(&linkLock, K_FOREVER);
    open = link.begin(port) == 1;
    askedAt = millis();
    k_mutex_unlock(&linkLock);
    k_sem_give(&wake);
    return open ? 1 : 0;
  }

  // Linux joins no group for the sketch, but the socket receives what is broadcast to its port.
  uint8_t beginMulticast(IPAddress, uint16_t port) {
    return begin(port);
  }

  // Waits for the thread to end its call, and for what was sent to leave.
  void stop() {
    if (!started) return;
    k_mutex_lock(&linkLock, K_FOREVER);
    if (open) {
      sendWaiting();
      link.stop();
      open = false;
    }
    largeWaits = false;
    arrivedCount = 0u;
    leavingCount = 0u;
    k_mutex_unlock(&linkLock);
  }

  int beginPacket(IPAddress address, uint16_t port) {
    if (!open) return 0;
    target = address;
    targetPort = port;
    sentHere = false;
    return 1;
  }

  // A datagram too long for the ring leaves at once, after those that wait there.
  size_t write(const uint8_t* payload, size_t length) {
    if (length > DATAGRAM_BYTES) {
      k_mutex_lock(&linkLock, K_FOREVER);
      sendWaiting();
      size_t written = link.beginPacket(target, targetPort) == 1 ? link.write(payload, length) : 0u;
      sentHere = true;
      sentWell = link.endPacket() == 1 && written == length;
      k_mutex_unlock(&linkLock);
      return written;
    }
    // A program that sends faster than the line carries waits for it, as without the thread.
    while (count(leavingCount) == DATAGRAMS) k_msleep(1);
    Datagram& next = leaving[(leavingFirst + leavingCount) % DATAGRAMS];
    memcpy(next.bytes, payload, length);
    next.length = length;
    next.address = target;
    next.port = targetPort;
    return length;
  }

  int endPacket() {
    if (sentHere) return sentWell ? 1 : 0;
    k_mutex_lock(&ringLock, K_FOREVER);
    leavingCount = leavingCount + 1u;
    k_mutex_unlock(&ringLock);
    k_sem_give(&wake);
    return 1;
  }

  // The length of the oldest datagram that arrived, or 0; it never waits.
  int parsePacket() {
    askedAt = millis();
    k_sem_give(&wake);
    if (count(arrivedCount) == 0u) return 0;
    const Datagram& first = arrived[arrivedFirst];
    source = first.address;
    sourcePort = first.port;
    return static_cast<int>(first.length);
  }

  // Takes the datagram parsePacket found; what does not fit in the target is lost.
  int read(uint8_t* destination, size_t length) {
    if (count(arrivedCount) == 0u) return 0;
    const Datagram& first = arrived[arrivedFirst];
    int copied;
    if (first.length > DATAGRAM_BYTES) {
      k_mutex_lock(&linkLock, K_FOREVER);
      copied = link.read(destination, length);
      k_mutex_unlock(&linkLock);
    } else {
      copied = static_cast<int>(length < first.length ? length : first.length);
      memcpy(destination, first.bytes, static_cast<size_t>(copied));
    }
    k_mutex_lock(&ringLock, K_FOREVER);
    if (first.length > DATAGRAM_BYTES) largeWaits = false;
    arrivedFirst = (arrivedFirst + 1u) % DATAGRAMS;
    arrivedCount = arrivedCount - 1u;
    k_mutex_unlock(&ringLock);
    k_sem_give(&wake);
    return copied;
  }

  int read() {
    return -1;
  }

  IPAddress remoteIP() {
    return source;
  }

  uint16_t remotePort() {
    return sourcePort;
  }

 private:
  static constexpr uint32_t DATAGRAMS = 4u;
  static constexpr size_t DATAGRAM_BYTES = 512u;
  // How long Linux waits for a datagram before it answers that there is none: what is sent meanwhile waits as long.
  static constexpr uint32_t LOOK_MILLIS = 20u;
  // The line also carries HTTP and Serial: it is left to them once the program has not asked for a datagram this long.
  static constexpr uint32_t ASKED_MILLIS = 1000u;
  // The bridge's own thread has the same; main, at 14, runs whenever both wait.
  static constexpr int PRIORITY = 5;

  struct Datagram {
    IPAddress address;
    uint16_t port;
    size_t length;  // More than DATAGRAM_BYTES: its bytes are still in Linux.
    uint8_t bytes[DATAGRAM_BYTES];
  };

  void startThread() {
    if (started) return;
    k_mutex_init(&linkLock);
    k_mutex_init(&ringLock);
    k_sem_init(&wake, 0, 1);
    started = true;
    k_thread_create(&thread, juno_udp_stack, K_THREAD_STACK_SIZEOF(juno_udp_stack), run, this, nullptr, nullptr,
        K_PRIO_PREEMPT(PRIORITY), 0, K_NO_WAIT);
  }

  static void run(void* self, void*, void*) {
    static_cast<JunoBackgroundUdp*>(self)->carry();
  }

  void carry() {
    for (;;) {
      k_mutex_lock(&linkLock, K_FOREVER);
      bool looked = false;
      if (open) {
        sendWaiting();
        looked = look();
      }
      k_mutex_unlock(&linkLock);
      // Without a break, a socket Linux no longer knows would keep this thread, and main from running.
      if (looked) {
        k_msleep(1);
      } else {
        k_sem_take(&wake, K_FOREVER);
      }
    }
  }

  // Both with linkLock held: a ring's datagram is this thread's until its count changes.
  void sendWaiting() {
    while (count(leavingCount) > 0u) {
      const Datagram& first = leaving[leavingFirst];
      if (link.beginPacket(first.address, first.port) == 1) {
        link.write(first.bytes, first.length);
        link.endPacket();
      }
      k_mutex_lock(&ringLock, K_FOREVER);
      leavingFirst = (leavingFirst + 1u) % DATAGRAMS;
      leavingCount = leavingCount - 1u;
      k_mutex_unlock(&ringLock);
    }
  }

  // Asks Linux for a datagram if the program wants one and there is room; the rest wait in Linux.
  bool look() {
    if (largeWaits || count(arrivedCount) == DATAGRAMS || millis() - askedAt > ASKED_MILLIS) return false;
    int length = link.parsePacket(LOOK_MILLIS);
    if (length <= 0) return true;
    Datagram& next = arrived[(arrivedFirst + arrivedCount) % DATAGRAMS];
    next.address = link.remoteIP();
    next.port = link.remotePort();
    next.length = static_cast<size_t>(length);
    if (next.length > DATAGRAM_BYTES) {
      largeWaits = true;
    } else {
      next.length = static_cast<size_t>(link.read(next.bytes, next.length));
      if (next.length == 0u) return true;
    }
    k_mutex_lock(&ringLock, K_FOREVER);
    arrivedCount = arrivedCount + 1u;
    k_mutex_unlock(&ringLock);
    return true;
  }

  uint32_t count(const volatile uint32_t& ring) {
    k_mutex_lock(&ringLock, K_FOREVER);
    uint32_t now = ring;
    k_mutex_unlock(&ringLock);
    return now;
  }

  JunoBridgeUdp link;
  // Held through every call of the link, and through a change of a ring's count.
  struct k_mutex linkLock;
  struct k_mutex ringLock;
  struct k_sem wake;
  struct k_thread thread;
  bool started = false;
  volatile bool open = false;
  volatile bool largeWaits = false;
  volatile uint32_t askedAt = 0u;
  Datagram arrived[DATAGRAMS];
  uint32_t arrivedFirst = 0u;
  volatile uint32_t arrivedCount = 0u;
  Datagram leaving[DATAGRAMS];
  uint32_t leavingFirst = 0u;
  volatile uint32_t leavingCount = 0u;
  IPAddress target;
  uint16_t targetPort = 0u;
  bool sentHere = false;
  bool sentWell = false;
  IPAddress source;
  uint16_t sourcePort = 0u;
};
