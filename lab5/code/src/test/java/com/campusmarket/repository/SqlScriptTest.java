package com.campusmarket.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 实验四缺陷修复的回归测试：SQL 脚本拆分不能受系统区域设置影响（SpotBugs DM_CONVERT_CASE）。
 */
class SqlScriptTest {

  private static final String SCRIPT = """
      create table a (x integer);
      create trigger trg_a after insert on a
      begin
        update a set x = 1;
      end;
      """;

  private Locale previous;

  @BeforeEach
  void rememberLocale() {
    previous = Locale.getDefault();
  }

  @AfterEach
  void restoreLocale() {
    Locale.setDefault(previous);
  }

  @Test
  void keepsTriggerBodyTogether() {
    List<String> statements = SqlScript.split(SCRIPT);
    assertEquals(2, statements.size(), statements.toString());
  }

  @Test
  void splitDoesNotDependOnTurkishLocale() {
    Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    List<String> statements = SqlScript.split(SCRIPT);
    assertEquals(2, statements.size(), statements.toString());
  }
}
