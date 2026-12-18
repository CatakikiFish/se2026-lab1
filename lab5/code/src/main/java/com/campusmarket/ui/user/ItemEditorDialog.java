package com.campusmarket.ui.user;

import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.service.ItemService;
import com.campusmarket.ui.Dialogs;
import com.campusmarket.ui.Theme;
import com.campusmarket.ui.UiContext;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * 发布与编辑商品（界面 06）。新建时可以保存草稿或直接提交审核；
 * 编辑草稿时可以保存或提审；编辑已发布商品时保存后会重新进入待审核。
 */
public final class ItemEditorDialog extends JDialog {

  private static final long serialVersionUID = 1L;
  private static final String[] QUALITIES = {"全新", "九五新", "九成新", "八成新", "七成新及以下"};

  private final transient UiContext ui;
  private final transient Item editing;
  /** 本窗口内的请求编号，网络卡顿时重复点击只会生成一份商品。 */
  private final String requestId = UUID.randomUUID().toString();
  private final JTextField titleField = new JTextField();
  private final JComboBox<Category> categoryBox = new JComboBox<>(Category.values());
  private final JTextField priceField = new JTextField();
  private final JComboBox<String> qualityBox = new JComboBox<>(QUALITIES);
  private final JTextArea descriptionArea = new JTextArea(5, 30);
  private final DefaultListModel<String> images = new DefaultListModel<>();
  private boolean changed;

  private ItemEditorDialog(UiContext ui, Item editing) {
    super(ui.window(), editing == null ? "发布闲置" : "编辑商品", ModalityType.APPLICATION_MODAL);
    this.ui = ui;
    this.editing = editing;
    if (editing != null) {
      titleField.setText(editing.title());
      categoryBox.setSelectedItem(editing.category());
      priceField.setText(editing.price().toPlainString());
      qualityBox.setSelectedItem(editing.quality());
      descriptionArea.setText(editing.description());
      editing.images().forEach(images::addElement);
    } else {
      categoryBox.setSelectedIndex(-1);
      qualityBox.setSelectedItem("九成新");
    }
    setContentPane(buildContent());
    pack();
    setLocationRelativeTo(ui.window());
  }

  /** 新建商品。 */
  public static ItemEditorDialog create(UiContext ui) {
    return new ItemEditorDialog(ui, null);
  }

  /** 编辑已有商品。 */
  public static ItemEditorDialog edit(UiContext ui, Item item) {
    return new ItemEditorDialog(ui, item);
  }

  private JPanel buildContent() {
    JPanel root = new JPanel(new BorderLayout(0, 12));
    root.setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));
    root.add(Theme.title(editing == null ? "发布闲置" : "编辑商品"), BorderLayout.NORTH);

    final JPanel form = new JPanel(new GridBagLayout());
    titleField.putClientProperty("JTextField.placeholderText", "品牌型号 + 关键信息，最多 40 字");
    priceField.putClientProperty("JTextField.placeholderText", "例如 45.50，最多两位小数");
    descriptionArea.setLineWrap(true);
    descriptionArea.setWrapStyleWord(true);
    int row = 0;
    row = addRow(form, row, "标题 *", titleField);
    row = addRow(form, row, "分类 *", categoryBox);
    row = addRow(form, row, "价格（元） *", priceField);
    row = addRow(form, row, "成色", qualityBox);
    JScrollPane descScroll = new JScrollPane(descriptionArea);
    descScroll.setPreferredSize(new Dimension(380, 110));
    row = addRow(form, row, "描述", descScroll);
    addRow(form, row, "图片", buildImagePicker());
    root.add(form, BorderLayout.CENTER);
    root.add(buildFooter(), BorderLayout.SOUTH);
    return root;
  }

  private JPanel buildImagePicker() {
    JList<String> list = new JList<>(images);
    list.setVisibleRowCount(3);
    JScrollPane scroll = new JScrollPane(list);
    scroll.setPreferredSize(new Dimension(380, 70));
    JButton add = Theme.plainButton("添加图片");
    add.addActionListener(e -> chooseImages());
    JButton remove = Theme.plainButton("移除选中");
    remove.addActionListener(e -> list.getSelectedValuesList().forEach(images::removeElement));
    JPanel panel = new JPanel(new BorderLayout(0, 6));
    panel.add(scroll, BorderLayout.CENTER);
    panel.add(Theme.row(8, add, remove,
        Theme.muted("最多 " + ItemService.MAX_IMAGES + " 张，支持 jpg/png")), BorderLayout.SOUTH);
    return panel;
  }

  private JPanel buildFooter() {
    JPanel footer = new JPanel(new BorderLayout(0, 8));
    if (editing != null && editing.rejectReason() != null && !editing.rejectReason().isBlank()) {
      JLabel reject = new JLabel("<html>上次审核驳回理由：" + editing.rejectReason() + "</html>");
      reject.setForeground(Theme.DANGER);
      footer.add(reject, BorderLayout.NORTH);
    } else if (editing != null && editing.status() == ItemStatus.PUBLISHED) {
      JLabel note = new JLabel("已发布商品修改后需要重新审核，审核通过前买家看不到该商品。");
      note.setForeground(Theme.WARNING);
      footer.add(note, BorderLayout.NORTH);
    }
    JButton cancel = Theme.plainButton("取消");
    cancel.addActionListener(e -> dispose());
    JPanel buttons = Theme.row(8, cancel);
    boolean draftAllowed = editing == null || editing.status() == ItemStatus.DRAFT;
    if (draftAllowed) {
      JButton draft = Theme.plainButton("保存草稿");
      draft.addActionListener(e -> save(false));
      buttons.add(draft);
    }
    JButton submit = Theme.primaryButton(editing != null
        && editing.status() == ItemStatus.PUBLISHED ? "保存并重新提审" : "提交审核");
    submit.addActionListener(e -> save(true));
    buttons.add(submit);
    footer.add(buttons, BorderLayout.EAST);
    return footer;
  }

  private void chooseImages() {
    JFileChooser chooser = new JFileChooser();
    chooser.setMultiSelectionEnabled(true);
    chooser.setFileFilter(new FileNameExtensionFilter("图片 (jpg, png, gif)", "jpg", "jpeg",
        "png", "gif"));
    if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    for (File file : chooser.getSelectedFiles()) {
      if (images.size() >= ItemService.MAX_IMAGES) {
        Dialogs.info(this, "图片最多上传 " + ItemService.MAX_IMAGES + " 张，多余的图片未添加。");
        break;
      }
      if (!images.contains(file.getAbsolutePath())) {
        images.addElement(file.getAbsolutePath());
      }
    }
  }

  private ItemForm form() {
    List<String> paths = new ArrayList<>(Collections.list(images.elements()));
    return new ItemForm(titleField.getText(), (Category) categoryBox.getSelectedItem(),
        priceField.getText(), (String) qualityBox.getSelectedItem(), descriptionArea.getText(),
        paths);
  }

  private void save(boolean submit) {
    Dialogs.attempt(this, () -> {
      ItemService service = ui.app().items();
      if (editing == null) {
        if (submit) {
          service.publish(ui.user(), form(), requestId);
        } else {
          service.saveDraft(ui.user(), form(), requestId);
        }
      } else {
        service.update(ui.user(), editing.id(), form(), editing.version(), submit);
      }
      changed = true;
      Dialogs.info(this, submit ? "已提交审核，管理员审核通过后商品将出现在市场中。" : "草稿已保存。");
      dispose();
    });
  }

  private static int addRow(JPanel form, int row, String label, JComponent field) {
    GridBagConstraints c = new GridBagConstraints();
    c.gridy = row;
    c.anchor = GridBagConstraints.NORTHEAST;
    c.insets = new Insets(8, 0, 8, 12);
    form.add(new JLabel(label), c);
    c.gridx = 1;
    c.anchor = GridBagConstraints.WEST;
    c.fill = GridBagConstraints.HORIZONTAL;
    c.weightx = 1;
    c.insets = new Insets(6, 0, 6, 0);
    form.add(Theme.width(field, 380), c);
    return row + 1;
  }

  /**
   * 显示对话框并等待关闭。
   *
   * @return 是否保存了修改
   */
  public boolean showDialog() {
    setVisible(true);
    return changed;
  }
}
