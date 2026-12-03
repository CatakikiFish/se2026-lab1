package com.campusmarket.ui.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 实验四缺陷修复的回归测试：柱状图刻度上限计算在数值极大时也要能结束（JBMC 反例）。
 */
class BarChartTest {

  @ParameterizedTest
  @CsvSource({"0, 4", "1, 4", "4, 4", "5, 8", "100, 128",
      "4611686018427387904, 4611686018427387904",
      "4611686018427387905, 4611686018427387905",
      "9223372036854775807, 9223372036854775807"})
  void niceCeilingTerminatesAndCoversValue(long value, long expected) {
    long result = assertTimeoutPreemptively(Duration.ofSeconds(1),
        () -> BarChart.niceCeiling(value));
    assertEquals(expected, result);
  }
}
