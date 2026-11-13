package com.campusmarket.ui;

import java.awt.BorderLayout;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;

/**
 * “标题 + 筛选 + 表格 + 操作按钮”形式页面的公共骨架。
 *
 * @param <T> 表格行数据类型
 */
public abstract class TablePage<T> extends JPanel implements Refreshable {

  private static final long serialVersionUID = 1L;

  /** 界面上下文。 */
  protected final transient UiContext ui;
  /** 表格模型。 */
  protected final BeanTableModel<T> model;
  /** 表格。 */
  protected final JTable table;
  private final JPanel filters = Theme.row(8);
  private final JPanel actions = Theme.row(8);
  private final JLabel footer = Theme.muted(" ");

  /**
   * 创建页面骨架。
   *
   * @param ui 界面上下文
   * @param title 页面标题
   * @param columns 表格列
   */
  protected TablePage(UiContext ui, String title, List<BeanTableModel.Column<T>> columns) {
    super(new BorderLayout(0, 12));
    this.ui = ui;
    this.model = new BeanTableModel<>(columns);
    this.table = Tables.create(model);
    setBackground(Theme.CARD);
    setBorder(Theme.cardBorder(20));

    JPanel head = new JPanel(new BorderLayout());
    head.setOpaque(false);
    head.add(Theme.title(title), BorderLayout.WEST);
    head.add(filters, BorderLayout.EAST);
    add(head, BorderLayout.NORTH);
    add(Tables.scroll(table), BorderLayout.CENTER);

    JPanel bottom = new JPanel(new BorderLayout());
    bottom.setOpaque(false);
    bottom.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
    bottom.add(footer, BorderLayout.WEST);
    bottom.add(actions, BorderLayout.EAST);
    add(bottom, BorderLayout.SOUTH);
  }

  /** 在标题右侧添加筛选控件。 */
  protected void addFilter(JComponent component) {
    filters.add(component);
  }

  /** 在表格下方添加操作按钮。 */
  protected void addAction(JButton button) {
    actions.add(button);
  }

  /** 设置表格左下角的说明文字。 */
  protected void setFooter(String text) {
    footer.setText(text == null || text.isEmpty() ? " " : text);
  }

  /** 加载表格数据。 */
  protected abstract List<T> load();

  @Override
  public void refresh() {
    Dialogs.attempt(this, () -> {
      List<T> rows = load();
      model.setRows(rows);
      setFooter("共 " + rows.size() + " 条");
    });
  }

  /** 当前选中行；未选中时提示用户。 */
  protected Optional<T> selected() {
    Optional<T> row = Tables.selected(table, model);
    if (row.isEmpty()) {
      Dialogs.info(this, "请先在表格中选择一行。");
    }
    return row;
  }

  /** 对选中行执行操作，成功后刷新表格。 */
  protected void act(Consumer<T> action) {
    selected().ifPresent(row -> {
      Dialogs.attempt(this, () -> action.accept(row));
      refresh();
    });
  }
}
