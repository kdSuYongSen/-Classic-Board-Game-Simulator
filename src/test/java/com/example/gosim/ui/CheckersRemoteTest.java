package com.example.gosim.ui;

import com.example.gosim.checkers.ChineseCheckersGame;
import com.example.gosim.checkers.CheckersVariant;
import com.example.gosim.checkers.HexBoard;
import com.example.gosim.chess.PieceColor;
import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.net.GamePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 跳棋联机：座位决定执子、锁死玩法标签页、远端走子能落到本地棋盘。 */
class CheckersRemoteTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    private static final class Link implements RemoteLink {
        final boolean host;
        final java.util.List<String> sent = new java.util.ArrayList<>();
        boolean myTurn = true;

        Link(boolean host) {
            this.host = host;
        }

        @Override
        public boolean myTurn() {
            return myTurn;
        }

        @Override
        public void sendMove(String payload) {
            sent.add(payload);
        }

        @Override
        public void sendReset(String prefix) {
            sent.add(prefix + "|reset");
        }

        @Override
        public boolean isHost() {
            return host;
        }
    }

    private static CheckersPanel panel() {
        CheckersPanel panel = new CheckersPanel(() -> { }, CheckersVariant.CHINESE);
        panel.setSize(900, 700);
        return panel;
    }

    @Test
    void hostPlaysRedAndGuestPlaysBlack() {
        CheckersPanel host = panel();
        host.setRemoteLink(new Link(true));
        assertEquals(PieceColor.RED, host.currentPage().localColor());

        CheckersPanel guest = panel();
        guest.setRemoteLink(new Link(false));
        assertEquals(PieceColor.BLACK, guest.currentPage().localColor(), "客人执黑，两边不会同时能走红子");
    }

    @Test
    void remoteLockUsesOnlyTheChosenVariant() {
        CheckersPanel panel = panel();
        panel.setRemoteLink(new Link(true));
        assertTrue(panel.isTabEnabled(0), "中国跳棋是房主选的玩法，保持可用");
        assertFalse(panel.isTabEnabled(1), "联机里切到另一种跳棋会让两端对不上");

        panel.setRemoteLink(null);
        assertTrue(panel.isTabEnabled(1), "离开房间后两个标签页都应恢复");
    }

    @Test
    void remoteMoveLandsOnTheLocalBoard() {
        CheckersPanel panel = panel();
        panel.setRemoteLink(new Link(false));

        // 用另一份同款棋局产生一步合法走法，当作对面发来的消息
        ChineseCheckersGame other = new ChineseCheckersGame();
        HexBoard.Cell from = null;
        HexBoard.Cell to = null;
        for (var entry : other.pieces().entrySet()) {
            var reachable = other.reachable(entry.getKey());
            if (!reachable.isEmpty()) {
                from = entry.getKey();
                to = reachable.get(0);
                break;
            }
        }
        assertNotNull(from);
        assertNotNull(to);

        assertTrue(panel.currentPage().applyRemoteMove(
                GamePayload.encodeChineseCheckers(from, to)), "远端走子应能落到本地棋盘");
        assertEquals(PieceColor.BLACK, panel.currentPage().currentColor(), "走完轮到黑方");
    }
}
