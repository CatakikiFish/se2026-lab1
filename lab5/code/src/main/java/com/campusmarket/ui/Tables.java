package com.campusmarket.ui;

import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.model.ReservationStatus;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;

/**
 * 表格创建与选中行读取的工具方法。
 */
public final class Tables {

  private Tables() {
  }

  /** 按统一风格创建表格。 */
  public static <T> JTable create(BeanTableModel<T> model) {
    JTable table = new JTable(model);
    table.setRowHeight(34);
    table.setShowVerticalLines(false);
    table.setGridColor(Theme.BORDER);
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    table.setFillsViewportHeight(true);
    table.setAutoCreateRowSorter(true);
    table.getTableHeader().setReorderingAllowed(false);
    table.getTableHeader().setFont(Theme.font(Font.BOLD, 13f));
    table.setDefaultRenderer(Object.class, new StatusAwareRenderer());
    for (int i = 0; i < model.getColumnCount(); i++) {
      int width = model.columns().get(i).width();
      if (width > 0) {
        TableColumn column = table.getColumnModel().getColumn(i);
        column.setPreferredWidth(width);
      }
    }
    return table;
  }

  /** 把表格包进无边框的滚动面板。 */
  public static JScrollPane scroll(JTable table) {
    JScrollPane scroll = new JScrollPane(table);
    scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
    return scroll;
  }

  /** 读取当前选中的行数据。 */
  public static <T> Optional<T> selected(JTable table, BeanTableModel<T> model) {
    int viewRow = table.getSelectedRow();
    if (viewRow < 0) {
      return Optional.empty();
    }
    return model.safeRowAt(table.convertRowIndexToModel(viewRow));
  }

  /** 状态列按颜色显示，其余列正常显示。 */
  private static final class StatusAwareRenderer extends DefaultTableCellRenderer {

    private static final long serialVersionUID = 1L;

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value,
        boolean isSelected, boolean hasFocus, int row, int column) {
      JLabel label = (JLabel) super.getTableCellRendererComponent(table, value, isSelected,
          hasFocus, row, column);
      label.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
      label.setFont(table.getFont());
      Color color = null;
      if (value instanceof ItemStatus s) {
        color = Theme.colorOf(s);
      } else if (value instanceof ReservationStatus s) {
        color = Theme.colorOf(s);
      } else if (value instanceof ReportStatus s) {
        color = Theme.colorOf(s);
      }
      if (!isSelected) {
        label.setForeground(color == null ? Theme.TEXT : color);
      }
      if (color != null) {
        label.setFont(table.getFont().deriveFont(Font.BOLD));
      }
      return label;
    }
  }
}
