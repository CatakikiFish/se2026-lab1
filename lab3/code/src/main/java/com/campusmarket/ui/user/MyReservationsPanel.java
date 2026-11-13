package com.campusmarket.ui.user;

import com.campusmarket.model.Reservation;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.TablePage;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.time.LocalDateTime;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;

/**
 * 我的预约（界面 10）：买家取消预约、确认交易完成、查看卖家联系方式。
 */
public class MyReservationsPanel extends TablePage<Reservation> {

  /** 菜单名称。 */
  public static final String NAME = "我的预约";

  private static final long serialVersionUID = 1L;

  private final JComboBox<String> filter = new JComboBox<>(new String[] {"进行中", "已结束", "全部"});

  /** 创建页面。 */
  public MyReservationsPanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("预约单号", Reservation::number, 120),
        Column.of("商品", Reservation::itemTitle, 220),
        Column.of("卖家", Reservation::sellerName, 70),
        Column.of("锁定价格", r -> Money.format(r.price()), 80),
        Column.of("状态", Reservation::status, 90),
        Column.of("说明", r -> describe(r, LocalDateTime.now(ui.app().clock())), 200),
        Column.of("发起时间", r -> Times.shortText(r.createTime()), 90)));
    filter.addActionListener(e -> refresh());
    addFilter(filter);

    JButton contact = Theme.plainButton("查看卖家联系方式");
    contact.addActionListener(e -> act(r -> Dialogs.info(this, "卖家 " + r.sellerName()
        + " 的联系方式：" + ui.app().reservations().counterpartContact(ui.user(), r.id()))));
    JButton cancel = Theme.dangerButton("取消预约");
    cancel.addActionListener(e -> selected().ifPresent(this::cancel));
    JButton complete = Theme.primaryButton("确认交易完成");
    complete.addActionListener(e -> selected().ifPresent(this::complete));
    addAction(contact);
    addAction(cancel);
    addAction(complete);
  }

  private void cancel(Reservation r) {
    if (Dialogs.confirm(this, "确定取消对“" + r.itemTitle() + "”的预约吗？")) {
      Dialogs.attempt(this, () -> {
        ui.app().reservations().cancel(ui.user(), r.id());
        Dialogs.info(this, "预约已取消。");
      });
      refresh();
    }
  }

  private void complete(Reservation r) {
    if (Dialogs.confirm(this, "请确认已当面验货并完成付款。\n确认后交易将以 "
        + Money.format(r.price()) + " 成交，且不可撤销。")) {
      Dialogs.attempt(this, () -> {
        ui.app().reservations().complete(ui.user(), r.id());
        Dialogs.info(this, "交易已完成，感谢使用校园二手！");
      });
      refresh();
    }
  }

  @Override
  protected List<Reservation> load() {
    int mode = filter.getSelectedIndex();
    return ui.app().reservations().listAsBuyer(ui.user()).stream()
        .filter(r -> mode == 2 || (mode == 0) == r.status().isActive()).toList();
  }

  private static String describe(Reservation r, LocalDateTime now) {
    return switch (r.status()) {
      case WAITING -> "等待卖家确认，" + Times.remaining(now, r.expireTime());
      case CONFIRMED -> "卖家已确认，可查看联系方式";
      default -> ReceivedReservationsPanel.describe(r, now);
    };
  }
}
