package com.campusmarket.api;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.User;
import com.campusmarket.service.AuthService;

/**
 * 受保护接口的前两步：先认证令牌（401），再检查调用人的角色（403），之后才轮到参数校验。
 */
final class Access {

  private final AuthService auth;

  Access(AuthService auth) {
    this.auth = auth;
  }

  /**
   * 认证调用人。
   *
   * @return 当前登录的账号
   * @throws ApiException 没有令牌、令牌无效、已撤销或账号已停用时（401）
   */
  User caller(ApiRequest request) {
    String token = request.bearerToken();
    if (token == null) {
      throw ApiException.unauthenticated("缺少有效的 Bearer 令牌");
    }
    try {
      return auth.authenticate(token);
    } catch (BusinessException e) {
      if (e.code() == ErrorCode.UNAUTHORIZED) {
        throw ApiException.unauthenticated(e.getMessage());
      }
      throw e;
    }
  }

  /**
   * 认证调用人并要求其为业务管理员。
   *
   * @return 当前登录的管理员
   * @throws ApiException 未登录（401）或不是管理员（403）时
   */
  User admin(ApiRequest request) {
    User user = caller(request);
    if (!user.isAdmin()) {
      throw ApiException.forbidden("该操作需要业务管理员权限");
    }
    return user;
  }
}
