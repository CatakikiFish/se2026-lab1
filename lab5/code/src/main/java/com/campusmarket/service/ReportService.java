package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogType;
import com.campusmarket.model.Report;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.ReportRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 举报与违规下架服务（REQ-010）。
 */
public class ReportService {

  /** 举报原因选项。 */
  public static final List<String> REASONS = List.of("违禁物品", "虚假信息", "价格欺诈",
      "图文不符", "其他");

  private final Database db;
  private final ItemRepository items;
  private final ReportRepository reports;
  private final ReservationService reservationService;
  private final LogService logs;
  private final Clock clock;

  /** 创建举报服务。 */
  public ReportService(Database db, ItemRepository items, ReportRepository reports,
      ReservationService reservationService, LogService logs, Clock clock) {
    this.db = db;
    this.items = items;
    this.reports = reports;
    this.reservationService = reservationService;
    this.logs = logs;
    this.clock = clock;
  }

  /**
   * 买家提交举报。
   *
   * @return 新建的举报
   */
  public Report submit(User actor, long itemId, String reason, String description) {
    Guards.requireTrader(actor);
    String why = Guards.limit(Guards.requireText(reason, "请选择举报原因"), 20, "举报原因");
    String detail = Guards.limit(description, 300, "补充说明");
    return db.inTransaction(() -> {
      Item item = items.findById(itemId)
          .orElseThrow(() -> BusinessException.notFound("商品不存在或已被删除"));
      if (item.sellerId() == actor.id()) {
        throw BusinessException.forbidden("不能举报本人发布的商品");
      }
      if (!ItemService.PUBLIC_STATUSES.contains(item.status())) {
        throw BusinessException.stale("商品状态已更新，请刷新页面后重试");
      }
      if (reports.existsPending(itemId, actor.id())) {
        throw BusinessException.conflict("您已举报过该商品，请等待管理员处理");
      }
      long id;
      try {
        id = reports.insert(itemId, actor.id(), why, detail, now());
      } catch (Database.UniqueViolationException e) {
        throw BusinessException.conflict("您已举报过该商品，请等待管理员处理");
      }
      logs.record(actor, LogType.REPORT, "REPORT", id, itemId, null,
          ReportStatus.PENDING.label(), why);
      return get(id);
    });
  }

  /**
   * 管理员处理举报。属实时强制下架商品，并在同一事务中终止该商品上的有效预约。
   *
   * @param accept true 表示举报属实并违规下架，false 表示驳回举报
   * @param result 处理意见，必填
   * @return 处理后的举报
   */
  public Report handle(User admin, long reportId, boolean accept, String result) {
    Guards.requireAdmin(admin);
    String opinion = Guards.limit(Guards.requireText(result, "请填写处理意见"), 200, "处理意见");
    return db.inTransaction(() -> {
      Report report = get(reportId);
      if (report.status() != ReportStatus.PENDING) {
        throw BusinessException.stale("该举报已被处理，请刷新页面");
      }
      if (!accept) {
        reports.markHandled(reportId, ReportStatus.DISMISSED, opinion, admin.id(), now());
        logs.record(admin, LogType.REPORT_DISMISS, "REPORT", reportId, report.itemId(),
            ReportStatus.PENDING.label(), ReportStatus.DISMISSED.label(), opinion);
        return get(reportId);
      }
      forceOffShelf(admin, report.itemId(), opinion);
      for (Report same : reports.findPendingByItem(report.itemId())) {
        reports.markHandled(same.id(), ReportStatus.ACCEPTED, opinion, admin.id(), now());
      }
      return get(reportId);
    });
  }

  private void forceOffShelf(User admin, long itemId, String opinion) {
    Item item = items.findById(itemId)
        .orElseThrow(() -> BusinessException.notFound("商品不存在或已被删除"));
    if (item.status().isFinal()) {
      throw BusinessException.conflict(item.status() == ItemStatus.COMPLETED
          ? "该商品交易已结束，无法违规下架" : "该商品已下架，无需重复处理");
    }
    reservationService.cancelForViolation(admin, itemId, opinion);
    if (!items.transit(itemId, item.status(), ItemStatus.OFF_SHELF, null, now())) {
      throw BusinessException.stale("商品状态已更新，请刷新页面后重试");
    }
    items.setOffReason(itemId, "违规下架：" + opinion);
    logs.record(admin, LogType.FORCE_OFF_SHELF, "ITEM", itemId, itemId, item.status().label(),
        ItemStatus.OFF_SHELF.label(), opinion);
  }

  /** 待处理举报。 */
  public List<Report> listPending(User admin) {
    Guards.requireAdmin(admin);
    return reports.findByStatus(ReportStatus.PENDING);
  }

  /** 全部举报。 */
  public List<Report> listAll(User admin) {
    Guards.requireAdmin(admin);
    return reports.findAll();
  }

  /**
   * 按编号获取举报。
   *
   * @throws BusinessException 不存在时
   */
  public Report get(long reportId) {
    return reports.findById(reportId)
        .orElseThrow(() -> BusinessException.notFound("举报记录不存在"));
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
