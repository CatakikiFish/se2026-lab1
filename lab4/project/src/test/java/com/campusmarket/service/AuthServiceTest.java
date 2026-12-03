package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * REQ-001 注册登录与 REQ-015 认证安全。
 */
class AuthServiceTest extends TestSupport {

  @Test
  void registersWithStudentIdOrPhone() {
    User student = app.auth().register("251840099", "赵同学", "pass123", "微信 zhao");
    User phone = app.auth().register("13912345678", "钱同学", "pass123", "手机 13912345678");
    assertEquals(Role.USER, student.role());
    assertEquals(Role.USER, phone.role());
  }

  @Test
  void duplicateAccountIsRejected() {
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.auth().register("251840001", "冒名", "pass123", "x"));
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.auth().register("13800138000", "冒名", "pass123", "x"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345", "2518400011", "23800138000", "abcdefghi", "admin"})
  void accountMustBeStudentIdOrPhone(String account) {
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.auth().register(account, "测试", "pass123", "x"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345", "abcdef", "123456", "a1", "abcdefghij1234567890x"})
  void passwordMustMixLettersAndDigits(String password) {
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.auth().register("251840100", "测试", password, "x"));
  }

  @Test
  void contactIsRequired() {
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.auth().register("251840100", "测试", "pass123", " "));
  }

  @Test
  void passwordsAreStoredAsBcryptWithCostAtLeastTen() {
    for (User user : List.of(admin, seller, buyer, other)) {
      assertTrue(user.passwordHash().startsWith("$2a$"), user.passwordHash());
      assertTrue(PasswordHasher.costOf(user.passwordHash()) >= PasswordHasher.MIN_COST);
      assertFalse(user.passwordHash().contains(PASSWORD));
    }
    assertNotEquals(seller.passwordHash(), buyer.passwordHash(), "同一密码的哈希也应不同（加盐）");
  }

  @Test
  void hasherRejectsWeakCostAndMalformedHash() {
    assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(4));
    PasswordHasher hasher = new PasswordHasher();
    assertFalse(hasher.matches("abc123", "plain-text"));
    assertFalse(hasher.matches(null, seller.passwordHash()));
    assertEquals(-1, PasswordHasher.costOf("$1$abc"));
  }

  @Test
  void loginIssuesSessionAndAuthenticates() {
    Session session = app.auth().login("251840001", PASSWORD);
    assertEquals(seller.id(), session.user().id());
    assertEquals(seller.id(), app.auth().authenticate(session.token()).id());
  }

  @Test
  void wrongPasswordOrUnknownAccountIsUnauthorized() {
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().login("251840001", "wrong1"));
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().login("251849999", PASSWORD));
    assertBusiness(ErrorCode.VALIDATION, () -> app.auth().login("", PASSWORD));
  }

  @Test
  void forgedMissingOrExpiredTokensAreRejected() {
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().authenticate(null));
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().authenticate("forged-token"));
    Session session = app.auth().login("251840001", PASSWORD);
    String tampered = session.token().substring(1) + "x";
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().authenticate(tampered));
    clock.advance(AuthService.SESSION_TTL.plus(Duration.ofMinutes(1)));
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().authenticate(session.token()));
  }

  @Test
  void activityExtendsSessionAndLogoutEndsIt() {
    Session session = app.auth().login("251840001", PASSWORD);
    clock.advance(Duration.ofMinutes(90));
    app.auth().authenticate(session.token());
    clock.advance(Duration.ofMinutes(90));
    assertEquals(seller.id(), app.auth().authenticate(session.token()).id());
    app.auth().logout(session.token());
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().authenticate(session.token()));
  }

  /** 实验四修复：登录时清理已经过期的会话。 */
  @Test
  void expiredSessionsArePurgedOnLogin() {
    app.auth().login("251840001", PASSWORD);
    app.auth().login("251840002", PASSWORD);
    assertEquals(2, app.auth().sessionCount());
    clock.advance(AuthService.SESSION_TTL.plus(Duration.ofMinutes(1)));
    Session fresh = app.auth().login("13800138000", PASSWORD);
    assertEquals(1, app.auth().sessionCount());
    assertEquals(other.id(), app.auth().authenticate(fresh.token()).id());
  }

  @Test
  void adminLogsInButCannotTrade() {
    Session session = app.auth().login("admin", "Admin123");
    assertTrue(session.user().isAdmin());
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.items().publish(admin, form("测试", com.campusmarket.model.Category.BOOKS,
            "10"), null));
  }

  @Test
  void updatesContact() {
    User updated = app.auth().updateContact(seller, "微信 new_id");
    assertEquals("微信 new_id", updated.contact());
    assertBusiness(ErrorCode.VALIDATION, () -> app.auth().updateContact(seller, ""));
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.auth().updateContact(null, "x"));
  }
}
