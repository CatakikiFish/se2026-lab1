package com.campusmarket.repository;

import com.campusmarket.exception.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * SQLite 数据库访问入口。
 *
 * <p>整个应用共用一个连接，所有读写都通过 {@link #inTransaction(Supplier)} 串行执行；
 * 事务可以嵌套，只有最外层负责提交或回滚。这样“修改商品状态 + 写预约 + 写日志”
 * 总是在同一个事务里完成，任何一步失败都会整体回滚。
 */
public final class Database implements AutoCloseable {

  private final Connection connection;
  private final ReentrantLock lock = new ReentrantLock(true);
  private int depth;

  private Database(Connection connection) {
    this.connection = connection;
  }

  /**
   * 打开数据库并初始化表结构。
   *
   * @param jdbcUrl 例如 jdbc:sqlite:campus-market.db 或 jdbc:sqlite::memory:
   * @return 数据库对象
   */
  public static Database open(String jdbcUrl) {
    try {
      Connection connection = DriverManager.getConnection(jdbcUrl);
      Database database = new Database(connection);
      database.execute("PRAGMA foreign_keys = ON");
      database.execute("PRAGMA busy_timeout = 5000");
      database.initSchema();
      return database;
    } catch (SQLException e) {
      throw new DataAccessException("无法打开数据库 " + jdbcUrl, e);
    }
  }

  private void initSchema() {
    String script;
    try (InputStream in = Database.class.getResourceAsStream("/schema.sql")) {
      if (in == null) {
        throw new IllegalStateException("找不到 schema.sql");
      }
      script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new DataAccessException("读取 schema.sql 失败", e);
    }
    for (String sql : SqlScript.split(script)) {
      execute(sql);
    }
    // 实验三、四留下的旧数据文件没有实验五新增的列，CREATE TABLE IF NOT EXISTS 不会补上
    addColumnIfMissing("users", "status", "TEXT NOT NULL DEFAULT 'ACTIVE'");
    addColumnIfMissing("items", "removed_at", "TEXT");
  }

  private void addColumnIfMissing(String table, String column, String definition) {
    List<String> columns = query("SELECT name FROM pragma_table_info(?)",
        rs -> rs.getString(1), table);
    if (!columns.contains(column)) {
      execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }
  }

  private void execute(String sql) {
    try (Statement statement = connection.createStatement()) {
      statement.execute(sql);
    } catch (SQLException e) {
      throw new DataAccessException("执行 SQL 失败：" + sql, e);
    }
  }

  /**
   * 在事务中执行一段操作并返回结果。抛出任何运行时异常都会导致回滚。
   *
   * @param work 要执行的操作
   * @param <T> 结果类型
   * @return 操作结果
   */
  public <T> T inTransaction(Supplier<T> work) {
    lock.lock();
    try {
      begin();
      T result;
      try {
        result = work.get();
      } catch (RuntimeException | Error e) {
        end(false);
        throw e;
      }
      end(true);
      return result;
    } finally {
      lock.unlock();
    }
  }

  /** 在事务中执行一段没有返回值的操作。 */
  public void run(Runnable work) {
    inTransaction(() -> {
      work.run();
      return null;
    });
  }

  private void begin() {
    if (depth == 0) {
      try {
        connection.setAutoCommit(false);
      } catch (SQLException e) {
        throw new DataAccessException("开启事务失败", e);
      }
    }
    depth++;
  }

  private void end(boolean success) {
    depth--;
    if (depth > 0) {
      return;
    }
    try {
      if (success) {
        connection.commit();
      } else {
        connection.rollback();
      }
    } catch (SQLException e) {
      throw new DataAccessException("提交或回滚事务失败", e);
    } finally {
      try {
        connection.setAutoCommit(true);
      } catch (SQLException e) {
        // 连接已不可用时无法恢复自动提交，保留原始异常即可
        depth = 0;
      }
    }
  }

  /**
   * 执行 INSERT/UPDATE/DELETE。
   *
   * @return 受影响的行数
   */
  public int update(String sql, Object... params) {
    return inTransaction(() -> {
      try (PreparedStatement ps = prepare(sql, params, false)) {
        return ps.executeUpdate();
      } catch (SQLException e) {
        throw translate(sql, e);
      }
    });
  }

  /**
   * 执行 INSERT 并返回自增主键。
   *
   * @return 新记录主键
   */
  public long insert(String sql, Object... params) {
    return inTransaction(() -> {
      try (PreparedStatement ps = prepare(sql, params, true)) {
        ps.executeUpdate();
        try (ResultSet keys = ps.getGeneratedKeys()) {
          if (!keys.next()) {
            throw new DataAccessException("未返回自增主键：" + sql, null);
          }
          return keys.getLong(1);
        }
      } catch (SQLException e) {
        throw translate(sql, e);
      }
    });
  }

  /**
   * 查询多行。
   *
   * @return 结果列表，可能为空
   */
  public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
    return inTransaction(() -> {
      try (PreparedStatement ps = prepare(sql, params, false);
          ResultSet rs = ps.executeQuery()) {
        List<T> rows = new ArrayList<>();
        while (rs.next()) {
          rows.add(mapper.map(rs));
        }
        return rows;
      } catch (SQLException e) {
        throw translate(sql, e);
      }
    });
  }

  /** 查询单行，没有结果时返回空。 */
  public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
    List<T> rows = query(sql, mapper, params);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }

  /** 查询单个整数值（例如 COUNT、SUM），NULL 视为 0。 */
  public long queryLong(String sql, Object... params) {
    return queryOne(sql, rs -> rs.getLong(1), params).orElse(0L);
  }

  private PreparedStatement prepare(String sql, Object[] params, boolean keys)
      throws SQLException {
    PreparedStatement ps = keys
        ? connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
        : connection.prepareStatement(sql);
    try {
      for (int i = 0; i < params.length; i++) {
        ps.setObject(i + 1, params[i]);
      }
      return ps;
    } catch (SQLException e) {
      // 设置参数失败时调用方拿不到 ps，必须在这里关闭
      ps.close();
      throw e;
    }
  }

  private static RuntimeException translate(String sql, SQLException e) {
    String message = e.getMessage() == null ? "" : e.getMessage();
    if (message.contains("UNIQUE constraint failed")) {
      return new UniqueViolationException(message, e);
    }
    return new DataAccessException("SQL 执行失败：" + sql, e);
  }

  @Override
  public void close() {
    try {
      connection.close();
    } catch (SQLException e) {
      throw new DataAccessException("关闭数据库失败", e);
    }
  }

  /**
   * 把结果集的一行映射为对象。
   *
   * @param <T> 对象类型
   */
  @FunctionalInterface
  public interface RowMapper<T> {

    /** 映射当前行。 */
    T map(ResultSet rs) throws SQLException;
  }

  /**
   * 违反唯一约束，例如同一商品出现第二条有效预约。
   */
  public static final class UniqueViolationException extends DataAccessException {

    private static final long serialVersionUID = 1L;

    UniqueViolationException(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
