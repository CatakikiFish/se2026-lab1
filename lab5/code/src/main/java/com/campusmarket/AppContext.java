package com.campusmarket;

import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.LogRepository;
import com.campusmarket.repository.ReportRepository;
import com.campusmarket.repository.RequestRepository;
import com.campusmarket.repository.ReservationRepository;
import com.campusmarket.repository.UserRepository;
import com.campusmarket.service.AuthService;
import com.campusmarket.service.ItemService;
import com.campusmarket.service.LogService;
import com.campusmarket.service.PasswordHasher;
import com.campusmarket.service.ReportService;
import com.campusmarket.service.ReservationService;
import com.campusmarket.service.StatsService;
import java.time.Clock;

/**
 * 应用上下文：按组件图把数据库、仓库与各业务服务组装在一起。
 */
public final class AppContext implements AutoCloseable {

  private final Database db;
  private final Clock clock;
  private final AuthService auth;
  private final ItemService items;
  private final ReservationService reservations;
  private final ReportService reports;
  private final StatsService stats;
  private final LogService logs;

  private AppContext(Database db, Clock clock) {
    this.db = db;
    this.clock = clock;
    final UserRepository userRepo = new UserRepository(db);
    final ItemRepository itemRepo = new ItemRepository(db);
    final ReservationRepository reservationRepo = new ReservationRepository(db);
    final RequestRepository requestRepo = new RequestRepository(db);
    this.logs = new LogService(new LogRepository(db), clock);
    this.auth = new AuthService(db, userRepo, logs, new PasswordHasher(), clock);
    this.items = new ItemService(db, itemRepo, requestRepo, logs, clock);
    this.reservations = new ReservationService(db, itemRepo, reservationRepo, userRepo,
        requestRepo, logs, clock);
    this.reports = new ReportService(db, itemRepo, new ReportRepository(db), reservations, logs,
        clock);
    this.stats = new StatsService(db, itemRepo, reservationRepo);
  }

  /**
   * 打开数据库并组装全部服务。
   *
   * @param jdbcUrl 数据库地址
   * @param clock 时钟，测试时可以传入固定或可调的时钟
   * @return 应用上下文
   */
  public static AppContext open(String jdbcUrl, Clock clock) {
    return new AppContext(Database.open(jdbcUrl), clock);
  }

  /** 数据库。 */
  public Database db() {
    return db;
  }

  /** 时钟。 */
  public Clock clock() {
    return clock;
  }

  /** 认证服务。 */
  public AuthService auth() {
    return auth;
  }

  /** 商品服务。 */
  public ItemService items() {
    return items;
  }

  /** 预约服务。 */
  public ReservationService reservations() {
    return reservations;
  }

  /** 举报服务。 */
  public ReportService reports() {
    return reports;
  }

  /** 统计服务。 */
  public StatsService stats() {
    return stats;
  }

  /** 日志服务。 */
  public LogService logs() {
    return logs;
  }

  @Override
  public void close() {
    db.close();
  }
}
