package com.campusmarket.ui.user;

import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.ui.ItemImage;
import com.campusmarket.ui.Theme;
import com.campusmarket.util.Times;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.OverlayLayout;

/**
 * 商品市场中的商品卡片。
 */
public class ItemCard extends JPanel {

  private static final long serialVersionUID = 1L;

  /**
   * 创建商品卡片。
   *
   * @param item 商品
   * @param onOpen 点击卡片时的回调
   */
  public ItemCard(Item item, Runnable onOpen) {
    super(new BorderLayout());
    setBackground(Theme.CARD);
    setBorder(BorderFactory.createLineBorder(Theme.BORDER));
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

    JLayeredPane top = new JLayeredPane();
    top.setLayout(new OverlayLayout(top));
    ItemImage image = new ItemImage(item.images(), 220, 150);
    if (item.status() != ItemStatus.PUBLISHED) {
      String text = item.status() == ItemStatus.COMPLETED ? "已成交" : "已被预约";
      JLabel tag = Theme.tag(text, Theme.colorOf(item.status()));
      JPanel tagHolder = Theme.row(0, tag);
      tagHolder.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 0));
      tagHolder.setAlignmentX(0f);
      tagHolder.setAlignmentY(0f);
      top.add(tagHolder, JLayeredPane.PALETTE_LAYER);
    }
    image.setAlignmentX(0f);
    image.setAlignmentY(0f);
    top.add(image, JLayeredPane.DEFAULT_LAYER);
    add(top, BorderLayout.NORTH);

    JPanel info = new JPanel(new BorderLayout(0, 8));
    info.setOpaque(false);
    info.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    JLabel title = new JLabel(item.title());
    title.setFont(Theme.font(Font.PLAIN, 14f));
    info.add(title, BorderLayout.NORTH);
    JPanel priceRow = new JPanel(new BorderLayout());
    priceRow.setOpaque(false);
    priceRow.add(Theme.price(item.price(), 18f), BorderLayout.WEST);
    if (item.quality() != null && !item.quality().isBlank()) {
      priceRow.add(Theme.tag(item.quality(), Theme.MUTED), BorderLayout.EAST);
    }
    info.add(priceRow, BorderLayout.CENTER);
    info.add(Theme.muted(item.sellerName() + " · " + Times.shortText(item.updatedAt())),
        BorderLayout.SOUTH);
    add(info, BorderLayout.CENTER);

    addMouseListener(new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        onOpen.run();
      }

      @Override
      public void mouseEntered(MouseEvent e) {
        setBorder(BorderFactory.createLineBorder(Theme.PRIMARY));
      }

      @Override
      public void mouseExited(MouseEvent e) {
        setBorder(BorderFactory.createLineBorder(Theme.BORDER));
      }
    });
  }
}
