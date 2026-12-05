package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import javax.swing.JFrame;
import java.util.ArrayList;
import java.util.List;

/**
 * 军棋二级菜单：点主选择窗口的「军棋」之后，再选翻棋/明棋/布阵。
 */
public final class JunqiChooserDialog extends GameSubChooserDialog {

    public JunqiChooserDialog(JFrame owner) {
        super(owner, "junqiChooser.title", "junqiChooser.heading", "junqiChooser.subtitle", junqiGames());
    }

    /** 军棋家族的全部玩法。 */
    public static List<GameCatalog> junqiGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isJunqi()) {
                out.add(game);
            }
        }
        return out;
    }
}
