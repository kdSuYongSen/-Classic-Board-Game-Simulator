package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import javax.swing.JFrame;
import java.util.ArrayList;
import java.util.List;

/** 跳棋二级菜单：点主选择窗口的「跳棋」之后，再选中国跳棋/国际跳棋。 */
public final class CheckersChooserDialog extends GameSubChooserDialog {

    public CheckersChooserDialog(JFrame owner) {
        super(owner, "checkersChooser.title", "checkersChooser.heading",
                "checkersChooser.subtitle", checkersGames());
    }

    public static List<GameCatalog> checkersGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isCheckers()) {
                out.add(game);
            }
        }
        return out;
    }
}
