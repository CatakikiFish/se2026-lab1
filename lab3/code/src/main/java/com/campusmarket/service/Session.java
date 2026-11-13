package com.campusmarket.service;

import com.campusmarket.model.User;
import java.time.LocalDateTime;

/**
 * 登录会话凭证。
 *
 * @param token 随机生成的凭证
 * @param user 登录用户
 * @param expiresAt 过期时间
 */
public record Session(String token, User user, LocalDateTime expiresAt) {
}
