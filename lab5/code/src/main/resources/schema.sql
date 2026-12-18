-- 校园二手交易平台数据库结构（SQLite）
-- 金额统一以“分”为单位的整数保存，时间统一保存为 yyyy-MM-dd HH:mm:ss 文本。
-- 实验五：users 增加 status（启用/停用），items 允许 0 元（免费赠送）并增加 removed_at（管理员删除）。

CREATE TABLE IF NOT EXISTS users (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  account       TEXT    NOT NULL UNIQUE,
  nickname      TEXT    NOT NULL,
  password_hash TEXT    NOT NULL,
  contact       TEXT,
  role          TEXT    NOT NULL,
  status        TEXT    NOT NULL DEFAULT 'ACTIVE',
  created_at    TEXT    NOT NULL
);

CREATE TABLE IF NOT EXISTS items (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  seller_id     INTEGER NOT NULL REFERENCES users (id),
  title         TEXT    NOT NULL,
  category      TEXT    NOT NULL,
  price_cents   INTEGER NOT NULL CHECK (price_cents >= 0),
  quality       TEXT,
  description   TEXT,
  images        TEXT,
  status        TEXT    NOT NULL,
  reject_reason TEXT,
  off_reason    TEXT,
  version       INTEGER NOT NULL DEFAULT 0,
  created_at    TEXT    NOT NULL,
  updated_at    TEXT    NOT NULL,
  removed_at    TEXT
);

CREATE INDEX IF NOT EXISTS idx_items_status ON items (status);
CREATE INDEX IF NOT EXISTS idx_items_seller ON items (seller_id);

CREATE TABLE IF NOT EXISTS reservations (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  item_id      INTEGER NOT NULL REFERENCES items (id),
  buyer_id     INTEGER NOT NULL REFERENCES users (id),
  seller_id    INTEGER NOT NULL REFERENCES users (id),
  price_cents  INTEGER NOT NULL,
  status       TEXT    NOT NULL,
  cancel_type  TEXT,
  reason       TEXT,
  create_time  TEXT    NOT NULL,
  expire_time  TEXT    NOT NULL,
  confirm_time TEXT,
  finish_time  TEXT
);

-- 同一商品同一时间只允许存在一条有效预约（待确认或已确认）
CREATE UNIQUE INDEX IF NOT EXISTS uk_active_reservation
  ON reservations (item_id) WHERE status IN ('WAITING', 'CONFIRMED');
CREATE INDEX IF NOT EXISTS idx_reservations_buyer ON reservations (buyer_id);
CREATE INDEX IF NOT EXISTS idx_reservations_seller ON reservations (seller_id);

CREATE TABLE IF NOT EXISTS reports (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  item_id     INTEGER NOT NULL REFERENCES items (id),
  reporter_id INTEGER NOT NULL REFERENCES users (id),
  reason      TEXT    NOT NULL,
  description TEXT,
  status      TEXT    NOT NULL,
  result      TEXT,
  handler_id  INTEGER REFERENCES users (id),
  create_time TEXT    NOT NULL,
  handle_time TEXT
);

-- 同一用户对同一商品只能有一条未处理举报
CREATE UNIQUE INDEX IF NOT EXISTS uk_pending_report
  ON reports (item_id, reporter_id) WHERE status = 'PENDING';

CREATE TABLE IF NOT EXISTS operation_logs (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  operator_id   INTEGER,
  operator_name TEXT    NOT NULL,
  type          TEXT    NOT NULL,
  target_type   TEXT    NOT NULL,
  target_id     INTEGER NOT NULL,
  item_id       INTEGER,
  from_status   TEXT,
  to_status     TEXT,
  reason        TEXT,
  time          TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_logs_time ON operation_logs (time);
CREATE INDEX IF NOT EXISTS idx_logs_item ON operation_logs (item_id);

-- 操作日志只允许追加，禁止修改与删除
CREATE TRIGGER IF NOT EXISTS trg_logs_no_update
  BEFORE UPDATE ON operation_logs
BEGIN
  SELECT RAISE(ABORT, 'operation_logs is append-only');
END;

CREATE TRIGGER IF NOT EXISTS trg_logs_no_delete
  BEFORE DELETE ON operation_logs
BEGIN
  SELECT RAISE(ABORT, 'operation_logs is append-only');
END;

-- 请求幂等记录：同一个 Request-Id 重发时直接返回第一次的结果
CREATE TABLE IF NOT EXISTS request_records (
  request_id TEXT    PRIMARY KEY,
  user_id    INTEGER NOT NULL,
  action     TEXT    NOT NULL,
  result_id  INTEGER NOT NULL,
  created_at TEXT    NOT NULL
);

-- 实验五：服务级配置，例如初始管理员的编号（存在即表示已经通过 /v1/bootstrap 完成初始化）
CREATE TABLE IF NOT EXISTS app_meta (
  key   TEXT PRIMARY KEY,
  value TEXT NOT NULL
);
