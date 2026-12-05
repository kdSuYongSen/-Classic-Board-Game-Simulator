package com.example.gosim.solitaire;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.poker.Card;
import com.example.gosim.poker.Deck;
import com.example.gosim.poker.Rank;
import com.example.gosim.poker.Suit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.example.gosim.solitaire.SolitaireGame.Pile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 接龙规则：发牌、叠放、归位、撤销、翻回，以及 AI 能真的把牌局往前推。 */
class SolitaireGameTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    // ---------------------------------------------------------------- 发牌

    @Test
    void dealLaysOutSevenPilesWithOneFaceUpEach() {
        SolitaireGame game = new SolitaireGame(7);
        for (int i = 0; i < SolitaireGame.TABLEAU_PILES; i++) {
            List<SolitaireGame.Slot> column = game.tableau(i);
            assertEquals(i + 1, column.size(), "第 " + i + " 列应有 " + (i + 1) + " 张");
            for (int j = 0; j < column.size(); j++) {
                assertEquals(j == column.size() - 1, column.get(j).faceUp(),
                        "只有列尾一张明牌（" + i + "/" + j + "）");
            }
        }
        assertEquals(24, game.stock().size(), "余下 24 张进发牌堆");
        assertEquals(0, game.waste().size());
        assertEquals(21, game.hiddenCards(), "起手暗牌 21 张（28 张桌面牌里 7 张明牌）");
        assertFalse(game.isWon());
        assertFalse(game.canUndo());
    }

    @Test
    void dealRejectsShortDeck() {
        List<Card> tooFew = new ArrayList<>(new Deck(false).view()).subList(0, 40);
        assertThrowsIllegalArgument(() -> SolitaireGame.ofDeck(tooFew, 1));
    }

    // ---------------------------------------------------------------- 叠放规则

    @Test
    void tableauStacksDescendingWithAlternatingColors() {
        // 第 0 列放黑桃 7，第 1 列顶上是红桃 6：红 6 可以压上去
        SolitaireGame game = rigged("S7", "H6");
        assertTrue(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 1, Pile.TABLEAU, 0, 1)),
                "红 6 应能压到黑 7 上");
        assertEquals(2, game.tableau(0).size());
        // 第 1 列搬走后只剩那张原本的暗牌，按规则自动翻开
        assertEquals(1, game.tableau(1).size());
        assertTrue(game.tableau(1).get(0).faceUp(), "露出来的暗牌应自动翻开");
    }

    @Test
    void sameColorOrWrongRankIsRejected() {
        SolitaireGame game = rigged("S7", "C6", "H5");
        assertFalse(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 1, Pile.TABLEAU, 0, 1)),
                "同色 6 不能压黑 7");
        assertFalse(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 2, Pile.TABLEAU, 0, 1)),
                "差两点的 5 不能压 7");
    }

    @Test
    void emptyColumnOnlyAcceptsKing() {
        SolitaireGame game = rigged("S7", "H8", "H6", "SK");
        // 黑 7 压到红 8 上，第 0 列空出来
        assertTrue(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 0, Pile.TABLEAU, 1, 1)));
        assertTrue(game.tableau(0).isEmpty());
        assertFalse(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 2, Pile.TABLEAU, 0, 1)),
                "红桃 6 不能放进空列");
        assertTrue(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 3, Pile.TABLEAU, 0, 1)),
                "K 可以放进空列");
        assertEquals(1, game.tableau(0).size());
    }

    // ---------------------------------------------------------------- 归位规则

    @Test
    void foundationBuildsAceToKingInSuit() {
        SolitaireGame game = rigged("SA", "S2");
        assertEquals(1, game.tableau(0).size());
        assertTrue(game.apply(SolitaireGame.Move.tableauToFoundation(0, 0)), "A 应能归位");
        assertEquals(1, game.foundationCards());
        assertTrue(game.tableau(0).isEmpty());
        // 2 现在露出，可以接着归位
        assertTrue(game.tableau(1).get(game.tableau(1).size() - 1).faceUp());
        assertTrue(game.apply(SolitaireGame.Move.tableauToFoundation(1, 0)), "2 应能接在 A 上");
        assertEquals(2, game.foundationCards());
    }

    @Test
    void foundationRejectsWrongSuitOrSkippedRank() {
        SolitaireGame game = rigged("SA", "H2", "S3");
        assertFalse(game.apply(SolitaireGame.Move.tableauToFoundation(1, 1)),
                "红桃 2 不能进黑桃基础堆");
        assertFalse(game.apply(SolitaireGame.Move.tableauToFoundation(2, 0)),
                "黑桃 3 不能跳过 2");
        assertTrue(game.apply(SolitaireGame.Move.tableauToFoundation(0, 0)));
        assertFalse(game.apply(SolitaireGame.Move.tableauToFoundation(2, 0)),
                "A 归位后仍不能直接压 3");
    }

    // ---------------------------------------------------------------- 发牌堆

    @Test
    void drawAndRecycleKeepOrder() {
        SolitaireGame game = new SolitaireGame(11);
        List<Card> order = new ArrayList<>();
        // 记住发牌顺序（stock 顶部先出）
        List<SolitaireGame.Slot> stock = game.stock();
        for (int i = stock.size() - 1; i >= 0; i--) {
            order.add(stock.get(i).card());
        }
        int draws = 0;
        while (game.canApply(SolitaireGame.Move.draw())) {
            assertTrue(game.apply(SolitaireGame.Move.draw()));
            draws++;
        }
        assertEquals(24, draws);
        assertEquals(0, game.stock().size());
        assertEquals(24, game.waste().size());
        assertTrue(game.canApply(SolitaireGame.Move.recycle()));
        assertTrue(game.apply(SolitaireGame.Move.recycle()));
        assertEquals(24, game.stock().size());
        assertEquals(0, game.waste().size());
        // 翻回后再发一张，应还是原来第一张
        assertTrue(game.apply(SolitaireGame.Move.draw()));
        assertEquals(order.get(0), game.waste().get(0).card());
    }

    // ---------------------------------------------------------------- 撤销

    @Test
    void undoRestoresEveryStepIncludingFlippedCards() {
        SolitaireGame game = new SolitaireGame(3);
        long start = game.stateKey();
        int steps = 0;
        for (int i = 0; i < 12; i++) {
            SolitaireGame.Move move = SolitaireAi.suggest(game);
            if (move == null) {
                break;
            }
            assertTrue(game.apply(move));
            steps++;
        }
        assertTrue(steps > 0, "至少要能走一步");
        for (int i = 0; i < steps; i++) {
            assertTrue(game.undo(), "第 " + (i + 1) + " 次撤销应成功");
        }
        assertEquals(start, game.stateKey(), "撤销到底应完全回到起手局面");
        assertEquals(0, game.moveCount());
        assertFalse(game.canUndo());
    }

    @Test
    void undoRestoresFaceDownCardWhenRunIsReturned() {
        SolitaireGame game = rigged("S7", "H6");
        // 红 6 压到黑 7 上后，第 1 列只剩一张暗牌
        assertTrue(game.apply(SolitaireGame.Move.move(Pile.TABLEAU, 1, Pile.TABLEAU, 0, 1)));
        assertEquals(2, game.tableau(0).size());
        assertTrue(game.tableau(1).get(0).faceUp(), "搬走后下面的暗牌会翻开");
        assertTrue(game.undo());
        assertEquals(2, game.tableau(1).size(), "撤销后两张牌都回到原列");
        assertTrue(game.tableau(1).get(1).faceUp(), "原来的明牌仍是明牌");
        assertFalse(game.tableau(1).get(0).faceUp(), "撤销后必须翻回暗牌");
        assertEquals(1, game.tableau(0).size());
    }

    @Test
    void undoReturnsRevealedCardToFaceDown() {
        SolitaireGame game = rigged("SA", "S2");
        assertTrue(game.apply(SolitaireGame.Move.tableauToFoundation(0, 0)), "A 先归位");
        assertTrue(game.apply(SolitaireGame.Move.tableauToFoundation(1, 0)), "2 接在 A 上");
        assertEquals(1, game.tableau(1).size());
        assertTrue(game.tableau(1).get(0).faceUp(), "归位后下面的暗牌会翻开");
        // 撤销归位：2 回到牌列，刚翻开的那张必须重新盖回去
        assertTrue(game.undo());
        assertFalse(game.tableau(1).get(0).faceUp(), "撤销归位后这张牌应回到暗面");
        assertEquals(1, game.foundationCards());
    }

    // ---------------------------------------------------------------- AI

    @Test
    void aiAlwaysSuggestsALegalMove() {
        for (long seed = 1; seed <= 6; seed++) {
            SolitaireGame game = new SolitaireGame(seed);
            SolitaireGame.Move move = SolitaireAi.suggest(game);
            assertNotNull(move, "seed " + seed + " 开局就应有棋可走");
            assertTrue(game.canApply(move), "AI 建议必须合法");
        }
    }

    @Test
    void autoPlayerPushesMostDealsWellPastTheOpening() {
        int wins = 0;
        int progressed = 0;
        for (long seed = 1; seed <= 20; seed++) {
            SolitaireGame game = new SolitaireGame(seed);
            SolitaireAi.AutoPlayer player = new SolitaireAi.AutoPlayer(game);
            int steps = 0;
            while (steps++ < 600 && !game.isWon() && player.next() != null) {
                // 每一步都必须是合法动作（apply 内部已校验），这里只统计
            }
            if (game.isWon()) {
                wins++;
            }
            if (game.foundationCards() >= 12) {
                progressed++;
            }
        }
        assertTrue(progressed >= 12, "多数牌局应能推进到 12 张以上归位，实际 " + progressed + "/20");
        assertTrue(wins >= 4, "二十局里至少应打通四局，实际 " + wins + "/20");
    }

    @Test
    void autoPlayerStopsInsteadOfLoopingForever() {
        SolitaireGame game = new SolitaireGame(5);
        SolitaireAi.AutoPlayer player = new SolitaireAi.AutoPlayer(game);
        int steps = 0;
        while (steps++ < 800 && player.next() != null) {
            // 只跑到停为止
        }
        assertTrue(steps < 800, "自动走子必须自己停下来，不能无限发牌空转");
        assertNull(player.next(), "停下后仍应判定为无路可走");
    }

    // ---------------------------------------------------------------- 工具

    /** 按「第 0 列 1 张、第 1 列 2 张……」的顺序指定每列列尾（明牌）放置的牌。 */
    private static SolitaireGame rigged(String... tops) {
        List<Card> deck = new ArrayList<>(new Deck(false).view());
        List<Card> arranged = new ArrayList<>(java.util.Collections.nCopies(SolitaireGame.DECK_SIZE, (Card) null));
        for (int pile = 0; pile < tops.length; pile++) {
            int index = pile * (pile + 3) / 2;   // 第 pile 列的列尾在牌序中的下标
            Card card = parse(tops[pile]);
            arranged.set(index, card);
            deck.remove(card);
        }
        java.util.Iterator<Card> rest = deck.iterator();
        for (int i = 0; i < arranged.size(); i++) {
            if (arranged.get(i) == null) {
                arranged.set(i, rest.next());
            }
        }
        return SolitaireGame.ofDeck(arranged, 1);
    }

    /** 形如 S7 / HA / D10 / CK 的牌面写法。 */
    private static Card parse(String code) {
        Suit suit = switch (code.charAt(0)) {
            case 'S' -> Suit.SPADES;
            case 'H' -> Suit.HEARTS;
            case 'C' -> Suit.CLUBS;
            default -> Suit.DIAMONDS;
        };
        String rank = code.substring(1);
        Rank value = switch (rank) {
            case "A" -> Rank.ACE;
            case "K" -> Rank.KING;
            case "Q" -> Rank.QUEEN;
            case "J" -> Rank.JACK;
            default -> Rank.of(Integer.parseInt(rank));
        };
        return new Card(suit, value);
    }

    private static void assertThrowsIllegalArgument(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("应抛出 IllegalArgumentException");
    }
}
