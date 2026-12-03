package com.campusmarket.ui.user;

import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.UserStats;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Refreshable;
import com.campusmarket.ui.StatTile;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * 个人统计（界面 11）：作为卖家与作为买家的汇总数据。
 */
public class UserStatsPanel extends JPanel implements Refreshable {

  /** 菜单名称。 */
  public static final String NAME = "个人统计";

  private static final long serialVersionUID = 1L;

  private final transient UiContext ui;
  private final StatTile onSale = new StatTile("在售中", Theme.SUCCESS);
  private final StatTile trading = new StatTile("交易中", Theme.WARNING);
  private final StatTile sold = new StatTile("已卖出（件）", Theme.PRIMARY);
  private final StatTile soldAmount = new StatTile("累计卖出金额", Theme.PRICE);
  private final StatTile reserved = new StatTile("预约成功（次）", Theme.PRIMARY);
  private final StatTile bought = new StatTile("已完成（次）", Theme.SUCCESS);
  private final StatTile spent = new StatTile("累计消费金额", Theme.PRICE);
  private final JLabel detail = Theme.muted(" ");

  /** 创建页面。 */
  public UserStatsPanel(UiContext ui) {
    this.ui = ui;
    setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    setBackground(Theme.CARD);
    setBorder(Theme.cardBorder(20));
    add(section("作为卖家", onSale, trading, sold, soldAmount));
    add(section("作为买家", reserved, bought, spent));
    detail.setAlignmentX(LEFT_ALIGNMENT);
    detail.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0));
    add(detail);
    JLabel note = Theme.muted("说明：只有买家确认完成的交易计入成交件数和金额，已取消的预约不计入。");
    note.setAlignmentX(LEFT_ALIGNMENT);
    note.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    add(note);
  }

  private static JPanel section(String title, StatTile... tiles) {
    JPanel panel = new JPanel(new BorderLayout(0, 10));
    panel.setOpaque(false);
    panel.setAlignmentX(LEFT_ALIGNMENT);
    panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));
    panel.add(Theme.title(title), BorderLayout.NORTH);
    JPanel grid = new JPanel(new GridLayout(1, 4, 12, 0));
    grid.setOpaque(false);
    for (StatTile tile : tiles) {
      grid.add(tile);
    }
    for (int i = tiles.length; i < 4; i++) {
      JPanel empty = new JPanel();
      empty.setOpaque(false);
      grid.add(empty);
    }
    panel.add(grid, BorderLayout.CENTER);
    panel.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 140));
    return panel;
  }

  @Override
  public void refresh() {
    Dialogs.attempt(this, () -> {
      UserStats stats = ui.app().stats().userStats(ui.user());
      onSale.setValue(String.valueOf(stats.countOf(ItemStatus.PUBLISHED)));
      trading.setValue(String.valueOf(stats.countOf(ItemStatus.RESERVED)
          + stats.countOf(ItemStatus.CONFIRMED)));
      sold.setValue(String.valueOf(stats.soldCount()));
      soldAmount.setValue(Money.format(stats.soldAmount()));
      reserved.setValue(String.valueOf(stats.reservedCount()));
      bought.setValue(String.valueOf(stats.boughtCount()));
      spent.setValue(Money.format(stats.spentAmount()));
      StringBuilder text = new StringBuilder("<html>我发布的商品：");
      for (ItemStatus status : ItemStatus.values()) {
        text.append(status.label()).append(' ').append(stats.countOf(status)).append(" 件　");
      }
      detail.setText(text.append("</html>").toString());
    });
  }
}
