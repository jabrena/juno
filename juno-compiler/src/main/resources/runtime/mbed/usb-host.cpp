// The Portenta H7's full-speed USB controller in host mode (the Hat Carrier's USB-A socket) behind NativeUsbHost,
// through Arduino_USBHostMbed5. The library enumerates a plugged-in device on its own thread; juno_usb_host_attach
// claims the device's first interface and its bulk endpoints. Bulk IN is read continuously into a ring that Juno
// drains without waiting. Results follow UsbHost: a byte count, or -4 NAK, -5 STALL, -16 no response, -17 no data,
// -18 not attached.

#define JUNO_USB_ERROR_STALL -5
#define JUNO_USB_ERROR_NO_RESPONSE -16
#define JUNO_USB_ERROR_NO_DATA -17
#define JUNO_USB_ERROR_NOT_ATTACHED -18
#define JUNO_USB_PACKET 64
#define JUNO_USB_RING 4096

class JunoUsbVendorDriver : public IUSBEnumerator {
 public:
  uint16_t vendor_id = 0;
  uint16_t product_id = 0;
  int interface_number = -1;

  void reset() {
    vendor_id = 0;
    product_id = 0;
    interface_number = -1;
  }

  void setVidPid(uint16_t vid, uint16_t pid) override {
    vendor_id = vid;
    product_id = pid;
  }

  // The first interface, whatever its class: a CP210x's is vendor-specific (0xFF), and the Java driver checks the
  // vendor ID itself.
  bool parseInterface(uint8_t number, uint8_t, uint8_t, uint8_t) override {
    if (interface_number < 0) {
      interface_number = number;
      return true;
    }
    return false;
  }

  bool useEndpoint(uint8_t number, ENDPOINT_TYPE type, ENDPOINT_DIRECTION) override {
    return number == interface_number && type == BULK_ENDPOINT;
  }
};

static JunoUsbVendorDriver juno_usb_driver;
static USBHost* juno_usb_host = nullptr;
static USBDeviceConnected* volatile juno_usb_device = nullptr;
static USBEndpoint* juno_usb_in = nullptr;
static USBEndpoint* juno_usb_out = nullptr;
static uint8_t juno_usb_in_packet[JUNO_USB_PACKET] __attribute__((aligned(4)));
static uint8_t juno_usb_out_packet[JUNO_USB_PACKET] __attribute__((aligned(4)));
static uint8_t juno_usb_control[256] __attribute__((aligned(4)));
static volatile uint8_t juno_usb_ring[JUNO_USB_RING];
static volatile uint32_t juno_usb_ring_head = 0;
static volatile uint32_t juno_usb_ring_tail = 0;
static volatile bool juno_usb_in_pending = false;

static int32_t juno_usb_error(USB_TYPE result) {
  if (result == USB_TYPE_STALL_ERROR) return JUNO_USB_ERROR_STALL;
  if (result == USB_TYPE_DISCONNECTED) return JUNO_USB_ERROR_NOT_ATTACHED;
  return JUNO_USB_ERROR_NO_RESPONSE;
}

static bool juno_usb_device_present(USBDeviceConnected* device) {
  if (device == nullptr || juno_usb_host == nullptr) return false;
  for (uint8_t i = 0; i < MAX_DEVICE_CONNECTED; i++) {
    if (juno_usb_host->getDevice(i) == device) return true;
  }
  return false;
}

static void juno_usb_forget() {
  juno_usb_device = nullptr;
  juno_usb_in = nullptr;
  juno_usb_out = nullptr;
  juno_usb_in_pending = false;
  juno_usb_ring_head = 0;
  juno_usb_ring_tail = 0;
}

// Called by the library's thread when the claimed device is unplugged, and by Juno when a control transfer fails, so
// the next juno_usb_host_attach enumerates the device afresh instead of trusting a link that stopped answering.
static void juno_usb_disconnected() {
  juno_usb_forget();
  juno_usb_driver.reset();
}

static void juno_usb_request_in() {
  USBDeviceConnected* device = juno_usb_device;
  if (device == nullptr || juno_usb_in == nullptr) return;
  uint32_t used = juno_usb_ring_head - juno_usb_ring_tail;
  if (JUNO_USB_RING - used < juno_usb_in->getSize()) {
    juno_usb_in_pending = false;  // full: juno_usb_host_bulk_in asks again once Juno has drained it
    return;
  }
  juno_usb_in_pending = true;
  juno_usb_host->bulkRead(device, juno_usb_in, juno_usb_in_packet, juno_usb_in->getSize(), false);
}

// Bulk IN completion, on the library's thread: keep the packet and ask for the next one.
static void juno_usb_in_done() {
  USBEndpoint* in = juno_usb_in;
  if (in == nullptr) return;
  if (in->getState() == USB_TYPE_IDLE) {
    int length = in->getLengthTransferred();
    uint32_t head = juno_usb_ring_head;
    for (int i = 0; i < length; i++) {
      juno_usb_ring[head % JUNO_USB_RING] = juno_usb_in_packet[i];
      head++;
    }
    juno_usb_ring_head = head;
  }
  juno_usb_request_in();
}

extern "C" int32_t juno_usb_host_begin() {
  juno_usb_host = USBHost::getHostInst();
  return juno_usb_host != nullptr ? 1 : 0;
}

extern "C" int32_t juno_usb_host_is_device_connected() {
  if (juno_usb_host == nullptr) return 0;
  for (uint8_t i = 0; i < MAX_DEVICE_CONNECTED; i++) {
    if (juno_usb_host->getDevice(i) != nullptr) return 1;
  }
  return 0;
}

extern "C" int32_t juno_usb_host_is_attached() {
  USBDeviceConnected* device = juno_usb_device;
  if (device != nullptr && !juno_usb_device_present(device)) {
    juno_usb_disconnected();
    return 0;
  }
  return device != nullptr ? 1 : 0;
}

extern "C" int32_t juno_usb_host_attach() {
  if (juno_usb_host == nullptr) return 0;
  if (juno_usb_host_is_attached()) return 1;
  for (uint8_t i = 0; i < MAX_DEVICE_CONNECTED; i++) {
    USBDeviceConnected* device = juno_usb_host->getDevice(i);
    if (device == nullptr) continue;
    juno_usb_driver.reset();
    if (juno_usb_host->enumerate(device, &juno_usb_driver) != USB_TYPE_OK) continue;
    if (juno_usb_driver.interface_number < 0) continue;
    USBEndpoint* in = device->getEndpoint(juno_usb_driver.interface_number, BULK_ENDPOINT, IN);
    USBEndpoint* out = device->getEndpoint(juno_usb_driver.interface_number, BULK_ENDPOINT, OUT);
    if (in == nullptr || out == nullptr) continue;
    juno_usb_forget();
    juno_usb_in = in;
    juno_usb_out = out;
    juno_usb_device = device;
    juno_usb_host->registerDriver(device, juno_usb_driver.interface_number, &juno_usb_disconnected);
    // The continuous bulk IN read starts on the first juno_usb_host_bulk_in, once the Java driver has configured the
    // device: with an IN transfer already pending, this library fails the device's control reads.
    in->attach(&juno_usb_in_done);
    return 1;
  }
  return 0;
}

extern "C" int32_t juno_usb_host_vendor_id() {
  return juno_usb_device != nullptr ? juno_usb_driver.vendor_id : 0;
}

extern "C" int32_t juno_usb_host_product_id() {
  return juno_usb_device != nullptr ? juno_usb_driver.product_id : 0;
}

extern "C" int32_t juno_usb_host_control_in(int32_t request_type, int32_t request, int32_t value, int32_t index,
                                            int8_t* buffer, int32_t length) {
  USBDeviceConnected* device = juno_usb_device;
  if (device == nullptr) return JUNO_USB_ERROR_NOT_ATTACHED;
  if (length < 0) length = 0;
  if (length > (int32_t) sizeof(juno_usb_control)) length = sizeof(juno_usb_control);
  USB_TYPE result = juno_usb_host->controlRead(device, (uint8_t) request_type, (uint8_t) request, (uint32_t) value,
                                               (uint32_t) index, juno_usb_control, (uint32_t) length);
  if (result != USB_TYPE_OK) return juno_usb_error(result);
  memcpy(buffer, juno_usb_control, (size_t) length);
  return length;
}

// Reads the 9-byte header first, then exactly wTotalLength bytes (at most length): the library reports a control read
// that the device ends early with a short packet as an error, so it must never ask for more than the device has.
extern "C" int32_t juno_usb_host_configuration_descriptor(int8_t* buffer, int32_t length) {
  if (length < 9) return JUNO_USB_ERROR_NO_DATA;
  int32_t read = juno_usb_host_control_in(0x80, 0x06, 0x0200, 0, buffer, 9);
  if (read < 9) return read < 0 ? read : JUNO_USB_ERROR_NO_DATA;
  int32_t total = (uint8_t) buffer[2] | ((uint8_t) buffer[3] << 8);
  if (total > length) total = length;
  if (total <= 9) return total;
  return juno_usb_host_control_in(0x80, 0x06, 0x0200, 0, buffer, total);
}

extern "C" int32_t juno_usb_host_control_out(int32_t request_type, int32_t request, int32_t value, int32_t index,
                                             int8_t* data, int32_t length) {
  USBDeviceConnected* device = juno_usb_device;
  if (device == nullptr) return JUNO_USB_ERROR_NOT_ATTACHED;
  if (length < 0) length = 0;
  if (length > (int32_t) sizeof(juno_usb_control)) length = sizeof(juno_usb_control);
  if (length > 0) memcpy(juno_usb_control, data, (size_t) length);
  USB_TYPE result = juno_usb_host->controlWrite(device, (uint8_t) request_type, (uint8_t) request, (uint32_t) value,
                                                (uint32_t) index, length > 0 ? juno_usb_control : nullptr,
                                                (uint32_t) length);
  return result == USB_TYPE_OK ? 0 : juno_usb_error(result);
}

// The endpoint argument is ignored: the claimed interface's one bulk IN endpoint is the one being read.
extern "C" int32_t juno_usb_host_bulk_in(int32_t, int8_t* buffer, int32_t offset, int32_t max_packet_size) {
  if (!juno_usb_host_is_attached()) return JUNO_USB_ERROR_NOT_ATTACHED;
  uint32_t tail = juno_usb_ring_tail;
  uint32_t available = juno_usb_ring_head - tail;
  int32_t count = (int32_t) available < max_packet_size ? (int32_t) available : max_packet_size;
  for (int32_t i = 0; i < count; i++) {
    buffer[offset + i] = (int8_t) juno_usb_ring[tail % JUNO_USB_RING];
    tail++;
  }
  juno_usb_ring_tail = tail;
  if (!juno_usb_in_pending) {
    core_util_critical_section_enter();
    bool restart = !juno_usb_in_pending;
    if (restart) juno_usb_in_pending = true;
    core_util_critical_section_exit();
    if (restart) juno_usb_request_in();
  }
  return count;
}

extern "C" int32_t juno_usb_host_bulk_out(int32_t, int8_t* data, int32_t offset, int32_t length,
                                          int32_t max_packet_size) {
  USBDeviceConnected* device = juno_usb_device;
  if (device == nullptr || juno_usb_out == nullptr) return JUNO_USB_ERROR_NOT_ATTACHED;
  int32_t packet = max_packet_size > 0 && max_packet_size < JUNO_USB_PACKET ? max_packet_size : JUNO_USB_PACKET;
  int32_t sent = 0;
  while (sent < length) {
    int32_t chunk = length - sent < packet ? length - sent : packet;
    memcpy(juno_usb_out_packet, data + offset + sent, (size_t) chunk);
    USB_TYPE result = juno_usb_host->bulkWrite(device, juno_usb_out, juno_usb_out_packet, (uint32_t) chunk);
    if (result != USB_TYPE_OK) return juno_usb_error(result);
    sent += chunk;
  }
  return sent;
}
