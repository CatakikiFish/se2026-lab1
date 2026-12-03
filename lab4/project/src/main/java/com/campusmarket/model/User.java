package com.campusmarket.model;

import java.time.LocalDateTime;

/**
 * 平台用户。
 *
 * @param id 用户编号
 * @param account 登录账号（学号或手机号）
 * @param nickname 昵称
 * @param passwordHash BCrypt 密码哈希，绝不保存明文
 * @param contact 预留联系方式，仅在卖家确认预约后向交易对方展示
 * @param role 角色
 * @param createdAt 注册时间
 */
public record User(long id, String account, String nickname, String passwordHash,
    String contact, Role role, LocalDateTime createdAt) {

  /** 是否为管理员。 */
  public boolean isAdmin() {
    return role == Role.ADMIN;
  }
}
