package com.campusmarket.ui.admin;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.OperationLog;
import com.campusmarket.service.LogService;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.TablePage;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Times;
import java.time.LocalDate;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextField;

/**
 * 操作日志（界面 15）：按时间范围、操作人、操作类型、商品编号组合查询。日志只读。
 */
public class LogPanel extends TablePage<OperationLog> {

  /** 菜单名称。 */
  public static final String NAME = "操作日志";

  private static final long serialVersionUID = 1L;

  private final JTextField fromField = new JTextField();
  private final JTextField toField = new JTextField();
  private final JTextField operatorField = new JTextField();
  private final JComboBox<Object> typeBox = new JComboBox<>();
  private final JTextField itemField = new JTextField();

  /** 创建页面。 */
  public LogPanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("时间", l -> Times.fullText(l.time()), 140),
        Column.of("操作人", OperationLog::operatorName, 150),
        Column.of("操作类型", l -> l.type().label(), 80),
        Column.of("对象", l -> targetName(l.targetType()) + " #" + l.targetId(), 90),
        Column.of("商品编号", l -> l.itemId() == null ? "" : l.itemId(), 60),
        Column.of("状态变化", OperationLog::statusChange, 140),
        Column.of("原因说明", l -> l.reason() == null ? "" : l.reason(), 200)));
    typeBox.addItem("全部类型");
    for (LogType type : LogType.values()) {
      typeBox.addItem(type);
    }
    fromField.putClientProperty("JTextField.placeholderText", "起始 yyyy-MM-dd");
    toField.putClientProperty("JTextField.placeholderText", "截止 yyyy-MM-dd");
    operatorField.putClientProperty("JTextField.placeholderText", "操作人");
    itemField.putClientProperty("JTextField.placeholderText", "商品编号");
    JButton query = Theme.primaryButton("查询");
    query.addActionListener(e -> refresh());
    addFilter(Theme.width(fromField, 120));
    addFilter(Theme.width(toField, 120));
    addFilter(Theme.width(operatorField, 100));
    addFilter(typeBox);
    addFilter(Theme.width(itemField, 80));
    addFilter(query);
  }

  @Override
  protected List<OperationLog> load() {
    LogType type = typeBox.getSelectedItem() instanceof LogType t ? t : null;
    LogQuery query = new LogQuery(day(fromField.getText()), day(toField.getText()),
        operatorField.getText(), type, itemId(itemField.getText()));
    return ui.app().logs().query(ui.user(), query);
  }

  @Override
  public void refresh() {
    super.refresh();
    setFooter("共 " + model.getRowCount() + " 条（最多显示 " + LogService.QUERY_LIMIT
        + " 条，按时间倒序）。日志由系统自动记录，不能修改或删除。");
  }

  private static String targetName(String targetType) {
    return switch (targetType) {
      case "ITEM" -> "商品";
      case "RESERVATION" -> "预约";
      case "REPORT" -> "举报";
      case "USER" -> "用户";
      default -> targetType;
    };
  }

  private static LocalDate day(String text) {
    try {
      return Times.parseDay(text);
    } catch (IllegalArgumentException e) {
      throw BusinessException.validation("日期格式不正确，请按 yyyy-MM-dd 填写");
    }
  }

  private static Long itemId(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    try {
      return Long.parseLong(text.trim());
    } catch (NumberFormatException e) {
      throw BusinessException.validation("商品编号必须是数字");
    }
  }
}
