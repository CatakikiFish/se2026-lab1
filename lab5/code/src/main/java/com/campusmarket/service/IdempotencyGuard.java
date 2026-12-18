package com.campusmarket.service;

import com.campusmarket.repository.RequestRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * 请求防重：同一个 Request-Id 重发时不再执行业务，直接返回第一次的结果编号。
 * 必须在调用方的事务内使用，保证“执行业务 + 写入幂等记录”是原子的。
 */
final class IdempotencyGuard {

  private final RequestRepository requests;
  private final Clock clock;

  IdempotencyGuard(RequestRepository requests, Clock clock) {
    this.requests = requests;
    this.clock = clock;
  }

  /**
   * 按请求编号执行一次业务。
   *
   * @param requestId 请求编号，为 null 时不做防重
   * @param userId 发起人
   * @param action 动作名称
   * @param work 真正的业务，返回结果对象编号
   * @return 结果对象编号
   */
  long once(String requestId, long userId, String action, LongSupplier work) {
    if (requestId == null || requestId.isBlank()) {
      return work.getAsLong();
    }
    Optional<Long> previous = requests.findResult(requestId, userId, action);
    if (previous.isPresent()) {
      return previous.get();
    }
    long result = work.getAsLong();
    requests.save(requestId, userId, action, result, LocalDateTime.now(clock));
    return result;
  }
}
