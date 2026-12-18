package com.campusmarket.model;

import java.time.LocalDateTime;

/**
 * 操作日志，只能追加，不能修改或删除。
 *
 * @param id 日志编号
 * @param operatorId 操作人编号，系统任务为 null
 * @param operatorName 操作人名称
 * @param type 操作类型
 * @param targetType 目标对象类型（ITEM、RESERVATION、REPORT、USER）
 * @param targetId 目标对象编号
 * @param itemId 关联商品编号，便于按商品追溯完整链路
 * @param fromStatus 操作前状态
 * @param toStatus 操作后状态
 * @param reason 原因说明
 * @param time 操作时间
 */
public record OperationLog(long id, Long operatorId, String operatorName, LogType type,
    String targetType, long targetId, Long itemId, String fromStatus, String toStatus,
    String reason, LocalDateTime time) {

  /** 状态变化的展示文本，例如“已发布 → 已预约”。 */
  public String statusChange() {
    if (fromStatus == null && toStatus == null) {
      return "—";
    }
    return (fromStatus == null ? "—" : fromStatus) + " → " + (toStatus == null ? "—" : toStatus);
  }
}
