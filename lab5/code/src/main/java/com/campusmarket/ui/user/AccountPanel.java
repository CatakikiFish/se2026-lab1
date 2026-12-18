package com.campusmarket.ui.user;

import com.campusmarket.model.User;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Refreshable;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Times;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * 账号与联系方式：查看账号信息，修改预留联系方式。
 */
public class AccountPanel extends JPanel implements Refreshable {

  /** 菜单名称。 */
  public static final String NAME = "账号与联系方式";

  private static final long serialVersionUID = 1L;

  private final transient UiContext ui;
  private final JLabel account = new JLabel();
  private final JLabel nickname = new JLabel();
  private final JLabel role = new JLabel();
  private final JLabel created = new JLabel();
  private final JTextField contact = new JTextField();

  /** 创建页面。 */
  public AccountPanel(UiContext ui) {
    super(new BorderLayout(0, 16));
    this.ui = ui;
    setBackground(Theme.CARD);
    setBorder(Theme.cardBorder(20));
    add(Theme.title(NAME), BorderLayout.NORTH);

    JPanel form = new JPanel(new GridBagLayout());
    form.setOpaque(false);
    addRow(form, 0, "账号", account);
    addRow(form, 1, "昵称", nickname);
    addRow(form, 2, "角色", role);
    addRow(form, 3, "注册时间", created);
    addRow(form, 4, "联系方式", Theme.width(contact, 300));
    JButton save = Theme.primaryButton("保存联系方式");
    save.addActionListener(e -> Dialogs.attempt(this, () -> {
      ui.app().auth().updateContact(ui.user(), contact.getText());
      Dialogs.info(this, "联系方式已更新。");
    }));
    addRow(form, 5, "", save);
    addRow(form, 6, "", Theme.muted("联系方式只会在卖家确认预约后，展示给本次交易的对方。"));
    JPanel holder = new JPanel(new BorderLayout());
    holder.setOpaque(false);
    holder.add(form, BorderLayout.NORTH);
    add(holder, BorderLayout.CENTER);
  }

  private static void addRow(JPanel form, int row, String label, JComponent value) {
    GridBagConstraints c = new GridBagConstraints();
    c.gridy = row;
    c.anchor = GridBagConstraints.EAST;
    c.insets = new Insets(8, 0, 8, 16);
    form.add(Theme.muted(label), c);
    c.gridx = 1;
    c.anchor = GridBagConstraints.WEST;
    c.insets = new Insets(8, 0, 8, 0);
    form.add(value, c);
  }

  @Override
  public void refresh() {
    Dialogs.attempt(this, () -> {
      User user = ui.user();
      account.setText(user.account());
      nickname.setText(user.nickname());
      role.setText(user.role().label() + "（买家 / 卖家）");
      created.setText(Times.fullText(user.createdAt()));
      contact.setText(user.contact());
    });
  }
}
