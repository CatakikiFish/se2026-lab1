package com.campusmarket.ui;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.ImageIcon;
import javax.swing.JComponent;

/**
 * 商品图片：有图片时按“裁剪填充”方式显示第一张，没有或读取失败时显示占位图标。
 */
public class ItemImage extends JComponent {

  private static final long serialVersionUID = 1L;
  private static final Map<String, Image> CACHE = new ConcurrentHashMap<>();

  private final transient Image image;

  /**
   * 创建图片控件。
   *
   * @param images 图片路径列表，只显示第一张
   * @param width 首选宽度
   * @param height 首选高度
   */
  public ItemImage(List<String> images, int width, int height) {
    this.image = images.isEmpty() ? null : load(images.get(0));
    setPreferredSize(new Dimension(width, height));
  }

  private static Image load(String path) {
    if (!new File(path).isFile()) {
      return null;
    }
    return CACHE.computeIfAbsent(path, p -> new ImageIcon(p).getImage());
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    int w = getWidth();
    int h = getHeight();
    g2.setColor(new java.awt.Color(0xF0F2F5));
    g2.fillRect(0, 0, w, h);
    if (image != null && image.getWidth(null) > 0) {
      double scale = Math.max((double) w / image.getWidth(null),
          (double) h / image.getHeight(null));
      int iw = (int) Math.round(image.getWidth(null) * scale);
      int ih = (int) Math.round(image.getHeight(null) * scale);
      g2.clipRect(0, 0, w, h);
      g2.drawImage(image, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
    } else {
      paintPlaceholder(g2, w, h);
    }
    g2.dispose();
  }

  private static void paintPlaceholder(Graphics2D g2, int w, int h) {
    int size = Math.max(24, Math.min(w, h) / 4);
    int x = (w - size) / 2;
    int y = (h - size * 4 / 5) / 2;
    int ih = size * 4 / 5;
    g2.setColor(new java.awt.Color(0xC0C4CC));
    g2.setStroke(new BasicStroke(Math.max(2f, size / 18f)));
    g2.drawRoundRect(x, y, size, ih, size / 8, size / 8);
    g2.drawOval(x + size / 5, y + ih / 5, size / 5, size / 5);
    int[] xs = {x + size / 10, x + size * 2 / 5, x + size * 3 / 5, x + size * 7 / 10,
        x + size * 9 / 10};
    int[] ys = {y + ih * 9 / 10, y + ih / 2, y + ih * 3 / 4, y + ih * 3 / 5, y + ih * 9 / 10};
    g2.drawPolyline(xs, ys, xs.length);
  }
}
