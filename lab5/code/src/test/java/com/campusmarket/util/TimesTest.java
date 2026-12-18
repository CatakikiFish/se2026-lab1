package com.campusmarket.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class TimesTest {

  @Test
  void storageFormatKeepsSecondsAndSortsLexicographically() {
    LocalDateTime a = LocalDateTime.of(2026, 11, 10, 9, 0);
    LocalDateTime b = LocalDateTime.of(2026, 11, 10, 10, 0, 1);
    assertEquals("2026-11-10 09:00:00", Times.format(a));
    assertTrue(Times.format(a).compareTo(Times.format(b)) < 0);
    assertEquals(b, Times.parse(Times.format(b)));
    assertNull(Times.format(null));
    assertNull(Times.parse(null));
  }

  @Test
  void displayFormats() {
    LocalDateTime t = LocalDateTime.of(2026, 11, 10, 14, 5, 30);
    assertEquals("11-10 14:05", Times.shortText(t));
    assertEquals("2026-11-10 14:05:30", Times.fullText(t));
    assertEquals("", Times.shortText(null));
  }

  @Test
  void parsesDayInput() {
    assertEquals(LocalDate.of(2026, 11, 1), Times.parseDay(" 2026-11-01 "));
    assertNull(Times.parseDay(""));
    assertThrows(IllegalArgumentException.class, () -> Times.parseDay("2026/11/01"));
  }

  @Test
  void remainingTime() {
    LocalDateTime now = LocalDateTime.of(2026, 11, 10, 9, 0);
    assertEquals("剩余 30 小时 52 分", Times.remaining(now, now.plusHours(30).plusMinutes(52)));
    assertEquals("已超时", Times.remaining(now, now));
    assertEquals("已超时", Times.remaining(now, now.minusMinutes(1)));
  }
}
