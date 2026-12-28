// The networks the last scan heard, read by index until the next scan or begin().
static int32_t juno_wifi_scan_count = 0;

// Whether begin() did not hear its network: Wifi.STATUS_SSID_NOT_FOUND (1) until the board connects.
static bool juno_wifi_ssid_missing = false;

static bool juno_wifi_scanned(int32_t index) {
  return index >= 0 && index < juno_wifi_scan_count;
}

// Wifi.BAND_2_4_GHZ for channels 1 to 14, Wifi.BAND_5_GHZ above them.
static int32_t juno_wifi_band(int32_t channel) {
  if (channel <= 0) {
    return 0;
  }
  return channel <= 14 ? 2400 : 5000;
}

extern "C" int32_t juno_wifi_scan_networks() {
  int32_t count = static_cast<int32_t>(WiFi.scanNetworks());
  juno_wifi_scan_count = count < 0 ? 0 : count;
  return count;
}

static int32_t juno_wifi_copy_name(const char* ssid, uint8_t* name, int32_t capacity) {
  if (ssid == nullptr || name == nullptr) {
    return 0;
  }
  int32_t length = 0;
  while (length < capacity && ssid[length] != '\0') {
    name[length] = static_cast<uint8_t>(ssid[length]);
    length++;
  }
  return length;
}

extern "C" int32_t juno_wifi_scanned_rssi(int32_t index) {
  return juno_wifi_scanned(index) ? static_cast<int32_t>(WiFi.RSSI(static_cast<uint8_t>(index))) : 0;
}

extern "C" int32_t juno_wifi_scanned_channel(int32_t index) {
  return juno_wifi_scanned(index) ? static_cast<int32_t>(WiFi.channel(static_cast<uint8_t>(index))) : 0;
}

extern "C" int32_t juno_wifi_scanned_band(int32_t index) {
  return juno_wifi_band(juno_wifi_scanned_channel(index));
}

// Wifi.SECURITY_*: these libraries report no enterprise type, so a network is open, personal or unknown.
extern "C" int32_t juno_wifi_scanned_security(int32_t index) {
  if (!juno_wifi_scanned(index)) {
    return 3;
  }
  uint8_t type = static_cast<uint8_t>(WiFi.encryptionType(static_cast<uint8_t>(index)));
  if (type == ENC_TYPE_NONE) {
    return 0;
  }
  return type == ENC_TYPE_UNKNOWN || type == ENC_TYPE_AUTO ? 3 : 1;
}

// Wifi.scannedJoinable: begin(ssid, password) joins 2.4 GHz networks that are not enterprise (802.1X).
extern "C" int32_t juno_wifi_scanned_joinable(int32_t index) {
  return juno_wifi_scanned_band(index) == 2400 && juno_wifi_scanned_security(index) != 2 ? 1 : 0;
}

extern "C" int32_t juno_wifi_scanned_ssid(int32_t index, uint8_t* name, int32_t capacity) {
  return juno_wifi_scanned(index) ? juno_wifi_copy_name(WiFi.SSID(static_cast<uint8_t>(index)), name, capacity) : 0;
}

// Scans first, so status() can tell a network the 2.4 GHz radio does not hear (5 GHz only, out of range, misspelled)
// from a failed join; joins anyway, so a hidden network still connects.
static void juno_wifi_listen_for(const char* ssid) {
  juno_wifi_ssid_missing = false;
  int32_t count = juno_wifi_scan_networks();
  if (count < 0 || ssid == nullptr) {
    return;
  }
  for (int32_t i = 0; i < count; i++) {
    const char* heard = WiFi.SSID(static_cast<uint8_t>(i));
    if (heard != nullptr && strcmp(heard, ssid) == 0) {
      return;
    }
  }
  juno_wifi_ssid_missing = true;
}


extern "C" void juno_wifi_end_ap();

extern "C" void juno_wifi_begin(const char* ssid, const char* password) {
  juno_wifi_listen_for(ssid);
${JUNO_WIFI_BEFORE_JOIN}  WiFi.begin(ssid, password);
}

extern "C" void juno_wifi_begin_ap(const char* ssid, const char* password) {
  juno_wifi_ssid_missing = false;
${JUNO_WIFI_BEFORE_AP}  // WiFiS3 only accepts a WPA2 passphrase of 8+ characters; an empty one opens the network.
  if (password != nullptr && password[0] != '\0') {
    WiFi.beginAP(ssid, password);
  } else {
    WiFi.beginAP(ssid);
  }
}

// Stops the access point started by juno_wifi_begin_ap, in the core's own way.
extern "C" void juno_wifi_end_ap() {
  ${JUNO_WIFI_END_AP}
}

extern "C" int32_t juno_wifi_status() {
  int32_t status = static_cast<int32_t>(WiFi.status());
  if (status != WL_CONNECTED && juno_wifi_ssid_missing) {
    return 1;
  }
  return status;
}

extern "C" void juno_wifi_local_ip(int32_t* octets) {
  // WiFiS3.localIP() returns the active interface address in station and access-point modes.
  auto ip = WiFi.localIP();
  octets[0] = ip[0];
  octets[1] = ip[1];
  octets[2] = ip[2];
  octets[3] = ip[3];
}

extern "C" void juno_wifi_gateway_ip(int32_t* octets) {
  auto ip = WiFi.gatewayIP();
  octets[0] = ip[0];
  octets[1] = ip[1];
  octets[2] = ip[2];
  octets[3] = ip[3];
}

extern "C" void juno_wifi_mac_address(int32_t* octets) {
  uint8_t mac[6] = {0, 0, 0, 0, 0, 0};
  WiFi.macAddress(mac);
  for (int i = 0; i < 6; i++) {
    octets[i] = mac[i];
  }
}
