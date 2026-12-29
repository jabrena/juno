// Stand-in for the Arduino core's String, shared by the libraries' stand-ins.
#pragma once

class String {
public:
    String(const char* text = "") : text(text == nullptr ? "" : text) {}
    const char* c_str() const { return text; }

private:
    const char* text;
};
