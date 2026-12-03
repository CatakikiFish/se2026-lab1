package com.campusmarket.model;

import java.time.LocalDateTime;

/**
 * 商品举报。
 *
 * @param id 举报编号
 * @param itemId 被举报商品编号
 * @param itemTitle 被举报商品标题
 * @param itemStatus 被举报商品当前状态
 * @param reporterId 举报人编号
 * @param reporterName 举报人昵称
 * @param reason 举报原因
 * @param description 补充说明
 * @param status 处理状态
 * @param result 处理意见
 * @param handlerId 处理管理员编号
 * @param createTime 举报时间
 * @param handleTime 处理时间
 */
public record Report(long id, long itemId, String itemTitle, ItemStatus itemStatus,
    long reporterId, String reporterName, String reason, String description,
    ReportStatus status, String result, Long handlerId, LocalDateTime createTime,
    LocalDateTime handleTime) {
}
