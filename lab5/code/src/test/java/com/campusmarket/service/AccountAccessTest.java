package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.AppContext;
import com.campusmarket.MutableClock;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * 实验五新增的账号业务：初始化、接口注册、停用与权限调整。使用空库，不预置任何账号。
 */
class AccountAccessTest {

  private static final String ADMIN_PASSWORD = "admin pass 2026";
  private static final String PASSWORD = "buyer pass 2026";

  private AppContext app;
  private AuthService auth;

  @BeforeEach
  void setUp() {
    app = AppContext.open("jdbc:sqlite::memory:",
        new MutableClock(LocalDateTime.of(2026, 12, 18, 9, 0)));
    auth = app.auth();
  }

  @AfterEach
  void tearDown() {
    app.close();
  }

  @Test
  void bootstrapCreatesInitialAdminOnlyOnce() {
    assertFalse(auth.isInitialized());
    User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    assertEquals(AuthService.INITIAL_ADMIN_NAME, admin.nickname());
    assertEquals(Role.ADMIN, admin.role());
    assertTrue(admin.isActive());
    assertTrue(auth.isInitialized());
    assertEquals(admin.id(), auth.initialAdminId().orElseThrow());
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> auth.bootstrap("another_admin", ADMIN_PASSWORD));
    assertEquals("ALREADY_INITIALIZED", e.reason());
  }

  @Test
  void bootstrapIsRejectedWhenAccountsAlreadyExist() {
    auth.createAdmin("admin", "平台管理员", "Admin123");
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> auth.bootstrap("course_admin", ADMIN_PASSWORD));
    assertEquals("ALREADY_INITIALIZED", e.reason());
    assertFalse(auth.isInitialized());
  }

  @Test
  void registerAccountNeedsInitialization() {
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> auth.registerAccount("trial_buyer", PASSWORD, null));
    assertEquals("NOT_INITIALIZED", e.reason());
  }

  @Test
  void registerAccountUsesDefaultsAndRejectsDuplicates() {
    auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, null);
    assertEquals("trial_buyer", buyer.nickname());
    assertEquals(Role.USER, buyer.role());
    assertEquals(AccountStatus.ACTIVE, buyer.status());
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> auth.registerAccount("trial_buyer", PASSWORD, "另一个人"));
    assertEquals("USERNAME_TAKEN", e.reason());
  }

  @Test
  void everyLoginIssuesAnotherToken() {
    auth.bootstrap("course_admin", ADMIN_PASSWORD);
    Session first = auth.openSession("course_admin", ADMIN_PASSWORD);
    Session second = auth.openSession("course_admin", ADMIN_PASSWORD);
    assertNotEquals(first.token(), second.token());
    assertTrue(first.token().matches("^[A-Za-z0-9_-]{43}$"));
    auth.logout(first.token());
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> auth.authenticate(first.token()));
    assertEquals("course_admin", auth.authenticate(second.token()).account());
  }

  @Test
  void passwordsAreComparedAsIsWithoutTrimming() {
    auth.bootstrap("course_admin", ADMIN_PASSWORD);
    auth.registerAccount("space_user", "        ", null);
    assertEquals("space_user", auth.openSession("space_user", "        ").user().account());
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> auth.openSession("space_user", "       "));
  }

  @Test
  void longPasswordsDifferingAfterSeventyTwoBytesAreDistinguished() {
    auth.bootstrap("course_admin", ADMIN_PASSWORD);
    String prefix = "😀".repeat(127);
    auth.registerAccount("long_pw", prefix + "A", null);
    assertEquals("long_pw", auth.openSession("long_pw", prefix + "A").user().account());
    BusinessException e = assertBusiness(ErrorCode.UNAUTHORIZED,
        () -> auth.openSession("long_pw", prefix + "B"));
    assertEquals(AuthService.INVALID_CREDENTIALS, e.reason());
  }

  @Test
  void disablingAnAccountBlocksLoginAndRevokesTokens() {
    final User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, "测试买家");
    Session session = auth.openSession("trial_buyer", PASSWORD);
    User disabled = auth.updateAccess(admin, buyer.id(), Role.USER, AccountStatus.DISABLED);
    assertEquals(AccountStatus.DISABLED, disabled.status());
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> auth.authenticate(session.token()));
    BusinessException e = assertBusiness(ErrorCode.UNAUTHORIZED,
        () -> auth.openSession("trial_buyer", PASSWORD));
    assertEquals(AuthService.INVALID_CREDENTIALS, e.reason());
    // 重新启用后可以再次登录，但旧令牌不会恢复
    auth.updateAccess(admin, buyer.id(), Role.USER, AccountStatus.ACTIVE);
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> auth.authenticate(session.token()));
    assertEquals(buyer.id(), auth.openSession("trial_buyer", PASSWORD).user().id());
  }

  @Test
  void unchangedAccessKeepsExistingTokens() {
    final User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, null);
    Session session = auth.openSession("trial_buyer", PASSWORD);
    User same = auth.updateAccess(admin, buyer.id(), Role.USER, AccountStatus.ACTIVE);
    assertEquals(buyer, same);
    assertEquals(buyer.id(), auth.authenticate(session.token()).id());
  }

  @Test
  void grantingAdminRevokesOldTokensAndIsLogged() {
    final User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, null);
    Session session = auth.openSession("trial_buyer", PASSWORD);
    auth.updateAccess(admin, buyer.id(), Role.ADMIN, AccountStatus.ACTIVE);
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> auth.authenticate(session.token()));
    assertTrue(auth.openSession("trial_buyer", PASSWORD).user().isAdmin());
    List<LogType> types = app.logs().query(admin, LogQuery.all()).stream()
        .map(log -> log.type()).toList();
    assertTrue(types.contains(LogType.INIT_ADMIN));
    assertTrue(types.contains(LogType.CHANGE_ACCESS));
  }

  @Test
  void selfInitialAdminAndMissingTargetsAreRejected() {
    final User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, null);
    User second = auth.updateAccess(admin, buyer.id(), Role.ADMIN, AccountStatus.ACTIVE);
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> auth.updateAccess(admin, admin.id(), Role.ADMIN, AccountStatus.DISABLED));
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> auth.updateAccess(second, admin.id(), Role.USER, AccountStatus.ACTIVE));
    assertBusiness(ErrorCode.NOT_FOUND,
        () -> auth.updateAccess(admin, 9999, Role.USER, AccountStatus.ACTIVE));
    User plain = auth.registerAccount("plain_buyer", PASSWORD, null);
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> auth.updateAccess(plain, buyer.id(), Role.USER, AccountStatus.ACTIVE));
  }

  @Test
  void listAccountsIsForAdminsAndIncludesDisabledAccounts() {
    final User admin = auth.bootstrap("course_admin", ADMIN_PASSWORD);
    User buyer = auth.registerAccount("trial_buyer", PASSWORD, null);
    auth.updateAccess(admin, buyer.id(), Role.USER, AccountStatus.DISABLED);
    List<User> all = auth.listAccounts(admin);
    assertEquals(2, all.size());
    assertSame(AccountStatus.DISABLED, all.get(1).status());
    assertBusiness(ErrorCode.FORBIDDEN, () -> auth.listAccounts(buyer));
  }

  private static BusinessException assertBusiness(ErrorCode code, Executable executable) {
    BusinessException e = Assertions.assertThrows(BusinessException.class, executable);
    assertEquals(code, e.code(), e.getMessage());
    return e;
  }
}
