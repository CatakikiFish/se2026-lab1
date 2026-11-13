package com.campusmarket.ui.admin;

import com.campusmarket.model.Item;
import com.campusmarket.ui.BeanTableModel.Column;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.TablePage;
import com.campusmarket.ui.Tables;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 商品审核（界面 12）：管理员对待审核商品执行通过或驳回。
 */
public class ReviewPanel extends TablePage<Item> {

  /** 菜单名称。 */
  public static final String NAME = "商品审核";

  private static final long serialVersionUID = 1L;

  private final JTextArea preview = new JTextArea();

  /** 创建页面。 */
  public ReviewPanel(UiContext ui) {
    super(ui, NAME, List.of(
        Column.of("编号", Item::id, 50),
        Column.of("标题", Item::title, 220),
        Column.of("分类", i -> i.category().label(), 70),
        Column.of("价格", i -> Money.format(i.price()), 80),
        Column.of("卖家", Item::sellerName, 70),
        Column.of("提交时间", i -> Times.shortText(i.updatedAt()), 90)));
    preview.setEditable(false);
    preview.setLineWrap(true);
    preview.setWrapStyleWord(true);
    preview.setBackground(Theme.BACKGROUND);
    preview.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
    preview.setText("在左侧选择一件商品查看详细信息。");
    JScrollPane scroll = new JScrollPane(preview);
    scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
    JPanel side = new JPanel(new BorderLayout(0, 8));
    side.setOpaque(false);
    side.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
    side.setPreferredSize(new Dimension(300, 10));
    side.add(Theme.muted("商品详情"), BorderLayout.NORTH);
    side.add(scroll, BorderLayout.CENTER);
    add(side, BorderLayout.EAST);
    table.getSelectionModel().addListSelectionListener(e -> showPreview());

    JButton reject = Theme.dangerButton("驳回");
    reject.addActionListener(e -> selected().ifPresent(this::reject));
    JButton pass = Theme.primaryButton("审核通过");
    pass.addActionListener(e -> act(item -> {
      ui.app().items().review(ui.user(), item.id(), true, "", item.version());
      Dialogs.info(this, "“" + item.title() + "”已审核通过，买家现在可以看到该商品。");
    }));
    addAction(reject);
    addAction(pass);
  }

  private void showPreview() {
    Tables.selected(table, model).ifPresent(item -> {
      preview.setText("标题：" + item.title()
          + "\n分类：" + item.category().label()
          + "\n价格：" + Money.format(item.price())
          + "\n成色：" + (item.quality() == null ? "—" : item.quality())
          + "\n卖家：" + item.sellerName()
          + "\n图片：" + item.images().size() + " 张"
          + "\n\n描述：\n" + (item.description() == null ? "—" : item.description()));
      preview.setCaretPosition(0);
    });
  }

  private void reject(Item item) {
    Dialogs.askText(this, "驳回商品", "驳回“" + item.title() + "”，请填写驳回理由（必填），"
        + "商品将退回草稿，卖家可按理由修改后重新提交。", true).ifPresent(reason -> {
          Dialogs.attempt(this, () -> {
            ui.app().items().review(ui.user(), item.id(), false, reason, item.version());
            Dialogs.info(this, "已驳回，商品退回草稿状态。");
          });
          refresh();
        });
  }

  @Override
  protected List<Item> load() {
    return ui.app().items().listPending(ui.user());
  }

  @Override
  public void refresh() {
    super.refresh();
    preview.setText("在左侧选择一件商品查看详细信息。");
  }
}
