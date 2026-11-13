package com.campusmarket.ui;

import com.campusmarket.AppContext;
import com.campusmarket.model.User;
import com.campusmarket.service.Session;
import com.campusmarket.ui.admin.LogPanel;
import com.campusmarket.ui.admin.PlatformStatsPanel;
import com.campusmarket.ui.admin.ReportHandlePanel;
import com.campusmarket.ui.admin.ReviewPanel;
import com.campusmarket.ui.user.AccountPanel;
import com.campusmarket.ui.user.ItemEditorDialog;
import com.campusmarket.ui.user.MarketPanel;
import com.campusmarket.ui.user.MyItemsPanel;
import com.campusmarket.ui.user.MyReservationsPanel;
import com.campusmarket.ui.user.ReceivedReservationsPanel;
import com.campusmarket.ui.user.UserStatsPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.WindowConstants;

/**
 * 登录后的主窗口：顶部导航 + 页面区域。普通用户看到“逛市场 / 个人中心”，管理员看到“管理后台”。
 */
public class MainFrame extends JFrame implements UiContext {

  private static final long serialVersionUID = 1L;

  /** 页面名称：逛市场。 */
  public static final String MARKET = "逛市场";
  /** 页面名称：个人中心。 */
  public static final String CENTER = "个人中心";
  /** 页面名称：管理后台。 */
  public static final String ADMIN = "管理后台";

  private final transient AppContext app;
  private final transient Session session;
  private final transient Runnable onLogout;
  private final CardLayout cards = new CardLayout();
  private final JPanel body = new JPanel(cards);
  private final Map<String, JComponent> pages = new LinkedHashMap<>();
  private final Map<String, JToggleButton> navButtons = new LinkedHashMap<>();
  private final ButtonGroup navGroup = new ButtonGroup();
  private String currentPage;

  /**
   * 创建主窗口。
   *
   * @param app 应用上下文
   * @param session 登录会话
   * @param onLogout 退出登录或会话失效后的回调
   */
  public MainFrame(AppContext app, Session session, Runnable onLogout) {
    super("校园二手交易平台");
    this.app = app;
    this.session = session;
    this.onLogout = onLogout;
    setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
    setMinimumSize(new Dimension(1100, 700));
    setSize(1280, 820);
    setLocationRelativeTo(null);

    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(Theme.BACKGROUND);
    body.setOpaque(false);
    buildPages(session.user());
    root.add(buildHeader(session.user()), BorderLayout.NORTH);
    root.add(body, BorderLayout.CENTER);
    setContentPane(root);
    showPage(pages.keySet().iterator().next());
  }

  private void buildPages(User user) {
    if (user.isAdmin()) {
      SideNavPage admin = new SideNavPage();
      admin.addGroup("内容治理");
      admin.addPage(ReviewPanel.NAME, new ReviewPanel(this));
      admin.addPage(ReportHandlePanel.NAME, new ReportHandlePanel(this));
      admin.addGroup("数据");
      admin.addPage(PlatformStatsPanel.NAME, new PlatformStatsPanel(this));
      admin.addPage(LogPanel.NAME, new LogPanel(this));
      addPage(ADMIN, admin);
      return;
    }
    addPage(MARKET, new MarketPanel(this));
    SideNavPage center = new SideNavPage();
    center.addGroup("卖家");
    center.addPage(MyItemsPanel.NAME, new MyItemsPanel(this));
    center.addPage(ReceivedReservationsPanel.NAME, new ReceivedReservationsPanel(this));
    center.addGroup("买家");
    center.addPage(MyReservationsPanel.NAME, new MyReservationsPanel(this));
    center.addGroup("其他");
    center.addPage(UserStatsPanel.NAME, new UserStatsPanel(this));
    center.addPage(AccountPanel.NAME, new AccountPanel(this));
    addPage(CENTER, center);
  }

  private void addPage(String name, JComponent page) {
    pages.put(name, page);
    body.add(page, name);
  }

  private JPanel buildHeader(User user) {
    JPanel header = new JPanel(new BorderLayout());
    header.setBackground(Color.WHITE);
    header.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
        BorderFactory.createEmptyBorder(8, 24, 8, 24)));

    JLabel logo = new JLabel("<html><span style='color:#303133'>校园</span>"
        + "<span style='color:#409EFF'>二手</span></html>");
    logo.setFont(Theme.font(Font.BOLD, 22f));
    logo.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 32));
    JPanel left = Theme.row(4, logo);
    for (String name : pages.keySet()) {
      JToggleButton nav = new JToggleButton(name);
      nav.setFont(Theme.font(Font.PLAIN, 15f));
      nav.putClientProperty("FlatLaf.style", "borderWidth: 0; focusWidth: 0;"
          + " background: #FFFFFF; selectedBackground: #FFFFFF; selectedForeground: #409EFF;"
          + " margin: 6,14,6,14");
      nav.addActionListener(e -> showPage(name));
      navGroup.add(nav);
      navButtons.put(name, nav);
      left.add(nav);
    }

    JPanel right = Theme.row(10);
    if (!user.isAdmin()) {
      JButton publish = Theme.primaryButton("+ 发布闲置");
      publish.addActionListener(e -> {
        if (ItemEditorDialog.create(this).showDialog()) {
          refreshAll();
        }
      });
      right.add(publish);
    }
    JLabel avatar = new JLabel(user.nickname().substring(0, 1), SwingConstants.CENTER);
    avatar.setOpaque(true);
    avatar.setBackground(Theme.PRIMARY_LIGHT);
    avatar.setForeground(Theme.PRIMARY);
    avatar.setFont(Theme.font(Font.BOLD, 14f));
    avatar.setPreferredSize(new Dimension(32, 32));
    avatar.putClientProperty("FlatLaf.style", "arc: 999");
    JLabel name = new JLabel(user.nickname() + (user.isAdmin() ? "（管理员）" : ""));
    JButton logout = Theme.linkButton("退出");
    logout.addActionListener(e -> logout());
    right.add(avatar);
    right.add(name);
    right.add(logout);

    header.add(left, BorderLayout.WEST);
    header.add(right, BorderLayout.EAST);
    return header;
  }

  /** 切换顶部页面。 */
  public void showPage(String name) {
    currentPage = name;
    navButtons.get(name).setSelected(true);
    cards.show(body, name);
    if (pages.get(name) instanceof Refreshable page) {
      page.refresh();
    }
  }

  /** 切换到“个人中心”或“管理后台”的某个子页面。 */
  public void showSubPage(String top, String sub) {
    showPage(top);
    if (pages.get(top) instanceof SideNavPage nav) {
      nav.show(sub);
    }
  }

  private void logout() {
    app.auth().logout(session.token());
    dispose();
    onLogout.run();
  }

  @Override
  public AppContext app() {
    return app;
  }

  @Override
  public User user() {
    return app.auth().authenticate(session.token());
  }

  @Override
  public void refreshAll() {
    if (currentPage != null && pages.get(currentPage) instanceof Refreshable page) {
      page.refresh();
    }
  }

  @Override
  public Window window() {
    return this;
  }
}
