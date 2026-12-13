#pragma once

#include "WiFiS3.h"

class WiFiSSLClient : public WiFiClient {
 public:
  void setCACert(const char*) {}
};
