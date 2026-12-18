package com.campusmarket.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 把 SQL 脚本拆分成单条语句。会跳过注释，并正确处理触发器中 BEGIN ... END 之间的分号。
 */
final class SqlScript {

  private SqlScript() {
  }

  /**
   * 拆分脚本。
   *
   * @param script 完整脚本
   * @return 语句列表（不含末尾分号）
   */
  static List<String> split(String script) {
    List<String> statements = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean inTrigger = false;
    for (String rawLine : script.split("\\R")) {
      String line = rawLine.strip();
      if (line.isEmpty() || line.startsWith("--")) {
        continue;
      }
      current.append(line).append('\n');
      String upper = line.toUpperCase(Locale.ROOT);
      if (upper.startsWith("CREATE TRIGGER")) {
        inTrigger = true;
      }
      boolean statementEnds = inTrigger ? upper.equals("END;") : line.endsWith(";");
      if (statementEnds) {
        String sql = current.toString().strip();
        statements.add(sql.substring(0, sql.length() - 1));
        current.setLength(0);
        inTrigger = false;
      }
    }
    if (!current.toString().isBlank()) {
      statements.add(current.toString().strip());
    }
    return statements;
  }
}
