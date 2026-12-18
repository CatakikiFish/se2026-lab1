package com.campusmarket.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import javax.swing.table.AbstractTableModel;

/**
 * 通用表格模型：每一列由列名和取值函数定义，避免为每种数据单独写一个表格模型。
 *
 * @param <T> 行数据类型
 */
public class BeanTableModel<T> extends AbstractTableModel {

  private static final long serialVersionUID = 1L;

  private final transient List<Column<T>> columns;
  private transient List<T> rows = new ArrayList<>();

  /** 用列定义创建表格模型。 */
  public BeanTableModel(List<Column<T>> columns) {
    this.columns = List.copyOf(columns);
  }

  /** 替换全部数据。 */
  public void setRows(List<T> newRows) {
    rows = new ArrayList<>(newRows);
    fireTableDataChanged();
  }

  /** 返回某一行的数据。 */
  public T rowAt(int modelRow) {
    return rows.get(modelRow);
  }

  /** 返回全部数据。 */
  public List<T> rows() {
    return List.copyOf(rows);
  }

  /** 列定义。 */
  public List<Column<T>> columns() {
    return columns;
  }

  /** 按视图行号取数据，行号无效时返回空。 */
  public Optional<T> safeRowAt(int modelRow) {
    return modelRow >= 0 && modelRow < rows.size() ? Optional.of(rows.get(modelRow))
        : Optional.empty();
  }

  @Override
  public int getRowCount() {
    return rows.size();
  }

  @Override
  public int getColumnCount() {
    return columns.size();
  }

  @Override
  public String getColumnName(int column) {
    return columns.get(column).name();
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return columns.get(columnIndex).getter().apply(rows.get(rowIndex));
  }

  /**
   * 列定义。
   *
   * @param name 列名
   * @param getter 取值函数
   * @param width 首选宽度，0 表示自适应
   * @param <T> 行数据类型
   */
  public record Column<T>(String name, Function<T, Object> getter, int width) {

    /** 创建自适应宽度的列。 */
    public static <T> Column<T> of(String name, Function<T, Object> getter) {
      return new Column<>(name, getter, 0);
    }

    /** 创建指定宽度的列。 */
    public static <T> Column<T> of(String name, Function<T, Object> getter, int width) {
      return new Column<>(name, getter, width);
    }
  }
}
