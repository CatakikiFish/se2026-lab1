package com.campusmarket.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * 统计数字卡片：上面是名称，下面是数值。
 */
public class StatTile extends JPanel {

  private static final long serialVersionUID = 1L;

  private final JLabel value = new JLabel("0");

  /**
   * 创建统计卡片。
   *
   * @param label 指标名称
   * @param color 数值颜色
   */
  public StatTile(String label, Color color) {
    super(new BorderLayout(0, 6));
    setBackground(Theme.CARD);
    setBorder(Theme.cardBorder(16));
    add(Theme.muted(label), BorderLayout.NORTH);
    value.setFont(Theme.font(Font.BOLD, 24f));
    value.setForeground(color);
    add(value, BorderLayout.CENTER);
  }

  /** 设置显示的数值。 */
  public void setValue(String text) {
    value.setText(text);
  }

  /** 当前显示的数值。 */
  public String value() {
    return value.getText();
  }
}
