
// ---- Wi-Fi: the radio belongs to the UNO Q's Linux side, which joins networks by itself. The sketch reaches the
// network through Arduino_RouterBridge, whose router reports neither the network's state nor its addresses. ----
extern "C" void juno_wifi_begin(const char*, const char*) {
  // The network is chosen on Linux (App Lab or nmcli), so the credentials are not used.
  juno_bridge_start();
}

// Wifi.STATUS_CONNECTED once the bridge to Linux is up; opening a connection shows whether Linux is online.
extern "C" int32_t juno_wifi_status() {
  return Bridge ? 3 : 0;
}

static void juno_wifi_unknown(int32_t* octets, int32_t count) {
  for (int32_t index = 0; index < count; index++) octets[index] = 0;
}

extern "C" void juno_wifi_local_ip(int32_t* octets) {
  juno_wifi_unknown(octets, 4);
}

extern "C" void juno_wifi_gateway_ip(int32_t* octets) {
  juno_wifi_unknown(octets, 4);
}

extern "C" void juno_wifi_mac_address(int32_t* octets) {
  juno_wifi_unknown(octets, 6);
}

// Only Linux can scan: a scan fails, so there is never a scanned network to describe.
extern "C" int32_t juno_wifi_scan_networks() {
  return -1;
}

extern "C" int32_t juno_wifi_scanned_ssid(int32_t, uint8_t*, int32_t) {
  return 0;
}

extern "C" int32_t juno_wifi_scanned_rssi(int32_t) {
  return 0;
}

extern "C" int32_t juno_wifi_scanned_channel(int32_t) {
  return 0;
}

extern "C" int32_t juno_wifi_scanned_band(int32_t) {
  return 0;
}

extern "C" int32_t juno_wifi_scanned_security(int32_t) {
  return 3;
}

extern "C" int32_t juno_wifi_scanned_joinable(int32_t) {
  return 0;
}
