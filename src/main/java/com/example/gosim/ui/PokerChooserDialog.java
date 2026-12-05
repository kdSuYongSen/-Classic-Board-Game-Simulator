package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import javax.swing.JFrame;
import java.util.ArrayList;
import java.util.List;

/**
 * 扑克牌二级菜单：点主选择窗口的「扑克牌」之后，先选定具体玩法再开局。
 * <p>只列出 {@link GameCatalog} 里属于扑克家族的条目（21 点、炸金花、斗地主、
 * 德州扑克、接龙）；新增玩法只要往目录里加一条，这里自动出现。</p>
 */
public final class PokerChooserDialog extends GameSubChooserDialog {

    public PokerChooserDialog(JFrame owner) {
        super(owner, "pokerChooser.title", "pokerChooser.heading", "pokerChooser.subtitle", pokerGames());
    }

    /** 扑克家族的全部玩法（含接龙），顺序沿用目录顺序。 */
    public static List<GameCatalog> pokerGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isPoker() || game.isSolitaire()) {
                out.add(game);
            }
        }
        return out;
    }
}
