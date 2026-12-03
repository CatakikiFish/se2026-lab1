package com.campusmarket.ui.admin;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.Category;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.PlatformStats;
import com.campusmarket.ui.BeanTableModel;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Refreshable;
import com.campusmarket.ui.StatTile;
import com.campusmarket.ui.Tables;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;

/**
 * 平台统计（界面 14）：按分类、状态、时间范围汇总商品数与成交情况。
 */
public class PlatformStatsPanel extends JPanel implements Refreshable {

  /** 菜单名称。 */
  public static final String NAME = "平台统计";

  private static final long serialVersionUID = 1L;
  private static final String ALL = "全部";

  private final transient UiContext ui;
  private final JComboBox<Object> categoryBox = new JComboBox<>();
  private final JComboBox<Object> statusBox = new JComboBox<>();
  private final JTextField fromField = new JTextField();
  private final JTextField toField = new JTextField();
  private final StatTile totalItems = new StatTile("商品总数", Theme.PRIMARY);
  private final StatTile completedCount = new StatTile("成交件数", Theme.SUCCESS);
  private final StatTile completedAmount = new StatTile("累计成交金额", Theme.PRICE);
  private final StatTile active = new StatTile("进行中的预约", Theme.WARNING);
  private final BeanTableModel<PlatformStats.CategoryRow> model = new BeanTableModel<>(List.of(
      Column.of("分类", r -> r.category().label()),
      Column.of("商品数", PlatformStats.CategoryRow::itemCount),
      Column.of("成交件数", PlatformStats.CategoryRow::completedCount),
      Column.of("成交金额", r -> Money.format(r.completedAmount()))));
  private final BarChart chart = new BarChart("商品数", "成交件数");

  /** 创建页面。 */
  public PlatformStatsPanel(UiContext ui) {
    super(new BorderLayout(0, 16));
    this.ui = ui;
    setBackground(Theme.CARD);
    setBorder(Theme.cardBorder(20));

    categoryBox.addItem(ALL);
    for (Category c : Category.values()) {
      categoryBox.addItem(c);
    }
    statusBox.addItem(ALL);
    for (ItemStatus s : ItemStatus.values()) {
      statusBox.addItem(s);
    }
    fromField.putClientProperty("JTextField.placeholderText", "yyyy-MM-dd");
    toField.putClientProperty("JTextField.placeholderText", "yyyy-MM-dd");
    JButton query = Theme.primaryButton("统计");
    query.addActionListener(e -> refresh());
    JButton reset = Theme.linkButton("重置");
    reset.addActionListener(e -> {
      categoryBox.setSelectedIndex(0);
      statusBox.setSelectedIndex(0);
      fromField.setText("");
      toField.setText("");
      refresh();
    });
    JPanel head = new JPanel(new BorderLayout(0, 12));
    head.setOpaque(false);
    head.add(Theme.title(NAME), BorderLayout.NORTH);
    head.add(Theme.row(8, Theme.muted("分类"), categoryBox, Theme.muted("商品状态"), statusBox,
        Theme.muted("日期"), Theme.width(fromField, 110), Theme.muted("至"),
        Theme.width(toField, 110), query, reset), BorderLayout.CENTER);
    JPanel tiles = new JPanel(new GridLayout(1, 4, 12, 0));
    tiles.setOpaque(false);
    tiles.add(totalItems);
    tiles.add(completedCount);
    tiles.add(completedAmount);
    tiles.add(active);
    head.add(tiles, BorderLayout.SOUTH);
    add(head, BorderLayout.NORTH);

    JTable table = Tables.create(model);
    JPanel body = new JPanel(new GridLayout(1, 2, 16, 0));
    body.setOpaque(false);
    body.add(Tables.scroll(table));
    body.add(chart);
    add(body, BorderLayout.CENTER);
    add(Theme.muted("说明：商品数按创建日期统计；成交件数与金额只统计买家确认完成的交易，按成交日期统计。"),
        BorderLayout.SOUTH);
  }

  @Override
  public void refresh() {
    Dialogs.attempt(this, () -> {
      LocalDate from = parseDay(fromField.getText());
      LocalDate to = parseDay(toField.getText());
      Category category = categoryBox.getSelectedItem() instanceof Category c ? c : null;
      ItemStatus status = statusBox.getSelectedItem() instanceof ItemStatus s ? s : null;
      PlatformStats stats = ui.app().stats().platformStats(ui.user(), category, status, from, to);
      totalItems.setValue(String.valueOf(stats.totalItems()));
      completedCount.setValue(String.valueOf(stats.completedCount()));
      completedAmount.setValue(Money.format(stats.completedAmount()));
      active.setValue(String.valueOf(stats.activeReservations()));
      model.setRows(stats.rows());
      chart.setBars(stats.rows().stream().map(r -> new BarChart.Bar(r.category().label(),
          r.itemCount(), r.completedCount())).toList());
    });
  }

  private static LocalDate parseDay(String text) {
    try {
      return Times.parseDay(text);
    } catch (IllegalArgumentException e) {
      throw BusinessException.validation("日期格式不正确，请按 yyyy-MM-dd 填写，例如 2026-11-01");
    }
  }
}
