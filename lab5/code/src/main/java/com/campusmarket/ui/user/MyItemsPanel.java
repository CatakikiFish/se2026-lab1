package com.campusmarket.ui.user;

import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.TablePage;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JComboBox;

/**
 * 我发布的商品（界面 07）：编辑、提交审核、下架。
 */
public class MyItemsPanel extends TablePage<Item> {

  /** 菜单名称。 */
  public static final String NAME = "我发布的商品";

  private static final long serialVersionUID = 1L;
  private static final String[] FILTERS = {"全部", "草稿", "待审核", "已发布", "交易中", "已结束"};

  private final JComboBox<String> filter = new JComboBox<>(FILTERS);

  /** 创建页面。 */
  public MyItemsPanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("编号", Item::id, 50),
        Column.of("标题", Item::title, 240),
        Column.of("分类", i -> i.category().label(), 70),
        Column.of("价格", i -> Money.format(i.price()), 80),
        Column.of("状态", Item::status, 70),
        Column.of("备注", MyItemsPanel::note, 220),
        Column.of("更新时间", i -> Times.shortText(i.updatedAt()), 90)));
    filter.addActionListener(e -> refresh());
    addFilter(Theme.muted("状态"));
    addFilter(filter);

    JButton detail = Theme.plainButton("查看详情");
    detail.addActionListener(e -> selected().ifPresent(
        item -> new ItemDetailDialog(ui, item).setVisible(true)));
    JButton edit = Theme.plainButton("编辑");
    edit.addActionListener(e -> selected().ifPresent(this::edit));
    JButton submit = Theme.primaryButton("提交审核");
    submit.addActionListener(e -> act(item -> {
      ui.app().items().submitDraft(ui.user(), item.id(), item.version());
      Dialogs.info(this, "已提交审核。");
    }));
    JButton off = Theme.dangerButton("下架");
    off.addActionListener(e -> selected().ifPresent(this::offShelf));
    addAction(detail);
    addAction(edit);
    addAction(off);
    addAction(submit);
  }

  private void edit(Item item) {
    if (ItemEditorDialog.edit(ui, item).showDialog()) {
      refresh();
    }
  }

  private void offShelf(Item item) {
    if (Dialogs.confirm(this, "确定下架“" + item.title() + "”吗？下架后不能恢复。")) {
      Dialogs.attempt(this, () -> {
        ui.app().items().offShelf(ui.user(), item.id(), item.version());
        Dialogs.info(this, "商品已下架。");
      });
      refresh();
    }
  }

  @Override
  protected List<Item> load() {
    Set<ItemStatus> wanted = switch (filter.getSelectedIndex()) {
      case 1 -> EnumSet.of(ItemStatus.DRAFT);
      case 2 -> EnumSet.of(ItemStatus.PENDING);
      case 3 -> EnumSet.of(ItemStatus.PUBLISHED);
      case 4 -> EnumSet.of(ItemStatus.RESERVED, ItemStatus.CONFIRMED);
      case 5 -> EnumSet.of(ItemStatus.COMPLETED, ItemStatus.OFF_SHELF);
      default -> EnumSet.allOf(ItemStatus.class);
    };
    return ui.app().items().listMine(ui.user()).stream()
        .filter(i -> wanted.contains(i.status())).toList();
  }

  private static String note(Item item) {
    return switch (item.status()) {
      case DRAFT -> item.rejectReason() == null ? "未提交" : "驳回：" + item.rejectReason();
      case PENDING -> "等待管理员审核";
      case RESERVED -> "有买家预约，请到“收到的预约”处理";
      case CONFIRMED -> "已确认，待线下交付";
      case OFF_SHELF -> item.offReason() == null ? "" : item.offReason();
      default -> "";
    };
  }
}
