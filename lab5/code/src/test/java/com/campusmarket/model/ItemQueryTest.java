package com.campusmarket.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 实验四缺陷修复的回归测试：查询条件对象不能被外部修改（SpotBugs EI_EXPOSE_REP）。
 */
class ItemQueryTest {

  @Test
  void statusesAreReadOnly() {
    Set<ItemStatus> input = EnumSet.of(ItemStatus.PUBLISHED, ItemStatus.RESERVED);
    ItemQuery query = new ItemQuery(null, null, null, null, input, null, 0, 0);
    input.add(ItemStatus.COMPLETED);
    assertEquals(EnumSet.of(ItemStatus.PUBLISHED, ItemStatus.RESERVED), query.statuses());
    assertThrows(UnsupportedOperationException.class,
        () -> query.statuses().add(ItemStatus.DRAFT));
  }

  @Test
  void normalizesPagingParameters() {
    ItemQuery query = new ItemQuery(null, null, null, null, null, null, 0, 0);
    assertEquals(1, query.page());
    assertEquals(ItemQuery.DEFAULT_SIZE, query.size());
    assertEquals(EnumSet.of(ItemStatus.PUBLISHED), query.statuses());
    assertEquals(ItemQuery.Sort.NEWEST, query.sort());
  }
}
