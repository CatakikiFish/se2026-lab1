package com.campusmarket.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 校验商品状态机与实验二的状态图一致。
 */
class ItemStatusTest {

  @Test
  void transitionsMatchStateDiagram() {
    assertTrue(ItemStatus.DRAFT.canTransitTo(ItemStatus.PENDING));
    assertTrue(ItemStatus.PENDING.canTransitTo(ItemStatus.PUBLISHED));
    assertTrue(ItemStatus.PENDING.canTransitTo(ItemStatus.DRAFT));
    assertTrue(ItemStatus.PUBLISHED.canTransitTo(ItemStatus.PENDING));
    assertTrue(ItemStatus.PUBLISHED.canTransitTo(ItemStatus.RESERVED));
    assertTrue(ItemStatus.RESERVED.canTransitTo(ItemStatus.PUBLISHED));
    assertTrue(ItemStatus.RESERVED.canTransitTo(ItemStatus.CONFIRMED));
    assertTrue(ItemStatus.CONFIRMED.canTransitTo(ItemStatus.PUBLISHED));
    assertTrue(ItemStatus.CONFIRMED.canTransitTo(ItemStatus.COMPLETED));
    for (ItemStatus s : EnumSet.of(ItemStatus.PUBLISHED, ItemStatus.RESERVED,
        ItemStatus.CONFIRMED)) {
      assertTrue(s.canTransitTo(ItemStatus.OFF_SHELF), s.name());
    }
  }

  @Test
  void illegalTransitionsAreRejected() {
    assertFalse(ItemStatus.DRAFT.canTransitTo(ItemStatus.PUBLISHED));
    assertFalse(ItemStatus.PUBLISHED.canTransitTo(ItemStatus.COMPLETED));
    assertFalse(ItemStatus.RESERVED.canTransitTo(ItemStatus.COMPLETED));
    assertFalse(ItemStatus.PENDING.canTransitTo(ItemStatus.RESERVED));
    for (ItemStatus target : ItemStatus.values()) {
      assertFalse(ItemStatus.COMPLETED.canTransitTo(target));
      assertFalse(ItemStatus.OFF_SHELF.canTransitTo(target));
    }
  }

  @Test
  void finalAndEditableStates() {
    assertTrue(ItemStatus.COMPLETED.isFinal());
    assertTrue(ItemStatus.OFF_SHELF.isFinal());
    assertFalse(ItemStatus.CONFIRMED.isFinal());
    assertEquals(EnumSet.of(ItemStatus.DRAFT, ItemStatus.PUBLISHED),
        EnumSet.copyOf(List.of(ItemStatus.values()).stream()
            .filter(ItemStatus::isEditableBySeller).toList()));
  }

  @Test
  void reservationHelpers() {
    LocalDateTime created = LocalDateTime.of(2026, 11, 10, 14, 5);
    Reservation r = new Reservation(412, 1, "计算器", 2, "陈同学", 3, "林同学",
        new BigDecimal("95.00"), ReservationStatus.WAITING, null, null, created,
        created.plusHours(48), null, null);
    assertEquals("R20261110-0412", r.number());
    assertFalse(r.isExpiredAt(created.plusHours(47)));
    assertTrue(r.isExpiredAt(created.plusHours(48)));
    assertTrue(ReservationStatus.WAITING.isActive());
    assertTrue(ReservationStatus.CONFIRMED.isActive());
    assertFalse(ReservationStatus.CANCELLED.isActive());
  }

  @Test
  void operationLogStatusChangeText() {
    OperationLog log = new OperationLog(1, null, "系统", LogType.EXPIRE, "RESERVATION", 1, 1L,
        "已预约", "已发布", null, LocalDateTime.now());
    assertEquals("已预约 → 已发布", log.statusChange());
    OperationLog empty = new OperationLog(1, null, "系统", LogType.REGISTER, "USER", 1, null,
        null, null, null, LocalDateTime.now());
    assertEquals("—", empty.statusChange());
  }
}
