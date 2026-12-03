package com.campusmarket.ui.user;

import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.User;
import com.campusmarket.service.ReservationService;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.ItemImage;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Times;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 商品详情（界面 04）：查看商品信息、预约购买、举报。
 */
public class ItemDetailDialog extends JDialog {

  private static final long serialVersionUID = 1L;

  private final transient UiContext ui;
  private final transient Item item;
  /** 同一个详情窗口内重复点击“预约”使用同一个请求编号，服务端据此防重。 */
  private final String reserveRequestId = UUID.randomUUID().toString();

  /** 创建商品详情对话框。 */
  public ItemDetailDialog(UiContext ui, Item item) {
    super(ui.window(), "商品详情", ModalityType.APPLICATION_MODAL);
    this.ui = ui;
    this.item = item;
    setContentPane(buildContent());
    setSize(860, 520);
    setLocationRelativeTo(ui.window());
  }

  private JPanel buildContent() {
    JPanel root = new JPanel(new BorderLayout(24, 0));
    root.setBorder(BorderFactory.createEmptyBorder(24, 24, 20, 24));
    root.setBackground(Theme.CARD);
    root.add(new ItemImage(item.images(), 360, 360), BorderLayout.WEST);

    JPanel info = new JPanel(new GridBagLayout());
    info.setOpaque(false);
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0;
    c.gridwidth = 2;
    c.anchor = GridBagConstraints.WEST;
    c.fill = GridBagConstraints.HORIZONTAL;
    c.weightx = 1;
    JLabel title = new JLabel("<html>" + item.title() + "</html>");
    title.setFont(Theme.font(Font.BOLD, 20f));
    info.add(title, c);
    c.insets = new Insets(8, 0, 0, 0);
    info.add(Theme.row(8, Theme.tag(item.status().label(), Theme.colorOf(item.status())),
        Theme.muted("商品编号 " + item.id())), c);
    c.insets = new Insets(12, 0, 4, 0);
    info.add(Theme.price(item.price(), 28f), c);

    c.gridwidth = 1;
    int row = 3;
    row = addField(info, row, "分类", item.category().label());
    row = addField(info, row, "成色", blankToDash(item.quality()));
    row = addField(info, row, "卖家", item.sellerName());
    row = addField(info, row, "发布时间", Times.fullText(item.updatedAt()));

    JTextArea description = new JTextArea(blankToDash(item.description()));
    description.setEditable(false);
    description.setLineWrap(true);
    description.setWrapStyleWord(true);
    description.setBackground(Theme.BACKGROUND);
    description.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
    c.gridx = 0;
    c.gridy = row++;
    c.gridwidth = 2;
    c.weighty = 1;
    c.fill = GridBagConstraints.BOTH;
    c.insets = new Insets(10, 0, 10, 0);
    JScrollPane scroll = new JScrollPane(description);
    scroll.setBorder(null);
    info.add(scroll, c);

    c.gridy = row;
    c.weighty = 0;
    c.insets = new Insets(0, 0, 0, 0);
    info.add(Theme.muted("<html>预约后卖家需在 " + ReservationService.CONFIRM_WINDOW.toHours()
        + " 小时内确认；<br>确认后双方可查看对方联系方式，线下当面验货交易。</html>"), c);
    root.add(info, BorderLayout.CENTER);
    root.add(buildButtons(), BorderLayout.SOUTH);
    return root;
  }

  private JPanel buildButtons() {
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.setOpaque(false);
    buttons.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0));
    User me = ui.user();
    boolean mine = item.sellerId() == me.id();
    JButton report = Theme.dangerButton("举报商品");
    report.setEnabled(!mine && ItemStatusHelper.isReportable(item.status()));
    report.addActionListener(e -> {
      if (new ReportDialog(ui, item).showDialog()) {
        dispose();
      }
    });
    JButton close = Theme.plainButton("关闭");
    close.addActionListener(e -> dispose());
    JButton reserve = Theme.primaryButton("预约购买");
    reserve.setEnabled(!mine && item.status() == ItemStatus.PUBLISHED);
    reserve.addActionListener(e -> reserve());
    buttons.add(report, BorderLayout.WEST);
    JPanel right = Theme.row(8);
    if (mine) {
      right.add(Theme.muted("这是你发布的商品"));
    }
    right.add(close);
    right.add(reserve);
    buttons.add(right, BorderLayout.EAST);
    return buttons;
  }

  private void reserve() {
    if (!Dialogs.confirm(this, "确定以 " + item.price().toPlainString() + " 元预约“"
        + item.title() + "”吗？\n预约成功后价格将被锁定。")) {
      return;
    }
    Dialogs.attempt(this, () -> {
      Reservation r = ui.app().reservations().reserve(ui.user(), item.id(), item.version(),
          reserveRequestId);
      Dialogs.info(this, "预约成功！预约单号 " + r.number() + "。\n请等待卖家在 "
          + ReservationService.CONFIRM_WINDOW.toHours() + " 小时内确认，可在个人中心的“我的预约”查看进度。");
      dispose();
    });
  }

  private static int addField(JPanel panel, int row, String label, String value) {
    GridBagConstraints c = new GridBagConstraints();
    c.gridy = row;
    c.anchor = GridBagConstraints.WEST;
    c.insets = new Insets(4, 0, 4, 16);
    panel.add(Theme.muted(label), c);
    c.gridx = 1;
    c.weightx = 1;
    c.insets = new Insets(4, 0, 4, 0);
    panel.add(new JLabel(value), c);
    return row + 1;
  }

  private static String blankToDash(String text) {
    return text == null || text.isBlank() ? "—" : text;
  }

  /** 商品状态相关的界面判断。 */
  static final class ItemStatusHelper {

    private ItemStatusHelper() {
    }

    /** 已发布、交易中的商品可以被举报。 */
    static boolean isReportable(ItemStatus status) {
      return status == ItemStatus.PUBLISHED || status == ItemStatus.RESERVED
          || status == ItemStatus.CONFIRMED;
    }
  }
}
