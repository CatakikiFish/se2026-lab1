package com.campusmarket.model;

import java.time.LocalDateTime;

/**
 * 平台用户。
 *
 * @param id 用户编号
 * @param account 登录账号（桌面端为学号或手机号，HTTP 接口注册的为小写用户名）
 * @param nickname 昵称，即 HTTP 接口中的显示名
 * @param passwordHash 密码哈希，绝不保存明文
 * @param contact 预留联系方式，仅在卖家确认预约后向交易对方展示
 * @param role 角色
 * @param status 账号状态
 * @param createdAt 注册时间
 */
public record User(long id, String account, String nickname, String passwordHash,
    String contact, Role role, AccountStatus status, LocalDateTime createdAt) {

  /** 是否为管理员。 */
  public boolean isAdmin() {
    return role == Role.ADMIN;
  }

  /** 账号是否处于启用状态。 */
  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }
}
