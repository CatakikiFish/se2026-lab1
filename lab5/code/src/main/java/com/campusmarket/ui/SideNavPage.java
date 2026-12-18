package com.campusmarket.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

/**
 * 左侧分组菜单 + 右侧内容区的页面框架，用于“个人中心”和“管理后台”。
 */
public class SideNavPage extends JPanel implements Refreshable {

  private static final long serialVersionUID = 1L;

  private final CardLayout cards = new CardLayout();
  private final JPanel content = new JPanel(cards);
  private final JPanel menu = new JPanel();
  private final ButtonGroup group = new ButtonGroup();
  private final Map<String, JComponent> pages = new LinkedHashMap<>();
  private final Map<String, JToggleButton> buttons = new LinkedHashMap<>();
  private final List<String> order = new ArrayList<>();
  private String current;

  /** 创建空页面，之后用 {@link #addGroup(String)} 和 {@link #addPage} 添加菜单。 */
  public SideNavPage() {
    super(new BorderLayout(16, 0));
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
    menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
    menu.setBackground(Theme.CARD);
    menu.setBorder(Theme.cardBorder(12));
    JPanel menuHolder = new JPanel(new BorderLayout());
    menuHolder.setOpaque(false);
    menuHolder.add(menu, BorderLayout.NORTH);
    menuHolder.setPreferredSize(new Dimension(190, 10));
    content.setOpaque(false);
    add(menuHolder, BorderLayout.WEST);
    add(content, BorderLayout.CENTER);
  }

  /** 添加菜单分组标题。 */
  public void addGroup(String title) {
    JLabel label = Theme.muted(title);
    label.setFont(Theme.font(Font.PLAIN, 12f));
    label.setBorder(BorderFactory.createEmptyBorder(menu.getComponentCount() == 0 ? 0 : 12, 8,
        4, 0));
    label.setAlignmentX(Component.LEFT_ALIGNMENT);
    menu.add(label);
  }

  /** 添加一个菜单项及其页面。 */
  public void addPage(String name, JComponent page) {
    JToggleButton button = new JToggleButton(name);
    button.setHorizontalAlignment(SwingConstants.LEFT);
    button.setAlignmentX(Component.LEFT_ALIGNMENT);
    button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
    button.putClientProperty("FlatLaf.style", "arc: 6; borderWidth: 0; focusWidth: 0;"
        + " selectedBackground: #ECF5FF; selectedForeground: #409EFF; background: #FFFFFF");
    button.addActionListener(e -> show(name));
    group.add(button);
    menu.add(button);
    menu.add(Box.createVerticalStrut(2));
    content.add(page, name);
    pages.put(name, page);
    buttons.put(name, button);
    order.add(name);
    if (current == null) {
      current = name;
      button.setSelected(true);
    }
  }

  /** 切换到指定菜单项。 */
  public void show(String name) {
    if (!pages.containsKey(name)) {
      return;
    }
    current = name;
    buttons.get(name).setSelected(true);
    cards.show(content, name);
    refresh();
  }

  /** 菜单项名称，按添加顺序。 */
  public List<String> pageNames() {
    return List.copyOf(order);
  }

  @Override
  public void refresh() {
    if (current != null && pages.get(current) instanceof Refreshable page) {
      page.refresh();
    }
  }
}
