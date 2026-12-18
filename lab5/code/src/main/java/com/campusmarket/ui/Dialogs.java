package com.campusmarket.ui;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 提示框工具。所有异常都在这里转换为中文提示，界面上不会出现英文异常堆栈或 SQL 报错。
 */
public final class Dialogs {

  private static Runnable onUnauthorized = () -> {};

  private Dialogs() {
  }

  /** 设置登录失效时的处理（通常是回到登录页）。 */
  public static void setOnUnauthorized(Runnable handler) {
    onUnauthorized = handler == null ? () -> {} : handler;
  }

  /**
   * 执行一个界面操作，失败时弹出中文提示。
   *
   * @return 操作是否成功
   */
  public static boolean attempt(Component parent, Runnable action) {
    try {
      action.run();
      return true;
    } catch (RuntimeException e) {
      showError(parent, e);
      return false;
    }
  }

  /** 把异常显示为中文提示。 */
  public static void showError(Component parent, Throwable error) {
    if (error instanceof BusinessException be) {
      JOptionPane.showMessageDialog(parent, be.getMessage(), be.code().title(),
          be.code() == ErrorCode.VALIDATION ? JOptionPane.WARNING_MESSAGE
              : JOptionPane.ERROR_MESSAGE);
      if (be.code() == ErrorCode.UNAUTHORIZED) {
        onUnauthorized.run();
      }
      return;
    }
    error.printStackTrace();
    JOptionPane.showMessageDialog(parent, "系统繁忙，操作未完成，请稍后重试。", "系统错误",
        JOptionPane.ERROR_MESSAGE);
  }

  /** 成功提示。 */
  public static void info(Component parent, String message) {
    JOptionPane.showMessageDialog(parent, message, "提示", JOptionPane.INFORMATION_MESSAGE);
  }

  /** 二次确认。 */
  public static boolean confirm(Component parent, String message) {
    return JOptionPane.showConfirmDialog(parent, message, "请确认", JOptionPane.OK_CANCEL_OPTION,
        JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
  }

  /**
   * 弹出多行文本输入框，用于填写拒绝理由、终止原因、驳回理由等。
   *
   * @param title 标题
   * @param hint 说明文字
   * @param required 是否必填；必填时空输入会要求重新填写
   * @return 用户输入；点击取消时返回空
   */
  public static Optional<String> askText(Component parent, String title, String hint,
      boolean required) {
    JTextArea area = new JTextArea(4, 32);
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    JPanel panel = new JPanel(new BorderLayout(0, 8));
    JLabel label = new JLabel("<html><body style='width:300px'>" + hint + "</body></html>");
    panel.add(label, BorderLayout.NORTH);
    JScrollPane scroll = new JScrollPane(area);
    scroll.setPreferredSize(new Dimension(360, 110));
    panel.add(scroll, BorderLayout.CENTER);
    panel.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
    while (true) {
      int choice = JOptionPane.showConfirmDialog(parent, panel, title,
          JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
      if (choice != JOptionPane.OK_OPTION) {
        return Optional.empty();
      }
      String text = area.getText().trim();
      if (!required || !text.isEmpty()) {
        return Optional.of(text);
      }
      JOptionPane.showMessageDialog(parent, "该项为必填，请填写后再提交。", "输入不合法",
          JOptionPane.WARNING_MESSAGE);
    }
  }
}
