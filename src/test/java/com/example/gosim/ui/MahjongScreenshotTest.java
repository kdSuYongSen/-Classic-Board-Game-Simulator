package com.example.gosim.ui;

import com.example.gosim.i18n.I18n;
import com.example.gosim.i18n.Lang;
import com.example.gosim.mahjong.MahjongAi;
import com.example.gosim.mahjong.MahjongGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 临时截图工具：把麻将对局渲染成 PNG，人工检查布局。 */
class MahjongScreenshotTest {

    @BeforeAll
    static void useChinese() {
        I18n.forceLangForTests(Lang.ZH_CN);
    }

    @Test
    void render() throws Exception {
        MahjongPanel panel = new MahjongPanel(null, 20261204L);
        panel.setSize(980, 720);
        layoutTree(panel);
        write(panel, "target/sprite-audit/mahjong-start.png");

        // 打第一张：如果开出抢牌窗口，正好截一张「抢牌」画面
        MahjongGame game = panel.game();
        game.discard(0);
        if (game.claimWindowOpen()) {
            panel.refreshForTests();
            panel.setSize(980, 720);
            layoutTree(panel);
            write(panel, "target/sprite-audit/mahjong-claim.png");
            game.closeClaimWindow();
        }
        // 再走几手到中盘
        int guard = 0;
        while (guard++ < 60 && !game.isFinished()
                && !game.canHumanDiscard() && !game.waitingForHumanClaim()) {
            if (game.claimWindowOpen()) {
                autoClaim(game);
            } else if (!MahjongAi.step(game)) {
                break;
            }
        }
        panel.refreshForTests();
        panel.setSize(980, 720);
        layoutTree(panel);
        write(panel, "target/sprite-audit/mahjong-mid.png");

        // 跑完整局，截结束画面
        int endGuard = 0;
        while (!game.isFinished() && endGuard++ < 800) {
            if (game.claimWindowOpen()) {
                autoClaim(game);
            } else if (game.canHumanDiscard()) {
                game.discard(0);
            } else if (!MahjongAi.step(game)) {
                break;
            }
        }
        panel.refreshForTests();
        panel.setSize(980, 720);
        layoutTree(panel);
        write(panel, "target/sprite-audit/mahjong-end.png");
    }

    private static void layoutTree(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container c) {
                layoutTree(c);
            }
        }
    }

    private static void write(MahjongPanel panel, String path) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        File file = new File(path);
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
    }

    /** 34 种牌面大全：逐一核对万/筒/条/字的图案。 */
    @Test
    void allTilesSheet() throws Exception {
        int tileW = 66;
        int tileH = 90;
        int gap = 10;
        int cols = 9;
        int rows = 4;
        int width = gap + cols * (tileW + gap);
        int height = gap + rows * (tileH + gap);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            Skin.quality(g);
            g.setColor(new Color(32, 92, 68));
            g.fillRect(0, 0, width, height);
            int kind = 0;
            for (int row = 0; row < rows; row++) {
                int count = row == 3 ? 7 : 9;
                for (int col = 0; col < count; col++) {
                    com.example.gosim.mahjong.Tile tile =
                            com.example.gosim.mahjong.Tile.ofKind(kind++);
                    TileArt.paint(g, tile, gap + col * (tileW + gap),
                            gap + row * (tileH + gap), tileW, tileH, false, false);
                }
            }
        } finally {
            g.dispose();
        }
        File file = new File("target/sprite-audit/mahjong-tiles.png");
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
    }

    /** 测试里的「自动抢牌」：每家按固定速度提交，没人抢就关窗。 */
    private static void autoClaim(MahjongGame game) {
        for (int seat = 0; seat < MahjongGame.SEATS; seat++) {
            MahjongGame.Claim claim = MahjongAi.bestClaim(game, seat);
            if (claim != null) {
                game.submitClaim(seat, claim, 200 + seat * 10);
            }
        }
        if (game.claimWindowOpen()) {
            game.closeClaimWindow();
        }
    }


    /** 抢牌窗口截图：构造一个人和两个 AI 都能碰的局面。 */
    @Test
    void claimWindowScreenshot() throws Exception {
        MahjongPanel panel = new MahjongPanel(null, 1L);
        panel.setSize(980, 720);
        panel.setClockForTests(() -> Long.MAX_VALUE / 2);
        com.example.gosim.mahjong.Tile wan5 =
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.WAN, 5);
        com.example.gosim.mahjong.Tile tong1 =
                new com.example.gosim.mahjong.Tile(com.example.gosim.mahjong.Tile.Suit.TONG, 1);
        // 人类手里一对 5 万，轮到 AI1 打出 5 万 → 人类能碰
        setHand(panel.game(), 0, java.util.List.of(wan5, wan5, tong1));
        setHand(panel.game(), 1, java.util.List.of(wan5, tong1));
        setField(panel.game(), "current", 1);
        setField(panel.game(), "phase", MahjongGame.Phase.DISCARD);

        panel.game().discard(1, 0);
        panel.refreshForTests();
        layoutTree(panel);
        write(panel, "target/sprite-audit/mahjong-claim.png");
        panel.resetScores();
    }

    @SuppressWarnings("unchecked")
    private static void setHand(MahjongGame game, int seat,
                                java.util.List<com.example.gosim.mahjong.Tile> hand) throws Exception {
        java.lang.reflect.Field playersField = MahjongGame.class.getDeclaredField("players");
        playersField.setAccessible(true);
        java.util.List<MahjongGame.Player> players =
                (java.util.List<MahjongGame.Player>) playersField.get(game);
        java.lang.reflect.Field handField = MahjongGame.Player.class.getDeclaredField("hand");
        handField.setAccessible(true);
        java.util.List<com.example.gosim.mahjong.Tile> target =
                (java.util.List<com.example.gosim.mahjong.Tile>) handField.get(players.get(seat));
        target.clear();
        target.addAll(hand);
    }


    private static void setField(Object target, String name, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

}
