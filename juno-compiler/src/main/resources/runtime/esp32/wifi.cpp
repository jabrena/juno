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

// The core refuses to scan (WIFI_SCAN_FAILED, -2) while the station is still retrying a join, so a board that is not
// connected first stops that attempt; begin() starts a new one after its scan.
extern "C" int32_t juno_wifi_scan_networks() {${JUNO_WIFI_SCAN_GUARD}
  if (WiFi.status() != WL_CONNECTED) {
    WiFi.disconnect();
  }
  int32_t count = static_cast<int32_t>(WiFi.scanNetworks());
  if (count == WIFI_SCAN_FAILED) {
    delay(200);
    count = static_cast<int32_t>(WiFi.scanNetworks());
  }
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

// Wifi.SECURITY_*: ESP-IDF names each enterprise mode; ESP-IDF 5 (the 3.x cores) added the WPA3 and WPA ones.
extern "C" int32_t juno_wifi_scanned_security(int32_t index) {
  if (!juno_wifi_scanned(index)) {
    return 3;
  }
  wifi_auth_mode_t mode = WiFi.encryptionType(static_cast<uint8_t>(index));
  if (mode == WIFI_AUTH_OPEN) {
    return 0;
  }
  bool enterprise = mode == WIFI_AUTH_WPA2_ENTERPRISE;
#if ESP_IDF_VERSION_MAJOR >= 5
  enterprise = enterprise || mode == WIFI_AUTH_WPA3_ENTERPRISE || mode == WIFI_AUTH_WPA2_WPA3_ENTERPRISE
      || mode == WIFI_AUTH_WPA3_ENT_192 || mode == WIFI_AUTH_WPA_ENTERPRISE;
#endif
  return enterprise ? 2 : 1;
}

// Wifi.scannedJoinable: begin(ssid, password) joins 2.4 GHz networks that are not enterprise (802.1X).
extern "C" int32_t juno_wifi_scanned_joinable(int32_t index) {
  return juno_wifi_scanned_band(index) == 2400 && juno_wifi_scanned_security(index) != 2 ? 1 : 0;
}

// The core's SSID(i) returns an Arduino String, unlike the other Wi-Fi libraries' C strings.
extern "C" int32_t juno_wifi_scanned_ssid(int32_t index, uint8_t* name, int32_t capacity) {
  if (!juno_wifi_scanned(index)) {
    return 0;
  }
  String ssid = WiFi.SSID(static_cast<uint8_t>(index));
  return juno_wifi_copy_name(ssid.c_str(), name, capacity);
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
    if (WiFi.SSID(static_cast<uint8_t>(i)) == ssid) {
      return;
    }
  }
  juno_wifi_ssid_missing = true;
}

extern "C" void juno_wifi_begin(const char* ssid, const char* password) {${JUNO_WIFI_BEGIN_GUARD}
  juno_wifi_listen_for(ssid);
  WiFi.begin(ssid, password);
}

// The access point runs in the core's softAP mode; WPA2 needs a passphrase of 8+ characters, so an empty one opens it.
extern "C" void juno_wifi_begin_ap(const char* ssid, const char* password) {${JUNO_WIFI_BEGIN_GUARD}
  juno_wifi_ssid_missing = false;
  if (password != nullptr && password[0] != '\0') {
    WiFi.softAP(ssid, password);
  } else {
    WiFi.softAP(ssid);
  }
}

// Turns the softAP off and leaves the station as it is, connected or not. softAPdisconnect() starts a softAP that is
// not running to clear its settings, so it is only called on one that is.
extern "C" void juno_wifi_end_ap() {
  if ((WiFi.getMode() & WIFI_MODE_AP) != 0) WiFi.softAPdisconnect(true);
}

// 7 is Wifi.STATUS_AP_LISTENING: the station is not connected but the access point is up.
extern "C" int32_t juno_wifi_status() {${JUNO_WIFI_STATUS_GUARD}
  if (WiFi.status() != WL_CONNECTED && juno_wifi_ssid_missing) {
    return 1;
  }
  if (WiFi.status() != WL_CONNECTED && WiFi.softAPIP() != IPAddress(0, 0, 0, 0)) {
    return 7;
  }
  return static_cast<int32_t>(WiFi.status());
}

// The station address once connected; otherwise the access point's address (192.168.4.1 by default).
extern "C" void juno_wifi_local_ip(int32_t* octets) {
  auto ip = WiFi.status() == WL_CONNECTED ? WiFi.localIP() : WiFi.softAPIP();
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
