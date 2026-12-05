package com.example.gosim.ui;

import com.example.gosim.model.GameCatalog;

import javax.swing.JFrame;
import java.util.ArrayList;
import java.util.List;

/** 象棋二级菜单：点主选择窗口的「象棋」之后，再选国际象棋/中国象棋。 */
public final class ChessChooserDialog extends GameSubChooserDialog {

    public ChessChooserDialog(JFrame owner) {
        super(owner, "chessChooser.title", "chessChooser.heading",
                "chessChooser.subtitle", chessGames());
    }

    public static List<GameCatalog> chessGames() {
        List<GameCatalog> out = new ArrayList<>();
        for (GameCatalog game : GameCatalog.values()) {
            if (game.isDedicatedChess()) {
                out.add(game);
            }
        }
        return out;
    }
}
