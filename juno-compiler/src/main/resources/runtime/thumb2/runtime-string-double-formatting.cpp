// Java's Double.toString layout with fixed precision, not its shortest round-trip digits: NaN,
// Infinity and -Infinity by name, a signed zero as 0.0 or -0.0, plain decimal for
// 10^-3 <= |value| < 10^7 and computerized scientific notation (1.234567E10) outside it.
// A plain value's fractional part is truncated toward zero at 6 digits (trailing zeros trimmed),
// so a value whose exact binary representation sits just below the intended decimal (e.g. 21.2
// stored as 21.199999999999999...) can format one unit low in the last digit; a scientific
// mantissa is rounded to 7 significant digits.
// Formats into a caller-owned buffer, so string concatenation can format straight into its result.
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

static void juno_format_double(char* buffer, double value) {
  static constexpr uint32_t FRACTION_SCALE = 1000000u;
  if (isnan(value)) {
    strcpy(buffer, "NaN");
    return;
  }
  uint32_t index = 0;
  if (signbit(value)) buffer[index++] = '-';
  double magnitude = fabs(value);
  if (isinf(magnitude)) {
    strcpy(buffer + index, "Infinity");
    return;
  }
  if (magnitude == 0.0 || (magnitude >= 1.0e-3 && magnitude < 1.0e7)) {
    auto integerPart = static_cast<uint32_t>(magnitude);
    double fraction = magnitude - static_cast<double>(integerPart);
    auto fractionDigits = static_cast<uint32_t>(fraction * static_cast<double>(FRACTION_SCALE));
    if (fractionDigits >= FRACTION_SCALE) fractionDigits = FRACTION_SCALE - 1u;
    index = juno_format_unsigned(buffer, index, integerPart);
    index = juno_format_fraction(buffer, index, fractionDigits);
    buffer[index] = '\0';
    return;
  }
  // Scales into [1, 10) one decade at a time: at most 324 steps, each exact or off by half an ulp.
  int32_t exponent = 0;
  while (magnitude >= 10.0) {
    magnitude /= 10.0;
    exponent++;
  }
  while (magnitude < 1.0) {
    magnitude *= 10.0;
    exponent--;
  }
  auto digits = static_cast<uint32_t>(magnitude * static_cast<double>(FRACTION_SCALE) + 0.5);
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

extern "C" JUNO_ASM_ABI int32_t juno_string_value_of_double(double value) {
  char buffer[JUNO_NUMBER_TEXT_BYTES];
  juno_format_double(buffer, value);
  return juno_string_copy(buffer, static_cast<uint32_t>(strlen(buffer)));
}

