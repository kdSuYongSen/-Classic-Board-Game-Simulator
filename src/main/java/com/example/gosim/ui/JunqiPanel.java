package com.example.gosim.ui;

import com.example.gosim.junqi.JunqiGame;
import com.example.gosim.junqi.JunqiVariant;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.BorderLayout;

/** 军棋面板：三个标签页分别承载翻棋、明棋对弈、布阵暗棋，各页对局状态独立保留。 */
public final class JunqiPanel extends JPanel {

    private final JTabbedPane tabs = new JTabbedPane();
    private final JunqiModePanel[] pages = new JunqiModePanel[3];

    private final Runnable onChange;

    public JunqiPanel(Runnable onChange) {
        this(onChange, null);
    }

    /** @param initial 进入时选中的玩法；null 表示默认第一个标签页 */
    public JunqiPanel(Runnable onChange, JunqiVariant initial) {
        this.onChange = onChange;
        setLayout(new BorderLayout());
        buildUI();
        selectVariant(initial);
    }

    public JunqiPanel() {
        this(null, null);
    }

    /** 按目录项选中的玩法切到对应标签页（否则选“布阵”却显示“翻棋”）。 */
    private void selectVariant(JunqiVariant initial) {
        if (initial == null) return;
        for (int i = 0; i < pages.length; i++) {
            if (pages[i].mode() == initial.mode()) {
                tabs.setSelectedIndex(i);
                return;
            }
        }
    }

    private void buildUI() {
        pages[0] = new JunqiModePanel(JunqiGame.Mode.FANQI, onChange);
        pages[1] = new JunqiModePanel(JunqiGame.Mode.OPEN, onChange);
        pages[2] = new JunqiModePanel(JunqiGame.Mode.SETUP, onChange);

        tabs.addTab(t("junqi.mode.FANQI"), pages[0]);
        tabs.addTab(t("junqi.mode.OPEN"), pages[1]);
        tabs.addTab(t("junqi.mode.SETUP"), pages[2]);
        tabs.setSelectedIndex(0);
        // 切换标签后刷新右侧信息与结束判断，否则显示的还是上一个玩法的状态
        tabs.addChangeListener(e -> {
            JunqiModePanel page = currentPage();
            if (page != null && page.game() != null) {
                page.repaint();
            }
            if (onChange != null) {
                onChange.run();
            }
        });
        add(tabs, BorderLayout.CENTER);
    }

    /** 当前选中标签页的玩法面板。 */
    public JunqiModePanel currentPage() {
        int i = tabs.getSelectedIndex();
        return i >= 0 && i < pages.length ? pages[i] : pages[0];
    }

    /** 当前选中标签页的对局。 */
    public JunqiGame currentGame() {
        return currentPage().game();
    }

    /** 当前标签页对局是否已结束（供主窗口自动返回菜单）。 */
    /** 当前标签页对应的玩法（联机时用它确定权威对局的模式）。 */
    public com.example.gosim.junqi.JunqiVariant currentVariant() {
        return switch (currentPage().mode()) {
            case FANQI -> com.example.gosim.junqi.JunqiVariant.FANQI;
            case OPEN -> com.example.gosim.junqi.JunqiVariant.OPEN;
            case SETUP -> com.example.gosim.junqi.JunqiVariant.SETUP;
        };
    }

    /** 接入联机权威对局：锁定当前玩法并交给对应页面。 */
    public void setAuthority(com.example.gosim.junqi.JunqiAuthority authority) {
        if (authority == null) {
            return;
        }
        int current = Math.max(0, tabs.getSelectedIndex());
        for (int i = 0; i < pages.length; i++) {
            tabs.setEnabledAt(i, i == current);
            pages[i].setAuthority(i == current ? authority : null);
        }
    }

    /** 收到权威快照后刷新。 */
    public void refreshRemote() {
        currentPage().refreshRemote();
    }

    public boolean isFinished() {
        return currentPage().isFinished();
    }

    /** 离开本玩法时停掉所有标签页的自动走子计时。 */
    public void stopAutoAi() {
        for (JunqiModePanel page : pages) {
            page.stopAutoAi();
        }
    }
}
