package com.campusmarket;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 可手动拨动的时钟，用于测试 48 小时超时等与时间相关的逻辑。
 */
public final class MutableClock extends Clock {

  private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

  private Instant now;

  /** 从指定本地时间开始。 */
  public MutableClock(LocalDateTime start) {
    this.now = start.atZone(ZONE).toInstant();
  }

  /** 时间前进一段时长。 */
  public void advance(Duration duration) {
    now = now.plus(duration);
  }

  @Override
  public ZoneId getZone() {
    return ZONE;
  }

  @Override
  public Clock withZone(ZoneId zone) {
    return this;
  }

  @Override
  public Instant instant() {
    return now;
  }
}
