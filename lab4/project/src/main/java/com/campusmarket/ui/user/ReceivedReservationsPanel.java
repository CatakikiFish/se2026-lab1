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
 * 收到的预约（界面 08）与终止交易（界面 09）：卖家确认、拒绝预约，终止已确认交易。
 */
public class ReceivedReservationsPanel extends TablePage<Reservation> {

  /** 菜单名称。 */
  public static final String NAME = "收到的预约";

  private static final long serialVersionUID = 1L;

  private final JComboBox<String> filter = new JComboBox<>(new String[] {"进行中", "已结束", "全部"});

  /** 创建页面。 */
  public ReceivedReservationsPanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("预约单号", Reservation::number, 120),
        Column.of("商品", Reservation::itemTitle, 220),
        Column.of("买家", Reservation::buyerName, 70),
        Column.of("锁定价格", r -> Money.format(r.price()), 80),
        Column.of("状态", Reservation::status, 90),
        Column.of("说明", r -> describe(r, LocalDateTime.now(ui.app().clock())), 200),
        Column.of("发起时间", r -> Times.shortText(r.createTime()), 90)));
    filter.addActionListener(e -> refresh());
    addFilter(filter);

    JButton contact = Theme.plainButton("查看买家联系方式");
    contact.addActionListener(e -> act(r -> Dialogs.info(this, "买家 " + r.buyerName()
        + " 的联系方式：" + ui.app().reservations().counterpartContact(ui.user(), r.id()))));
    JButton terminate = Theme.dangerButton("终止交易");
    terminate.addActionListener(e -> selected().ifPresent(this::terminate));
    JButton reject = Theme.plainButton("拒绝预约");
    reject.addActionListener(e -> selected().ifPresent(this::reject));
    JButton confirm = Theme.primaryButton("确认预约");
    confirm.addActionListener(e -> act(r -> {
      ui.app().reservations().confirm(ui.user(), r.id());
      String buyerContact = ui.app().reservations().counterpartContact(ui.user(), r.id());
      Dialogs.info(this, "已确认预约，请与买家约定校内交接时间和地点。\n买家联系方式：" + buyerContact);
    }));
    addAction(contact);
    addAction(terminate);
    addAction(reject);
    addAction(confirm);
  }

  private void reject(Reservation r) {
    Dialogs.askText(this, "拒绝预约", "拒绝 " + r.buyerName() + " 对“" + r.itemTitle()
        + "”的预约，请填写理由（必填），买家可以看到该理由。", true).ifPresent(reason -> {
          Dialogs.attempt(this, () -> {
            ui.app().reservations().reject(ui.user(), r.id(), reason);
            Dialogs.info(this, "已拒绝预约，商品已恢复为已发布。");
          });
          refresh();
        });
  }

  private void terminate(Reservation r) {
    Dialogs.askText(this, "终止交易", "线下验货未谈妥时可以终止已确认的交易。请填写终止原因（必填），"
        + "终止后商品将重新上架，其他买家可以预约。", true).ifPresent(reason -> {
          Dialogs.attempt(this, () -> {
            ui.app().reservations().terminate(ui.user(), r.id(), reason);
            Dialogs.info(this, "交易已终止，商品已重新上架。");
          });
          refresh();
        });
  }

  @Override
  protected List<Reservation> load() {
    int mode = filter.getSelectedIndex();
    return ui.app().reservations().listAsSeller(ui.user()).stream()
        .filter(r -> mode == 2 || (mode == 0) == r.status().isActive()).toList();
  }

  static String describe(Reservation r, LocalDateTime now) {
    return switch (r.status()) {
      case WAITING -> "待你确认，" + Times.remaining(now, r.expireTime());
      case CONFIRMED -> "已确认，待线下交付";
      case COMPLETED -> "成交 " + Money.format(r.price());
      default -> r.cancelType() == null ? "已取消"
          : r.cancelType().label() + (r.reason() == null ? "" : "：" + r.reason());
    };
  }
}
