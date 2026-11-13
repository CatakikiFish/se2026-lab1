package com.campusmarket.ui;

import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.model.ReservationStatus;
import com.campusmarket.util.Money;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.math.BigDecimal;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.border.Border;

/**
 * 界面统一的配色、字体与常用控件工厂，配色沿用实验二的界面设计。
 */
public final class Theme {

  /** 主色。 */
  public static final Color PRIMARY = new Color(0x409EFF);
  /** 浅主色背景。 */
  public static final Color PRIMARY_LIGHT = new Color(0xECF5FF);
  /** 危险操作色。 */
  public static final Color DANGER = new Color(0xF56C6C);
  /** 警告色。 */
  public static final Color WARNING = new Color(0xE6A23C);
  /** 成功色。 */
  public static final Color SUCCESS = new Color(0x67C23A);
  /** 价格色。 */
  public static final Color PRICE = new Color(0xF0532A);
  /** 页面背景色。 */
  public static final Color BACKGROUND = new Color(0xF2F3F5);
  /** 卡片背景色。 */
  public static final Color CARD = Color.WHITE;
  /** 边框色。 */
  public static final Color BORDER = new Color(0xE4E7ED);
  /** 主文字色。 */
  public static final Color TEXT = new Color(0x303133);
  /** 次要文字色。 */
  public static final Color MUTED = new Color(0x909399);

  private Theme() {
  }

  /** 基于全局默认字体派生指定样式与字号的字体。 */
  public static Font font(int style, float size) {
    Font base = UIManager.getFont("defaultFont");
    if (base == null) {
      base = UIManager.getFont("Label.font");
    }
    return base.deriveFont(style, size);
  }

  /** 主按钮（蓝底白字）。 */
  public static JButton primaryButton(String text) {
    JButton button = new JButton(text);
    button.putClientProperty("FlatLaf.style",
        "background: #409EFF; foreground: #FFFFFF; borderWidth: 0; focusWidth: 0;"
            + " hoverBackground: #66B1FF; pressedBackground: #3A8EE6");
    return button;
  }

  /** 危险按钮（红字浅红底）。 */
  public static JButton dangerButton(String text) {
    JButton button = new JButton(text);
    button.putClientProperty("FlatLaf.style",
        "background: #FEF0F0; foreground: #F56C6C; borderColor: #FBC4C4; focusWidth: 0");
    return button;
  }

  /** 普通按钮。 */
  public static JButton plainButton(String text) {
    JButton button = new JButton(text);
    button.putClientProperty("FlatLaf.style", "focusWidth: 0");
    return button;
  }

  /** 文字链接样式的按钮。 */
  public static JButton linkButton(String text) {
    JButton button = new JButton(text);
    button.putClientProperty("JButton.buttonType", "borderless");
    button.setForeground(PRIMARY);
    return button;
  }

  /** 卡片标题。 */
  public static JLabel title(String text) {
    JLabel label = new JLabel(text);
    label.setFont(font(Font.BOLD, 16f));
    label.setForeground(TEXT);
    return label;
  }

  /** 次要说明文字。 */
  public static JLabel muted(String text) {
    JLabel label = new JLabel(text);
    label.setForeground(MUTED);
    return label;
  }

  /** 价格文字，例如 ¥95.00。 */
  public static JLabel price(BigDecimal value, float size) {
    JLabel label = new JLabel(Money.format(value));
    label.setFont(font(Font.BOLD, size));
    label.setForeground(PRICE);
    return label;
  }

  /** 状态标签。 */
  public static JLabel tag(String text, Color color) {
    JLabel label = new JLabel(text);
    label.setOpaque(true);
    label.setForeground(color);
    label.setBackground(blend(color, Color.WHITE, 0.88f));
    label.setFont(font(Font.PLAIN, 12f));
    label.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(blend(color, Color.WHITE, 0.6f)),
        BorderFactory.createEmptyBorder(1, 6, 1, 6)));
    return label;
  }

  /** 白色卡片面板。 */
  public static JPanel card() {
    JPanel panel = new JPanel();
    panel.setBackground(CARD);
    panel.setBorder(cardBorder(16));
    return panel;
  }

  /** 卡片边框：浅灰描边加内边距。 */
  public static Border cardBorder(int padding) {
    return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER),
        BorderFactory.createEmptyBorder(padding, padding, padding, padding));
  }

  /** 左对齐、无间隙的透明行面板。 */
  public static JPanel row(int gap, Component... children) {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, gap, 0));
    panel.setOpaque(false);
    for (Component child : children) {
      panel.add(child);
    }
    return panel;
  }

  /** 设置控件的首选宽度。 */
  public static <T extends JComponent> T width(T component, int width) {
    Dimension size = component.getPreferredSize();
    component.setPreferredSize(new Dimension(width, size.height));
    return component;
  }

  /** 商品状态对应的颜色。 */
  public static Color colorOf(ItemStatus status) {
    return switch (status) {
      case PUBLISHED -> SUCCESS;
      case PENDING, RESERVED -> WARNING;
      case CONFIRMED -> PRIMARY;
      case OFF_SHELF -> DANGER;
      default -> MUTED;
    };
  }

  /** 预约状态对应的颜色。 */
  public static Color colorOf(ReservationStatus status) {
    return switch (status) {
      case WAITING -> WARNING;
      case CONFIRMED -> PRIMARY;
      case COMPLETED -> SUCCESS;
      default -> MUTED;
    };
  }

  /** 举报状态对应的颜色。 */
  public static Color colorOf(ReportStatus status) {
    return switch (status) {
      case PENDING -> WARNING;
      case ACCEPTED -> DANGER;
      default -> MUTED;
    };
  }

  /** 按比例混合两种颜色，ratio 为第二种颜色所占比例。 */
  public static Color blend(Color a, Color b, float ratio) {
    float keep = 1f - ratio;
    return new Color(Math.round(a.getRed() * keep + b.getRed() * ratio),
        Math.round(a.getGreen() * keep + b.getGreen() * ratio),
        Math.round(a.getBlue() * keep + b.getBlue() * ratio));
  }
}
