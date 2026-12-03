package com.campusmarket.ui.user;

import com.campusmarket.model.Item;
import com.campusmarket.service.ReportService;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 举报商品（界面 05）。
 */
public class ReportDialog extends JDialog {

  private static final long serialVersionUID = 1L;

  private final transient UiContext ui;
  private final transient Item item;
  private final ButtonGroup reasons = new ButtonGroup();
  private final JTextArea description = new JTextArea(4, 30);
  private boolean submitted;

  /** 创建举报对话框。 */
  public ReportDialog(UiContext ui, Item item) {
    super(ui.window(), "举报商品", ModalityType.APPLICATION_MODAL);
    this.ui = ui;
    this.item = item;
    setContentPane(buildContent());
    pack();
    setLocationRelativeTo(ui.window());
  }

  private JPanel buildContent() {
    JPanel root = new JPanel(new BorderLayout(0, 12));
    root.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
    JPanel head = new JPanel(new GridLayout(2, 1, 0, 4));
    head.add(Theme.title("举报商品"));
    head.add(Theme.muted("被举报商品：" + item.title()));
    root.add(head, BorderLayout.NORTH);

    JPanel center = new JPanel(new BorderLayout(0, 8));
    JPanel options = new JPanel(new GridLayout(0, 3, 8, 4));
    for (String reason : ReportService.REASONS) {
      JRadioButton radio = new JRadioButton(reason);
      radio.setActionCommand(reason);
      reasons.add(radio);
      options.add(radio);
    }
    center.add(labeled("举报原因（必选）", options), BorderLayout.NORTH);
    description.setLineWrap(true);
    description.setWrapStyleWord(true);
    description.putClientProperty("JTextField.placeholderText", "请描述具体问题，便于管理员核实");
    JScrollPane scroll = new JScrollPane(description);
    scroll.setPreferredSize(new Dimension(380, 100));
    center.add(labeled("补充说明", scroll), BorderLayout.CENTER);
    center.add(Theme.muted("同一商品在管理员处理前只能举报一次。恶意举报将被驳回。"),
        BorderLayout.SOUTH);
    root.add(center, BorderLayout.CENTER);

    JButton cancel = Theme.plainButton("取消");
    cancel.addActionListener(e -> dispose());
    JButton submit = Theme.dangerButton("提交举报");
    submit.addActionListener(e -> submit());
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.add(Theme.row(8, cancel, submit), BorderLayout.EAST);
    root.add(buttons, BorderLayout.SOUTH);
    return root;
  }

  private static JPanel labeled(String label, java.awt.Component component) {
    JPanel panel = new JPanel(new BorderLayout(0, 4));
    panel.add(new JLabel(label), BorderLayout.NORTH);
    panel.add(component, BorderLayout.CENTER);
    return panel;
  }

  private void submit() {
    String reason = reasons.getSelection() == null ? null
        : reasons.getSelection().getActionCommand();
    Dialogs.attempt(this, () -> {
      ui.app().reports().submit(ui.user(), item.id(), reason, description.getText());
      submitted = true;
      Dialogs.info(this, "举报已提交，管理员核实后会进行处理。");
      dispose();
    });
  }

  /**
   * 显示对话框并等待关闭。
   *
   * @return 是否成功提交了举报
   */
  public boolean showDialog() {
    setVisible(true);
    return submitted;
  }
}
