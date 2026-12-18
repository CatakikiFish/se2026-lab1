package com.campusmarket.ui.admin;

import com.campusmarket.ui.Theme;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/**
 * 简单的分组柱状图：每个分类两根柱子（商品数、成交件数）。
 */
public class BarChart extends JComponent {

  private static final long serialVersionUID = 1L;
  private static final Color FIRST = new Color(0x409EFF);
  private static final Color SECOND = new Color(0x67C23A);

  private transient List<Bar> bars = new ArrayList<>();
  private final String firstName;
  private final String secondName;

  /**
   * 创建柱状图。
   *
   * @param firstName 第一组数据名称
   * @param secondName 第二组数据名称
   */
  public BarChart(String firstName, String secondName) {
    this.firstName = firstName;
    this.secondName = secondName;
    setPreferredSize(new Dimension(420, 240));
  }

  /** 设置数据并重绘。 */
  public void setBars(List<Bar> newBars) {
    bars = List.copyOf(newBars);
    repaint();
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setFont(Theme.font(Font.PLAIN, 12f));
    FontMetrics fm = g2.getFontMetrics();
    int left = 36;
    int right = 12;
    int top = 30;
    int bottom = 28;
    final int w = getWidth() - left - right;
    final int h = getHeight() - top - bottom;
    paintLegend(g2, fm, left);
    long max = 1;
    for (Bar bar : bars) {
      max = Math.max(max, Math.max(bar.first(), bar.second()));
    }
    max = niceCeiling(max);
    g2.setColor(Theme.BORDER);
    for (int i = 0; i <= 4; i++) {
      int y = top + h - h * i / 4;
      g2.drawLine(left, y, left + w, y);
      String label = String.valueOf(max * i / 4);
      g2.setColor(Theme.MUTED);
      g2.drawString(label, left - 6 - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
      g2.setColor(Theme.BORDER);
    }
    if (bars.isEmpty()) {
      g2.dispose();
      return;
    }
    int slot = w / bars.size();
    int barWidth = Math.max(6, Math.min(24, slot / 4));
    for (int i = 0; i < bars.size(); i++) {
      Bar bar = bars.get(i);
      int center = left + slot * i + slot / 2;
      drawBar(g2, center - barWidth - 1, barWidth, top, h, bar.first(), max, FIRST);
      drawBar(g2, center + 1, barWidth, top, h, bar.second(), max, SECOND);
      g2.setColor(Theme.TEXT);
      g2.drawString(bar.label(), center - fm.stringWidth(bar.label()) / 2,
          top + h + fm.getAscent() + 6);
    }
    g2.dispose();
  }

  private void paintLegend(Graphics2D g2, FontMetrics fm, int left) {
    int x = left;
    for (int i = 0; i < 2; i++) {
      g2.setColor(i == 0 ? FIRST : SECOND);
      g2.fillRoundRect(x, 8, 10, 10, 3, 3);
      String name = i == 0 ? firstName : secondName;
      g2.setColor(Theme.MUTED);
      g2.drawString(name, x + 14, 8 + fm.getAscent() - 2);
      x += 14 + fm.stringWidth(name) + 18;
    }
  }

  private static void drawBar(Graphics2D g2, int x, int width, int top, int h, long value,
      long max, Color color) {
    int barHeight = (int) Math.round((double) h * value / max);
    g2.setColor(color);
    g2.fillRoundRect(x, top + h - barHeight, width, barHeight, 4, 4);
    if (value > 0) {
      String text = String.valueOf(value);
      FontMetrics fm = g2.getFontMetrics();
      g2.setColor(Theme.TEXT);
      g2.drawString(text, x + (width - fm.stringWidth(text)) / 2, top + h - barHeight - 3);
    }
  }

  /** 取不小于 value 的刻度上限（4 的 2 的幂倍），数值极大时直接返回 value。 */
  static long niceCeiling(long value) {
    long step = 4;
    // 再乘 2 会超出 long 的范围时停止，否则 step 溢出后循环不会结束
    while (step < value && step <= Long.MAX_VALUE / 2) {
      step *= 2;
    }
    return Math.max(step, value);
  }

  /**
   * 一个分类的数据。
   *
   * @param label 分类名称
   * @param first 第一组数值
   * @param second 第二组数值
   */
  public record Bar(String label, long first, long second) {
  }
}
