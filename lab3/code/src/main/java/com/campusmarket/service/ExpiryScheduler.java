package com.campusmarket.service;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/**
 * 超时释放定时任务：定期调用 {@link ReservationService#releaseExpired()}。
 */
public class ExpiryScheduler implements AutoCloseable {

  private final ReservationService reservations;
  private final Duration period;
  private final IntConsumer onReleased;
  private ScheduledExecutorService executor;

  /**
   * 创建定时任务。
   *
   * @param reservations 预约服务
   * @param period 检查间隔
   * @param onReleased 释放了预约时的回调（参数为释放条数），可用于刷新界面
   */
  public ExpiryScheduler(ReservationService reservations, Duration period,
      IntConsumer onReleased) {
    this.reservations = reservations;
    this.period = period;
    this.onReleased = onReleased;
  }

  /** 启动任务，启动时立即执行一次。 */
  public synchronized void start() {
    if (executor != null) {
      return;
    }
    executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
      Thread thread = new Thread(runnable, "reservation-expiry");
      thread.setDaemon(true);
      return thread;
    });
    executor.scheduleAtFixedRate(this::tick, 0, period.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** 执行一次检查，异常不会中断后续调度。 */
  void tick() {
    try {
      int released = reservations.releaseExpired();
      if (released > 0 && onReleased != null) {
        onReleased.accept(released);
      }
    } catch (RuntimeException e) {
      System.err.println("超时释放任务执行失败：" + e.getMessage());
    }
  }

  @Override
  public synchronized void close() {
    if (executor != null) {
      executor.shutdownNow();
      executor = null;
    }
  }
}
