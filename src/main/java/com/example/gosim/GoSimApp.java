package com.example.gosim;

import com.example.gosim.ui.MainFrame;

import javax.swing.SwingUtilities;

/**
 * 应用入口：先进入主菜单大厅，点「开始游戏」后再选具体玩法。
 * 大厅与对局界面都在 {@link MainFrame} 内切换，因此这里只负责创建窗口。
 */
public final class GoSimApp {

    private GoSimApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
