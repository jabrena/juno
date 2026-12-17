// The board's real-time clock through M5Unified, returned as a LocalDateTime handle; LocalDateTime.MIN when it
// cannot be read.
extern "C" int32_t juno_m5_rtc_now() {
  juno_m5_begin(false);
  m5::rtc_datetime_t now;
  if (!M5.Rtc.isEnabled() || !M5.Rtc.getDateTime(&now)) {
    return juno_local_date_time_min();
  }
  JunoLocalDateTime value = {JUNO_LOCAL_DATE_TIME_MAGIC, now.date.year, now.date.month, now.date.date,
                             now.time.hours, now.time.minutes, now.time.seconds};
  return juno_local_date_time_new(value);
}

// Day of the week, 0 = Sunday, for a Gregorian date (Sakamoto's method): the RTC stores it alongside the date.
static int8_t juno_m5_rtc_week_day(int32_t year, int32_t month, int32_t day) {
  static const int8_t offsets[] = {0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4};
  if (month < 3) year -= 1;
  return static_cast<int8_t>((year + year / 4 - year / 100 + year / 400 + offsets[month - 1] + day) % 7);
}

extern "C" int32_t juno_m5_rtc_set(int32_t handle) {
  juno_m5_begin(false);
  JunoLocalDateTime* value = juno_local_date_time_pointer(handle);
  if (!M5.Rtc.isEnabled() || value->year < 2000 || value->year > 2099 || value->month < 1 || value->month > 12) {
    return 0;
  }
  m5::rtc_datetime_t dateTime;
  dateTime.date.year = static_cast<int16_t>(value->year);
  dateTime.date.month = static_cast<int8_t>(value->month);
  dateTime.date.date = static_cast<int8_t>(value->day);
  dateTime.date.weekDay = juno_m5_rtc_week_day(value->year, value->month, value->day);
  dateTime.time.hours = static_cast<int8_t>(value->hour);
  dateTime.time.minutes = static_cast<int8_t>(value->minute);
  dateTime.time.seconds = static_cast<int8_t>(value->second);
  return M5.Rtc.setDateTime(dateTime) ? 1 : 0;
}
