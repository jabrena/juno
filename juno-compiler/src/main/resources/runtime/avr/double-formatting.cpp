// Java's Double.toString layout with fixed precision, not its shortest round-trip digits: NaN,
// Infinity and -Infinity by name, a signed zero as 0.0 or -0.0, plain decimal for
// 10^-3 <= |value| < 10^7 (fraction truncated toward zero at 6 digits, trailing zeros trimmed) and
// computerized scientific notation outside it (mantissa rounded to 7 significant digits). The same
// steps as the 32-bit boards, on the software binary64, so both print the same digits.
static uint32_t juno_format_fraction(char* buffer, uint32_t index, uint32_t fractionDigits) {
  static constexpr uint32_t FRACTION_DIGITS = 6;
  if (fractionDigits != 0u) {
    char fractionText[FRACTION_DIGITS];
    for (uint32_t i = FRACTION_DIGITS; i > 0u; --i) {
      fractionText[i - 1u] = static_cast<char>('0' + fractionDigits % 10u);
      fractionDigits /= 10u;
    }
    uint32_t fractionLength = FRACTION_DIGITS;
    while (fractionLength > 1u && fractionText[fractionLength - 1u] == '0') fractionLength--;
    buffer[index++] = '.';
    for (uint32_t i = 0; i < fractionLength; ++i) buffer[index++] = fractionText[i];
  } else {
    // Java's Double.toString never prints a bare integer: 3.0, not 3.
    buffer[index++] = '.';
    buffer[index++] = '0';
  }
  return index;
}

static uint32_t juno_format_unsigned(char* buffer, uint32_t index, uint32_t value) {
  char reversed[JUNO_NUMBER_TEXT_BYTES];
  uint32_t count = 0;
  do {
    reversed[count++] = static_cast<char>('0' + value % 10u);
    value /= 10u;
  } while (value != 0u);
  while (count > 0u) buffer[index++] = reversed[--count];
  return index;
}

static void juno_format_double(char* buffer, juno_f64 value) {
  static constexpr uint32_t FRACTION_SCALE = 1000000u;
  if (juno_f64_is_nan(value)) {
    strcpy(buffer, "NaN");
    return;
  }
  uint32_t index = 0;
  if (juno_f64_sign(value)) buffer[index++] = '-';
  juno_f64 magnitude = value & 0x7FFFFFFFFFFFFFFFull;
  if (juno_f64_exp(magnitude) == 0x7FF) {
    strcpy(buffer + index, "Infinity");
    return;
  }
  if (magnitude == 0 || (juno_f64_compare(magnitude, ${THOUSANDTH}) >= 0
      && juno_f64_compare(magnitude, ${TEN_MILLION}) < 0)) {
    uint32_t integerPart = static_cast<uint32_t>(juno_f64_to_i64(magnitude));
    juno_f64 fraction = juno_f64_sub(magnitude, juno_f64_from_i64(integerPart));
    uint32_t fractionDigits = static_cast<uint32_t>(juno_f64_to_i64(juno_f64_mul(fraction, ${MILLION})));
    if (fractionDigits >= FRACTION_SCALE) fractionDigits = FRACTION_SCALE - 1u;
    index = juno_format_unsigned(buffer, index, integerPart);
    index = juno_format_fraction(buffer, index, fractionDigits);
    buffer[index] = '\0';
    return;
  }
  // Scales into [1, 10) one decade at a time: at most 324 steps, each exact or off by half an ulp.
  int16_t exponent = 0;
  while (juno_f64_compare(magnitude, ${TEN}) >= 0) {
    magnitude = juno_f64_div(magnitude, ${TEN});
    exponent++;
  }
  while (juno_f64_compare(magnitude, ${ONE}) < 0) {
    magnitude = juno_f64_mul(magnitude, ${TEN});
    exponent--;
  }
  uint32_t digits = static_cast<uint32_t>(juno_f64_to_i64(juno_f64_add(juno_f64_mul(magnitude, ${MILLION}), ${HALF})));
  if (digits >= 10u * FRACTION_SCALE) {
    digits /= 10u;
    exponent++;
  }
  buffer[index++] = static_cast<char>('0' + digits / FRACTION_SCALE);
  index = juno_format_fraction(buffer, index, digits % FRACTION_SCALE);
  buffer[index++] = 'E';
  if (exponent < 0) buffer[index++] = '-';
  index = juno_format_unsigned(buffer, index, static_cast<uint32_t>(exponent < 0 ? -exponent : exponent));
  buffer[index] = '\0';
}

extern "C" int32_t juno_string_value_of_double(juno_f64 value) {
  char buffer[JUNO_NUMBER_TEXT_BYTES];
  juno_format_double(buffer, value);
  return juno_string_copy(buffer, static_cast<uint32_t>(strlen(buffer)));
}
