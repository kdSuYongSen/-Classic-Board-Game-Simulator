package com.example.gosim.ui;

import javax.swing.*;
import java.awt.*;

import static com.example.gosim.i18n.I18n.t;

/**
 * F1 帮助窗口：分类介绍各游戏走法/规则与界面各组件的作用。
 * 以标签页组织：总览 / 棋类 / 扑克 / 军棋 / 跳棋 / 界面与快捷键。
 * <p>正文全部来自 help.* 资源键（四种语言各一份），代码里不再保留任何语言串。</p>
 */
public final class HelpDialog extends JDialog {

    /** 标签顺序即资源键顺序：help.tab.X 与正文 help.X 一一对应。 */
    private static final String[] TAB_KEYS = {
            "help.tab.overview", "help.tab.board", "help.tab.poker", "help.tab.junqi",
            "help.tab.checkers", "help.tab.flight", "help.tab.mahjong", "help.tab.ui"
    };

    public HelpDialog(Frame owner) {
        super(owner, t("help.title"), true);
        // 适配小屏，避免帮助窗口超出桌面导致关闭按钮不可见
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(880, usable.width - 60), Math.min(660, usable.height - 60));
        setLocationRelativeTo(owner);
        setLayout(new BorderLayout(8, 8));

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (String tabKey : TAB_KEYS) {
            String bodyKey = "help." + tabKey.substring("help.tab.".length());
            tabs.addTab(t(tabKey), page(t(bodyKey)));
        }
        add(tabs, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton close = new JButton(t("help.close"));
        close.addActionListener(e -> dispose());
        bottom.add(close);
        add(bottom, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(close);
        Dialogs.closeOnEscape(this);
    }

    /** 用 JEditorPane 渲染 HTML 页面（只读、可滚动）。 */
    private JComponent page(String html) {
        JEditorPane pane = new JEditorPane("text/html", html);
        pane.setEditable(false);
        pane.setBackground(Color.WHITE);
        pane.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        return new JScrollPane(pane);
    }
}
