package com.campusmarket.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.exception.DataAccessException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabaseTest {

  private Database db;

  @BeforeEach
  void open() {
    db = Database.open("jdbc:sqlite::memory:");
    db.insert("INSERT INTO users (account, nickname, password_hash, role, created_at)"
        + " VALUES ('a', 'A', 'x', 'USER', '2026-11-10 09:00:00')");
  }

  @AfterEach
  void close() {
    db.close();
  }

  @Test
  void failedTransactionRollsBackEverything() {
    assertThrows(IllegalStateException.class, () -> db.run(() -> {
      db.update("UPDATE users SET nickname = 'changed'");
      throw new IllegalStateException("boom");
    }));
    assertEquals("A", db.queryOne("SELECT nickname FROM users", rs -> rs.getString(1))
        .orElseThrow());
  }

  @Test
  void nestedTransactionRollsBackWithOuter() {
    assertThrows(IllegalStateException.class, () -> db.run(() -> {
      db.run(() -> db.update("UPDATE users SET nickname = 'inner'"));
      throw new IllegalStateException("outer fails");
    }));
    assertEquals("A", db.queryOne("SELECT nickname FROM users", rs -> rs.getString(1))
        .orElseThrow());
  }

  @Test
  void operationLogsAreAppendOnly() {
    db.insert("INSERT INTO operation_logs (operator_name, type, target_type, target_id, time)"
        + " VALUES ('系统', 'EXPIRE', 'ITEM', 1, '2026-11-10 09:00:00')");
    assertThrows(DataAccessException.class,
        () -> db.update("UPDATE operation_logs SET reason = 'x'"));
    assertThrows(DataAccessException.class, () -> db.update("DELETE FROM operation_logs"));
    assertEquals(1, db.queryLong("SELECT COUNT(*) FROM operation_logs"));
  }

  @Test
  void onlyOneActiveReservationPerItem() {
    db.insert("INSERT INTO items (seller_id, title, category, price_cents, status, created_at,"
        + " updated_at) VALUES (1, 't', 'BOOKS', 100, 'RESERVED', 'x', 'x')");
    String sql = "INSERT INTO reservations (item_id, buyer_id, seller_id, price_cents, status,"
        + " create_time, expire_time) VALUES (1, 1, 1, 100, ?, 'x', 'y')";
    db.insert(sql, "CANCELLED");
    db.insert(sql, "WAITING");
    assertThrows(Database.UniqueViolationException.class, () -> db.insert(sql, "CONFIRMED"));
    db.insert(sql, "CANCELLED");
    assertEquals(3, db.queryLong("SELECT COUNT(*) FROM reservations"));
  }

  @Test
  void splitsScriptWithTriggers() {
    List<String> statements = SqlScript.split("""
        -- comment
        CREATE TABLE a (id INTEGER);
        CREATE TRIGGER t BEFORE DELETE ON a
        BEGIN
          SELECT RAISE(ABORT, 'no');
        END;
        INSERT INTO a VALUES (1);
        """);
    assertEquals(3, statements.size());
    assertTrue(statements.get(1).startsWith("CREATE TRIGGER"));
    assertTrue(statements.get(1).endsWith("END"));
  }
}
