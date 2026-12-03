package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Item;
import com.campusmarket.model.User;

/**
 * 权限与参数校验的公共方法，集中维护各种拦截提示语。
 */
final class Guards {

  private Guards() {
  }

  /** 必须已登录。 */
  static User requireLogin(User actor) {
    if (actor == null) {
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
    }
    return actor;
  }

  /** 必须是管理员。 */
  static User requireAdmin(User actor) {
    requireLogin(actor);
    if (!actor.isAdmin()) {
      throw BusinessException.forbidden("该操作需要管理员权限，普通用户无权访问");
    }
    return actor;
  }

  /** 必须是普通用户（管理员不参与买卖）。 */
  static User requireTrader(User actor) {
    requireLogin(actor);
    if (actor.isAdmin()) {
      throw BusinessException.forbidden("管理员账号不能参与商品买卖");
    }
    return actor;
  }

  /** 必须是商品的发布者。 */
  static void requireOwner(User actor, Item item) {
    if (item.sellerId() != actor.id()) {
      throw BusinessException.forbidden("只能操作本人发布的商品");
    }
  }

  /** 文本不能为空，返回去掉首尾空白后的内容。 */
  static String requireText(String text, String message) {
    if (text == null || text.isBlank()) {
      throw BusinessException.validation(message);
    }
    return text.trim();
  }

  /** 文本长度不能超过上限。 */
  static String limit(String text, int max, String field) {
    String value = text == null ? "" : text.trim();
    if (value.length() > max) {
      throw BusinessException.validation(field + "不能超过 " + max + " 个字");
    }
    return value;
  }

  /** 统一的“页面已过期”异常。 */
  static BusinessException staleItem() {
    return BusinessException.stale("商品状态已更新，请刷新页面后重试");
  }
}
