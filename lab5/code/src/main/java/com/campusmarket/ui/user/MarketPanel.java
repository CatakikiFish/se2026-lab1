package com.campusmarket.ui.user;

import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.PageResult;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Refreshable;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.EnumSet;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

/**
 * 商品市场（界面 03）：关键词、分类、价格区间、状态组合查询，卡片分页展示。
 */
public class MarketPanel extends JPanel implements Refreshable {

  private static final long serialVersionUID = 1L;
  private static final String CHIP_STYLE = "arc: 999; borderWidth: 0; focusWidth: 0;"
      + " background: #F2F3F5; selectedBackground: #409EFF; selectedForeground: #FFFFFF";

  private final transient UiContext ui;
  private final JTextField keywordField = new JTextField();
  private final JTextField minField = new JTextField();
  private final JTextField maxField = new JTextField();
  private final JCheckBox onSale = new JCheckBox("在售", true);
  private final JCheckBox reserved = new JCheckBox("已被预约");
  private final JCheckBox completed = new JCheckBox("已成交");
  private final JComboBox<ItemQuery.Sort> sortBox = new JComboBox<>(ItemQuery.Sort.values());
  private final ButtonGroup categoryGroup = new ButtonGroup();
  private final JToggleButton allCategories = chip("全部");
  private final JPanel grid = new JPanel(new GridLayout(0, 4, 16, 16));
  private final JLabel summary = new JLabel();
  private final JLabel pageLabel = new JLabel();
  private final JButton prev = Theme.plainButton("‹ 上一页");
  private final JButton next = Theme.plainButton("下一页 ›");
  private transient Category category;
  private transient ItemQuery current = ItemQuery.defaults();
  private transient PageResult<Item> result;

  /** 创建商品市场页面。 */
  public MarketPanel(UiContext ui) {
    super(new BorderLayout(0, 16));
    this.ui = ui;
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
    add(buildFilters(), BorderLayout.NORTH);
    add(buildResults(), BorderLayout.CENTER);
  }

  private JPanel buildFilters() {
    JPanel card = Theme.card();
    card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

    keywordField.putClientProperty("JTextField.placeholderText",
        "搜索商品标题或描述，例如“计算器”“考研”");
    keywordField.addActionListener(e -> search(1));
    JButton searchButton = Theme.primaryButton("搜索");
    searchButton.addActionListener(e -> search(1));
    JPanel searchRow = new JPanel(new BorderLayout(12, 0));
    searchRow.setOpaque(false);
    searchRow.add(keywordField, BorderLayout.CENTER);
    searchRow.add(Theme.width(searchButton, 100), BorderLayout.EAST);
    card.add(searchRow);

    JPanel categoryRow = Theme.row(8, label("分类"));
    categoryRow.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
    allCategories.setSelected(true);
    allCategories.addActionListener(e -> selectCategory(null));
    categoryGroup.add(allCategories);
    categoryRow.add(allCategories);
    for (Category c : Category.values()) {
      JToggleButton button = chip(c.label());
      button.addActionListener(e -> selectCategory(c));
      categoryGroup.add(button);
      categoryRow.add(button);
    }
    card.add(categoryRow);

    minField.putClientProperty("JTextField.placeholderText", "¥ 最低价");
    maxField.putClientProperty("JTextField.placeholderText", "¥ 最高价");
    JButton clear = Theme.linkButton("清空条件");
    clear.addActionListener(e -> clearFilters());
    sortBox.addActionListener(e -> search(1));
    JPanel priceRow = Theme.row(8, label("价格"), Theme.width(minField, 110), new JLabel("—"),
        Theme.width(maxField, 110), spacer(), label("状态"), onSale, reserved, completed,
        spacer(), label("排序"), sortBox, clear);
    priceRow.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
    card.add(priceRow);
    return card;
  }

  private JPanel buildResults() {
    JPanel panel = new JPanel(new BorderLayout(0, 12));
    panel.setOpaque(false);
    summary.setFont(Theme.font(Font.PLAIN, 14f));
    panel.add(summary, BorderLayout.NORTH);

    grid.setOpaque(false);
    JPanel gridHolder = new JPanel(new BorderLayout());
    gridHolder.setOpaque(false);
    gridHolder.add(grid, BorderLayout.NORTH);
    JScrollPane scroll = new JScrollPane(gridHolder);
    scroll.setBorder(null);
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    scroll.getVerticalScrollBar().setUnitIncrement(24);
    panel.add(scroll, BorderLayout.CENTER);

    prev.addActionListener(e -> search(current.page() - 1));
    next.addActionListener(e -> search(current.page() + 1));
    JPanel pager = new JPanel(new BorderLayout());
    pager.setOpaque(false);
    pager.add(Theme.row(8, prev, pageLabel, next), BorderLayout.EAST);
    panel.add(pager, BorderLayout.SOUTH);
    return panel;
  }

  private void selectCategory(Category selected) {
    category = selected;
    search(1);
  }

  private void clearFilters() {
    keywordField.setText("");
    minField.setText("");
    maxField.setText("");
    onSale.setSelected(true);
    reserved.setSelected(false);
    completed.setSelected(false);
    allCategories.setSelected(true);
    category = null;
    sortBox.setSelectedItem(ItemQuery.Sort.NEWEST);
    search(1);
  }

  /** 按当前条件查询指定页。 */
  void search(int page) {
    Dialogs.attempt(this, () -> {
      Set<ItemStatus> statuses = EnumSet.noneOf(ItemStatus.class);
      if (onSale.isSelected()) {
        statuses.add(ItemStatus.PUBLISHED);
      }
      if (reserved.isSelected()) {
        statuses.add(ItemStatus.RESERVED);
        statuses.add(ItemStatus.CONFIRMED);
      }
      if (completed.isSelected()) {
        statuses.add(ItemStatus.COMPLETED);
      }
      ItemQuery query = new ItemQuery(keywordField.getText(), category,
          Money.parseBound(minField.getText()), Money.parseBound(maxField.getText()), statuses,
          (ItemQuery.Sort) sortBox.getSelectedItem(), page, ItemQuery.DEFAULT_SIZE);
      result = ui.app().items().search(query);
      current = query;
      render();
    });
  }

  private void render() {
    grid.removeAll();
    summary.setText("<html>共 <b>" + result.total() + "</b> 件符合条件的商品</html>");
    if (result.rows().isEmpty()) {
      JLabel empty = Theme.muted("没有找到符合条件的商品，换个关键词或放宽筛选条件试试吧");
      empty.setHorizontalAlignment(SwingConstants.CENTER);
      empty.setBorder(BorderFactory.createEmptyBorder(60, 0, 60, 0));
      grid.add(empty);
    }
    for (Item item : result.rows()) {
      grid.add(new ItemCard(item, () -> openDetail(item.id())));
    }
    pageLabel.setText("第 " + result.page() + " / " + result.totalPages() + " 页");
    prev.setEnabled(result.page() > 1);
    next.setEnabled(result.page() < result.totalPages());
    grid.revalidate();
    grid.repaint();
  }

  private void openDetail(long itemId) {
    Dialogs.attempt(this, () -> {
      Item latest = ui.app().items().get(itemId);
      new ItemDetailDialog(ui, latest).setVisible(true);
      search(current.page());
    });
  }

  @Override
  public void refresh() {
    search(current.page());
  }

  private static JToggleButton chip(String text) {
    JToggleButton button = new JToggleButton(text);
    button.putClientProperty("FlatLaf.style", CHIP_STYLE);
    return button;
  }

  private static JLabel label(String text) {
    JLabel label = Theme.muted(text);
    label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
    return label;
  }

  private static JLabel spacer() {
    JLabel label = new JLabel();
    label.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
    return label;
  }
}
