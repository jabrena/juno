#pragma once

#include <stddef.h>
#include <stdint.h>
#include "WiFiUdp.h"

class WiFiClient {
public:
  bool connect(const char*, uint16_t) { return true; }
  bool connect(IPAddress, uint16_t) { return true; }
  void print(const char*) {}
  void print(char) {}
  void print(int) {}
  void print(unsigned long) {}
  size_t write(const uint8_t*, size_t size) { return size; }
  void setTimeout(uint32_t) {}
  int available() { return 0; }
  bool connected() { return false; }
  int read() { return -1; }
  int read(uint8_t*, size_t) { return -1; }
  void flush() {}
  void stop() {}
  operator bool() const { return false; }
};

class WiFiServer {
public:
  explicit WiFiServer(uint16_t) {}
  void begin() {}
  void end() {}
  WiFiClient available() { return WiFiClient(); }
};

struct JunoIPAddress {
  uint8_t operator[](int) const { return 0; }
};

// WiFiS3's status and encryption values, as WiFiTypes.h declares them.
enum { WL_NO_SSID_AVAIL = 1, WL_CONNECTED = 3, WL_AP_LISTENING = 7, WL_AP_CONNECTED = 8 };
enum { ENC_TYPE_WEP, ENC_TYPE_WPA, ENC_TYPE_WPA2, ENC_TYPE_WPA2_ENTERPRISE, ENC_TYPE_WPA3, ENC_TYPE_NONE,
       ENC_TYPE_AUTO, ENC_TYPE_UNKNOWN = 255 };

struct JunoWiFi {
  void begin(const char*, const char*) {}
  int8_t scanNetworks() { return 0; }
  const char* SSID(uint8_t) { return ""; }
  int32_t RSSI(uint8_t) { return 0; }
  uint8_t channel(uint8_t) { return 0; }
  uint8_t encryptionType(uint8_t) { return ENC_TYPE_UNKNOWN; }
  uint8_t beginAP(const char*) { return 7; }
  uint8_t beginAP(const char*, const char*) { return 7; }
  int status() { return 3; }
  void end() {}
  JunoIPAddress localIP() { return JunoIPAddress(); }
  JunoIPAddress gatewayIP() { return JunoIPAddress(); }
  uint8_t* macAddress(uint8_t* mac) { return mac; }
};

inline JunoWiFi WiFi;
