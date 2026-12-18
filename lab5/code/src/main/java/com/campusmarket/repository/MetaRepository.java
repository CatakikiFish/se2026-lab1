package com.campusmarket.repository;

import java.util.Optional;

/**
 * 服务级键值配置（app_meta 表）的读写，实验五用它保存初始化标记。
 */
public class MetaRepository {

  private final Database db;

  /** 创建配置仓库。 */
  public MetaRepository(Database db) {
    this.db = db;
  }

  /** 读取一项配置。 */
  public Optional<String> get(String key) {
    return db.queryOne("SELECT value FROM app_meta WHERE key = ?", rs -> rs.getString(1), key);
  }

  /**
   * 写入一项新配置。
   *
   * @throws Database.UniqueViolationException 该配置已经存在时
   */
  public void insert(String key, String value) {
    db.update("INSERT INTO app_meta (key, value) VALUES (?, ?)", key, value);
  }
}
