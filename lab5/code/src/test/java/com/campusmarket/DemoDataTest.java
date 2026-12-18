package com.campusmarket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.User;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class DemoDataTest {

  @Test
  void seedsOnceAndProducesUsableAccounts() {
    try (AppContext app = AppContext.open("jdbc:sqlite::memory:",
        new MutableClock(LocalDateTime.of(2026, 11, 10, 9, 0)))) {
      assertTrue(DemoData.seedIfEmpty(app));
      assertFalse(DemoData.seedIfEmpty(app));
      User admin = app.auth().login(DemoData.ADMIN_ACCOUNT, DemoData.ADMIN_PASSWORD).user();
      assertTrue(admin.isAdmin());
      User lin = app.auth().login("251840001", DemoData.USER_PASSWORD).user();
      assertEquals(8, app.items().search(ItemQuery.defaults()).total());
      assertEquals(2, app.reservations().listAsSeller(lin).stream()
          .filter(r -> r.status().isActive()).count());
      assertEquals(1, app.items().listPending(admin).size());
      assertEquals(1, app.reports().listPending(admin).size());
      assertEquals(1, app.stats().platformStats(admin, null, null, null, null).completedCount());
    }
  }
}
