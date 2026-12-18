package com.campusmarket.ui.admin;

import com.campusmarket.model.Report;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.TablePage;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Times;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;

/**
 * 举报处理（界面 13）：核实举报，属实则强制下架商品并终止关联预约。
 */
public class ReportHandlePanel extends TablePage<Report> {

  /** 菜单名称。 */
  public static final String NAME = "举报处理";

  private static final long serialVersionUID = 1L;

  private final JComboBox<String> filter = new JComboBox<>(new String[] {"待处理", "全部"});

  /** 创建页面。 */
  public ReportHandlePanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("编号", Report::id, 50),
        Column.of("被举报商品", Report::itemTitle, 200),
        Column.of("商品状态", Report::itemStatus, 70),
        Column.of("举报人", Report::reporterName, 70),
        Column.of("原因", Report::reason, 80),
        Column.of("说明", r -> r.description() == null ? "" : r.description(), 200),
        Column.of("处理状态", Report::status, 90),
        Column.of("处理意见", r -> r.result() == null ? "" : r.result(), 140),
        Column.of("举报时间", r -> Times.shortText(r.createTime()), 90)));
    filter.addActionListener(e -> refresh());
    addFilter(filter);

    JButton dismiss = Theme.plainButton("举报不属实，驳回");
    dismiss.addActionListener(e -> selected().ifPresent(r -> handle(r, false)));
    JButton accept = Theme.dangerButton("举报属实，违规下架");
    accept.addActionListener(e -> selected().ifPresent(r -> handle(r, true)));
    addAction(dismiss);
    addAction(accept);
  }

  private void handle(Report report, boolean accept) {
    if (report.status() != ReportStatus.PENDING) {
      Dialogs.info(this, "该举报已处理：" + report.status().label());
      return;
    }
    String hint = accept
        ? "将强制下架“" + report.itemTitle() + "”，如果该商品正在交易，关联预约会被同时终止。请填写处理意见（必填）。"
        : "驳回对“" + report.itemTitle() + "”的举报，请填写处理意见（必填）。";
    Dialogs.askText(this, accept ? "违规下架" : "驳回举报", hint, true).ifPresent(opinion -> {
      Dialogs.attempt(this, () -> {
        ui.app().reports().handle(ui.user(), report.id(), accept, opinion);
        Dialogs.info(this, accept ? "商品已违规下架。" : "举报已驳回。");
      });
      refresh();
    });
  }

  @Override
  protected List<Report> load() {
    return filter.getSelectedIndex() == 0 ? ui.app().reports().listPending(ui.user())
        : ui.app().reports().listAll(ui.user());
  }
}
