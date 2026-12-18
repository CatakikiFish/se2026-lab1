package com.campusmarket.ui;

import com.campusmarket.AppContext;
import com.campusmarket.service.Session;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.WindowConstants;

/**
 * 登录窗口（界面 01）。
 */
public class LoginFrame extends JFrame {

  private static final long serialVersionUID = 1L;

  private final transient AppContext app;
  private final transient Consumer<Session> onLogin;
  private final JTextField accountField = new JTextField();
  private final JPasswordField passwordField = new JPasswordField();

  /**
   * 创建登录窗口。
   *
   * @param app 应用上下文
   * @param onLogin 登录成功后的回调
   */
  public LoginFrame(AppContext app, Consumer<Session> onLogin) {
    super("校园二手交易平台 - 登录");
    this.app = app;
    this.onLogin = onLogin;
    setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
    setContentPane(buildContent());
    setSize(960, 640);
    setLocationRelativeTo(null);
  }

  private JPanel buildContent() {
    JPanel root = new JPanel(new GridBagLayout());
    root.setBackground(Theme.BACKGROUND);

    JPanel card = Theme.card();
    card.setLayout(new GridBagLayout());
    card.setBorder(Theme.cardBorder(32));
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0;
    c.fill = GridBagConstraints.HORIZONTAL;
    c.insets = new Insets(0, 0, 6, 0);

    JLabel logo = new JLabel("校园二手", SwingConstants.CENTER);
    logo.setFont(Theme.font(Font.BOLD, 28f));
    logo.setForeground(Theme.PRIMARY);
    card.add(logo, c);
    JLabel slogan = Theme.muted("闲置好物，校内当面交易");
    slogan.setHorizontalAlignment(SwingConstants.CENTER);
    c.insets = new Insets(0, 0, 24, 0);
    card.add(slogan, c);

    accountField.putClientProperty("JTextField.placeholderText", "学号 / 手机号");
    passwordField.putClientProperty("JTextField.placeholderText", "密码");
    passwordField.putClientProperty("JPasswordField.showRevealButton", true);
    c.insets = new Insets(0, 0, 4, 0);
    card.add(new JLabel("账号"), c);
    c.insets = new Insets(0, 0, 14, 0);
    card.add(Theme.width(accountField, 300), c);
    c.insets = new Insets(0, 0, 4, 0);
    card.add(new JLabel("密码"), c);
    c.insets = new Insets(0, 0, 20, 0);
    card.add(Theme.width(passwordField, 300), c);

    JButton login = Theme.primaryButton("登 录");
    login.addActionListener(e -> doLogin());
    passwordField.addActionListener(e -> doLogin());
    getRootPane().setDefaultButton(login);
    c.insets = new Insets(0, 0, 10, 0);
    card.add(login, c);

    JButton register = Theme.linkButton("还没有账号？立即注册");
    register.addActionListener(e -> new RegisterDialog(this, app, account -> {
      accountField.setText(account);
      passwordField.requestFocusInWindow();
    }).setVisible(true));
    card.add(register, c);

    JLabel tip = Theme.muted("<html><div style='text-align:center'>演示账号：管理员 admin / Admin123"
        + "<br>普通用户 251840001 / abc123</div></html>");
    tip.setHorizontalAlignment(SwingConstants.CENTER);
    tip.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    card.add(tip, c);

    root.add(card);
    return root;
  }

  private void doLogin() {
    Dialogs.attempt(this, () -> {
      Session session = app.auth().login(accountField.getText(),
          new String(passwordField.getPassword()));
      passwordField.setText("");
      onLogin.accept(session);
    });
  }
}
