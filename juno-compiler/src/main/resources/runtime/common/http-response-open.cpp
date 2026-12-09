
// The connection BodyHandlers.ofInputStream() reads a plain-HTTP body from: one, reused by every such request.
static ${JUNO_HTTP_CLIENT_TYPE} juno_http_body_client;

extern "C" int32_t juno_http_response_open(const char* host, int32_t port, const char* method, const char* target,
                                           const uint8_t* requestHeadersBuffer, int32_t requestHeadersLength,
                                           const uint8_t* requestBodyBuffer, int32_t requestBodyLength,
                                           uint8_t* headersBuffer, int32_t headersBufferLength,
                                           int32_t* statusAndHeadersLength) {
  return juno_http_open(juno_http_body_client, host, port, method, target, requestHeadersBuffer,
                        requestHeadersLength, requestBodyBuffer, requestBodyLength, headersBuffer,
                        headersBufferLength, statusAndHeadersLength);
}
