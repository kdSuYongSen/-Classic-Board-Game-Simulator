package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import javax.swing.JFrame;
import java.util.ArrayList;
import java.util.List;

/**
 * 围棋二级菜单：点主选择窗口的「围棋」之后，再选具体玩法。
 * <p>围棋·目数、五子棋、吃子共用同一套棋盘与规则引擎（只是 GameMode 不同），
 * 因此归在同一个入口下；新增棋盘规则只要往目录里标记 {@code isGoFamily()} 即可。</p>
 */
public final class GoChooserDialog extends GameSubChooserDialog {

    public GoChooserDialog(JFrame owner) {
        super(owner, "goChooser.title", "goChooser.heading", "goChooser.subtitle", goGames());
    }

    /** 围棋家族的全部玩法（目数、五子棋、吃子）。 */
    public static List<GameCatalog> goGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isGoFamily()) {
                out.add(game);
            }
        }
        return out;
    }
}
