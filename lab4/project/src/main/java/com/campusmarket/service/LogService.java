package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.OperationLog;
import com.campusmarket.model.User;
import com.campusmarket.repository.LogRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作日志服务（REQ-012）。记录总是在调用方的事务中完成，业务回滚时日志也一起回滚。
 */
public class LogService {

  /** 系统任务的操作人名称。 */
  public static final String SYSTEM = "系统";

  /** 单次查询最多返回的条数。 */
  public static final int QUERY_LIMIT = 500;

  private final LogRepository logs;
  private final Clock clock;

  /** 创建日志服务。 */
  public LogService(LogRepository logs, Clock clock) {
    this.logs = logs;
    this.clock = clock;
  }

  /**
   * 记录一条日志。
   *
   * @param actor 操作人，系统任务传 null
   * @param type 操作类型
   * @param targetType 目标类型
   * @param targetId 目标编号
   * @param itemId 关联商品
   * @param from 操作前状态
   * @param to 操作后状态
   * @param reason 原因说明
   */
  public void record(User actor, LogType type, String targetType, long targetId, Long itemId,
      String from, String to, String reason) {
    Long operatorId = actor == null ? null : actor.id();
    String operatorName = actor == null ? SYSTEM : actor.nickname() + "（" + actor.account() + "）";
    logs.insert(new OperationLog(0, operatorId, operatorName, type, targetType, targetId, itemId,
        from, to, reason, LocalDateTime.now(clock)));
  }

  /**
   * 管理员按条件查询日志。
   *
   * @param admin 当前管理员
   * @param query 查询条件
   * @return 日志列表，时间倒序
   */
  public List<OperationLog> query(User admin, LogQuery query) {
    Guards.requireAdmin(admin);
    if (query.from() != null && query.to() != null && query.from().isAfter(query.to())) {
      throw BusinessException.validation("起始日期不能晚于截止日期");
    }
    return logs.query(query, QUERY_LIMIT);
  }
}
