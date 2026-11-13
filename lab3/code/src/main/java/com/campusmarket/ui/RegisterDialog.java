package com.campusmarket.ui;

import com.campusmarket.AppContext;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.User;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Arrays;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * 注册对话框（界面 02）。只能注册普通用户，管理员账号由后台预置。
 */
public class RegisterDialog extends JDialog {

  private static final long serialVersionUID = 1L;

  private final transient AppContext app;
  private final transient Consumer<String> onRegistered;
  private final JTextField accountField = new JTextField();
  private final JTextField nicknameField = new JTextField();
  private final JPasswordField passwordField = new JPasswordField();
  private final JPasswordField confirmField = new JPasswordField();
  private final JTextField contactField = new JTextField();

  /**
   * 创建注册对话框。
   *
   * @param owner 父窗口
   * @param app 应用上下文
   * @param onRegistered 注册成功后的回调，参数为账号
   */
  public RegisterDialog(Window owner, AppContext app, Consumer<String> onRegistered) {
    super(owner, "注册新账号", ModalityType.APPLICATION_MODAL);
    this.app = app;
    this.onRegistered = onRegistered;
    setContentPane(buildContent());
    pack();
    setLocationRelativeTo(owner);
  }

  private JPanel buildContent() {
    JPanel form = new JPanel(new GridBagLayout());
    form.setBorder(BorderFactory.createEmptyBorder(20, 28, 8, 28));
    accountField.putClientProperty("JTextField.placeholderText", "9 位学号或 11 位手机号");
    nicknameField.putClientProperty("JTextField.placeholderText", "例如：王同学");
    passwordField.putClientProperty("JTextField.placeholderText", "6~20 位，含字母和数字");
    contactField.putClientProperty("JTextField.placeholderText", "微信号或手机号");
    addRow(form, 0, "账号", accountField);
    addRow(form, 1, "昵称", nicknameField);
    addRow(form, 2, "密码", passwordField);
    addRow(form, 3, "确认密码", confirmField);
    addRow(form, 4, "联系方式", contactField);
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 1;
    c.gridy = 5;
    c.anchor = GridBagConstraints.WEST;
    form.add(Theme.muted("联系方式仅在卖家确认预约后向交易对方展示"), c);

    JButton cancel = Theme.plainButton("取消");
    cancel.addActionListener(e -> dispose());
    JButton submit = Theme.primaryButton("注册");
    submit.addActionListener(e -> submit());
    getRootPane().setDefaultButton(submit);
    JPanel buttons = Theme.row(8, cancel, submit);
    buttons.setBorder(BorderFactory.createEmptyBorder(8, 28, 20, 28));

    JPanel root = new JPanel(new BorderLayout());
    JLabel title = Theme.title("注册校园二手账号");
    title.setBorder(BorderFactory.createEmptyBorder(20, 28, 0, 28));
    root.add(title, BorderLayout.NORTH);
    root.add(form, BorderLayout.CENTER);
    root.add(buttons, BorderLayout.SOUTH);
    return root;
  }

  private static void addRow(JPanel form, int row, String label, JComponent field) {
    GridBagConstraints c = new GridBagConstraints();
    c.gridy = row;
    c.insets = new Insets(6, 0, 6, 12);
    c.anchor = GridBagConstraints.EAST;
    form.add(new JLabel(label), c);
    c.gridx = 1;
    c.insets = new Insets(6, 0, 6, 0);
    c.anchor = GridBagConstraints.WEST;
    form.add(Theme.width(field, 280), c);
  }

  private void submit() {
    char[] password = passwordField.getPassword();
    char[] confirm = confirmField.getPassword();
    Dialogs.attempt(this, () -> {
      if (!Arrays.equals(password, confirm)) {
        throw BusinessException.validation("两次输入的密码不一致");
      }
      User user = app.auth().register(accountField.getText(), nicknameField.getText(),
          new String(password), contactField.getText());
      Dialogs.info(this, "注册成功，请使用账号 " + user.account() + " 登录。");
      dispose();
      onRegistered.accept(user.account());
    });
    Arrays.fill(password, '\0');
    Arrays.fill(confirm, '\0');
  }
}
