package com.example.gosim.ui;

import com.example.gosim.checkers.CheckersVariant;

import static com.example.gosim.i18n.I18n.t;

import javax.swing.*;
import java.awt.BorderLayout;

/** 跳棋面板：两个标签页分别承载中国跳棋与国际跳棋，各页对局独立保留。 */
public final class CheckersPanel extends JPanel {

    private final JTabbedPane tabs = new JTabbedPane();
    private final CheckersModePanel[] pages = new CheckersModePanel[2];
    private final Runnable onChange;
    private RemoteLink remote;

    public CheckersPanel(Runnable onChange) {
        this(onChange, null);
    }

    /** @param initial 进入时选中的玩法；null 表示默认第一个标签页 */
    public CheckersPanel(Runnable onChange, CheckersVariant initial) {
        this.onChange = onChange;
        setLayout(new BorderLayout());
        buildUI();
        selectVariant(initial);
    }

    public CheckersPanel() { this(null, null); }

    /** 按目录项选中的玩法切到对应标签页（否则选“国际跳棋”却显示“中国跳棋”）。 */
    private void selectVariant(CheckersVariant initial) {
        if (initial == null) return;
        for (int i = 0; i < pages.length; i++) {
            if (pages[i].variant() == initial) {
                tabs.setSelectedIndex(i);
                return;
            }
        }
    }

    private void buildUI() {
        pages[0] = new CheckersModePanel(CheckersVariant.CHINESE, onChange);
        pages[1] = new CheckersModePanel(CheckersVariant.INTERNATIONAL, onChange);
        tabs.addTab(t("game.CHECKERS.label"), pages[0]);
        tabs.addTab(t("game.INTERNATIONAL_CHECKERS.label"), pages[1]);
        tabs.setSelectedIndex(0);
        // 切换标签后刷新右侧信息与结束判断，避免沿用上一个玩法的状态
        tabs.addChangeListener(e -> {
            CheckersModePanel page = currentPage();
            if (page != null) {
                page.repaint();
            }
            if (onChange != null) {
                onChange.run();
            }
        });
        add(tabs, BorderLayout.CENTER);
    }

    /**
     * 接入联机：锁定到房主选定的玩法，其余标签页禁用。
     * <p>切到另一个标签页会换掉底层棋局，两端立刻对不上，所以联机里只留一页。</p>
     */
    public void setRemoteLink(RemoteLink link) {
        this.remote = link;
        int current = Math.max(0, tabs.getSelectedIndex());
        for (int i = 0; i < pages.length; i++) {
            tabs.setEnabledAt(i, link == null || i == current);
            pages[i].setRemoteLink(i == current ? link : null);
        }
    }

    /** 测试用：某个标签页是否可点（联机时只留当前玩法）。 */
    boolean isTabEnabled(int index) {
        return index >= 0 && index < pages.length && tabs.isEnabledAt(index);
    }

    /** 是否处于联机对局。 */
    public boolean isRemote() {
        return remote != null;
    }

    /** 当前联机玩法（单机时同样返回当前页的玩法）。 */
    public CheckersVariant currentVariant() {
        return currentPage().variant();
    }

    /** 当前标签页对局是否结束。 */
    public boolean isFinished() {
        int i = tabs.getSelectedIndex();
        return i >= 0 && i < pages.length && pages[i].isFinished();
    }

    /** 离开本玩法时停掉所有标签页的自动走子计时。 */
    public void stopAutoAi() {
        for (CheckersModePanel page : pages) {
            page.stopAutoAi();
        }
    }

    /** 当前标签页玩法面板。 */
    public CheckersModePanel currentPage() {
        int i = tabs.getSelectedIndex();
        return i >= 0 && i < pages.length ? pages[i] : pages[0];
    }
}
