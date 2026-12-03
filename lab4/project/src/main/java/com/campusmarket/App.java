package com.campusmarket;

import com.campusmarket.service.ExpiryScheduler;
import com.campusmarket.service.Session;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.LoginFrame;
import com.campusmarket.ui.MainFrame;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Font;
import java.io.File;
import java.time.Clock;
import java.time.Duration;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * 程序入口。
 *
 * <p>数据库默认保存在当前目录下的 data/campus-market.db，可以用
 * {@code -Dcampusmarket.db=路径} 指定其他位置。首次启动会自动写入演示数据。
 */
public final class App {

  private static final String DB_PROPERTY = "campusmarket.db";
  private static final String DEFAULT_DB = "data/campus-market.db";

  private final AppContext context;
  private JFrame current;

  private App(AppContext context) {
    this.context = context;
  }

  /**
   * 启动桌面程序。
   *
   * @param args 未使用
   */
  public static void main(String[] args) {
    setupLookAndFeel();
    File dbFile = new File(System.getProperty(DB_PROPERTY, DEFAULT_DB));
    File parent = dbFile.getAbsoluteFile().getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
      JOptionPane.showMessageDialog(null, "无法创建数据目录：" + parent, "启动失败",
          JOptionPane.ERROR_MESSAGE);
      return;
    }
    AppContext context;
    try {
      context = AppContext.open("jdbc:sqlite:" + dbFile.getPath(), Clock.systemDefaultZone());
      DemoData.seedIfEmpty(context);
    } catch (RuntimeException e) {
      e.printStackTrace();
      JOptionPane.showMessageDialog(null, "数据库初始化失败，请检查数据文件是否被占用。", "启动失败",
          JOptionPane.ERROR_MESSAGE);
      return;
    }
    App app = new App(context);
    ExpiryScheduler scheduler = new ExpiryScheduler(context.reservations(),
        Duration.ofMinutes(1), released -> SwingUtilities.invokeLater(app::refreshCurrent));
    scheduler.start();
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      scheduler.close();
      context.close();
    }));
    SwingUtilities.invokeLater(app::showLogin);
  }

  private static void setupLookAndFeel() {
    FlatLightLaf.setup();
    Font font = new Font("Microsoft YaHei UI", Font.PLAIN, 14);
    if (!"Dialog".equals(font.getFamily())) {
      UIManager.put("defaultFont", font);
    }
    UIManager.put("Component.arc", 6);
    UIManager.put("Button.arc", 6);
    UIManager.put("TextComponent.arc", 6);
    UIManager.put("Table.showHorizontalLines", true);
  }

  private void showLogin() {
    Dialogs.setOnUnauthorized(null);
    if (current != null) {
      current.dispose();
    }
    current = new LoginFrame(context, this::showMain);
    current.setVisible(true);
  }

  private void showMain(Session session) {
    current.dispose();
    MainFrame main = new MainFrame(context, session, this::showLogin);
    Dialogs.setOnUnauthorized(() -> SwingUtilities.invokeLater(this::showLogin));
    current = main;
    main.setVisible(true);
  }

  private void refreshCurrent() {
    if (current instanceof MainFrame main) {
      main.refreshAll();
    }
  }
}
