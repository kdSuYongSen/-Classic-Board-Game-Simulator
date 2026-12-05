package com.example.gosim.chess;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class ChessPieceImagesTest {

    @Test
    void allTwelveImagesLoad() {
        assertTrue(ChessPieceImages.available(), "12 张棋子贴图应打包进 classpath");
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : new PieceKind[]{PieceKind.KING, PieceKind.QUEEN,
                    PieceKind.ROOK, PieceKind.BISHOP, PieceKind.KNIGHT, PieceKind.PAWN}) {
                BufferedImage img = ChessPieceImages.get(color, kind);
                assertNotNull(img, color + "/" + kind + " 贴图应存在");
                assertTrue(img.getWidth() > 0 && img.getHeight() > 0);
            }
        }
    }

    @Test
    void chinesePiecesHaveNoImages() {
        // 中国象棋兵种没有国际象棋贴图，返回 null 以降级为文字
        assertNull(ChessPieceImages.get(PieceColor.RED, PieceKind.GENERAL));
    }
    @Test
    void whiteMatteEdgesAreRemoved() {
        BufferedImage cleaned = ChessPieceImages.decontaminate(synthetic());

        assertEquals(0, alpha(cleaned, 2, 4), "半透明白边应被判断为背景");
        assertEquals(0, alpha(cleaned, 0, 0), "角落透明区域保持全透明");
        assertEquals(255, alpha(cleaned, 4, 4), "棋子本体不受影响");
    }

    @Test
    void coloredSoftEdgesKeepAlphaAndTakeBodyColor() {
        BufferedImage cleaned = ChessPieceImages.decontaminate(synthetic());
        int argb = cleaned.getRGB(4, 1);
        assertEquals(128, (argb >>> 24) & 0xFF, "带颜色的软边不应被删");
        int r = (argb >> 16) & 0xFF;
        assertTrue(r < 80, "软边颜色应来自棋子本体而不是白色，实际 r=" + r);
    }

    @Test
    void bundledPiecesHaveNoWhiteFringes() {
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : new PieceKind[]{PieceKind.PAWN, PieceKind.KNIGHT,
                    PieceKind.BISHOP, PieceKind.ROOK, PieceKind.QUEEN, PieceKind.KING}) {
                BufferedImage img = ChessPieceImages.get(color, kind);
                assertNotNull(img);
                int whiteEdge = 0;
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        int argb = img.getRGB(x, y);
                        int a = (argb >>> 24) & 0xFF;
                        if (a > 0 && a < 255) {
                            int r = (argb >> 16) & 0xFF;
                            int g = (argb >> 8) & 0xFF;
                            int b = argb & 0xFF;
                            if (Math.min(r, Math.min(g, b)) > 230) {
                                whiteEdge++;
                            }
                        }
                    }
                }
                assertEquals(0, whiteEdge, color + " " + kind + " 仍有白边像素");
            }
        }
    }

    @Test
    void noBrightResidueAlongTheSilhouette() {
        // 抠图留下的白边/灰影：贴在轮廓上、几乎无色、又很亮的像素，缩到棋盘上就是一个个白点
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : images()) {
                BufferedImage img = ChessPieceImages.get(color, kind);
                int bad = 0;
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        int argb = img.getRGB(x, y);
                        if (((argb >>> 24) & 0xFF) < 250) {
                            continue;
                        }
                        int r = (argb >> 16) & 0xFF;
                        int g = (argb >> 8) & 0xFF;
                        int b = argb & 0xFF;
                        int min = Math.min(r, Math.min(g, b));
                        int max = Math.max(r, Math.max(g, b));
                        if (min >= 200 && max - min <= 14 && touchesTransparent(img, x, y)) {
                            bad++;
                        }
                    }
                }
                assertEquals(0, bad, color + " " + kind + " 轮廓上仍有亮白/亮灰残留 " + bad + " 像素");
            }
        }
    }

    private static boolean touchesTransparent(BufferedImage img, int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx < 0 || ny < 0 || nx >= img.getWidth() || ny >= img.getHeight()) {
                    continue;
                }
                if (((img.getRGB(nx, ny) >>> 24) & 0xFF) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void noPieceHasStrayFragmentsFromTheSourceSheet() {
        // 贴图是从一整张棋谱图上抠的，裁切范围一旦偏了就会把隔壁棋子的碎片带进来
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : images()) {
                BufferedImage img = ChessPieceImages.get(color, kind);
                assertNotNull(img);
                int[] areas = componentAreas(img);
                int largest = areas.length == 0 ? 0 : areas[0];
                assertTrue(largest > 0, color + "/" + kind + " 应有内容");
                for (int i = 1; i < areas.length; i++) {
                    assertTrue(areas[i] < largest * 0.02,
                            color + "/" + kind + " 混入了碎片：" + areas[i] + "px（主体 " + largest + "px）");
                }
            }
        }
    }

    @Test
    void piecesAreHorizontallyCentredInTheirCanvas() {
        // 裁切偏了会让棋子在格子里左右歪，底座踩不到中心
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : images()) {
                BufferedImage img = ChessPieceImages.get(color, kind);
                int[] bbox = alphaBounds(img);
                int centre = (bbox[0] + bbox[2]) / 2;
                double offset = Math.abs(centre - img.getWidth() / 2.0) / img.getWidth();
                assertTrue(offset <= 0.10, color + "/" + kind + " 偏心了 " + Math.round(offset * 100) + "%");
            }
        }
    }

    @Test
    void pieceHeightsFollowRealProportions() {
        // 王最高、兵最矮；如果每张图各自撑满格子，这条会立刻失败
        double king = height(PieceKind.KING);
        double queen = height(PieceKind.QUEEN);
        double bishop = height(PieceKind.BISHOP);
        double knight = height(PieceKind.KNIGHT);
        double rook = height(PieceKind.ROOK);
        double pawn = height(PieceKind.PAWN);

        int maxImageHeight = 0;
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : images()) {
                maxImageHeight = Math.max(maxImageHeight, ChessPieceImages.get(color, kind).getHeight());
            }
        }
        assertEquals(maxImageHeight, ChessPieceImages.unitHeight(), "基准高度应为最高那张图的高度");
        assertTrue(pawn < rook && rook < knight && knight < bishop && bishop < queen && queen < king,
                "高矮顺序应为 兵 < 车 < 马 < 象 < 后 < 王，实际 "
                        + Math.round(pawn) + "/" + Math.round(rook) + "/" + Math.round(knight)
                        + "/" + Math.round(bishop) + "/" + Math.round(queen) + "/" + Math.round(king));
        assertTrue(pawn / king > 0.55 && pawn / king < 0.78, "兵应约为王的 2/3 高，实际 " + (pawn / king));
        assertTrue(queen / king > 0.82, "后应接近王的高度，实际 " + (queen / king));
        // 同兵种黑白两色的高度差不超过 3%
        for (PieceKind kind : images()) {
            double black = contentHeight(ChessPieceImages.get(PieceColor.BLACK, kind));
            double white = contentHeight(ChessPieceImages.get(PieceColor.RED, kind));
            assertTrue(Math.abs(black - white) / Math.max(black, white) < 0.04,
                    kind + " 黑白尺寸不一致：" + Math.round(black) + " vs " + Math.round(white));
        }
    }

    private static PieceKind[] images() {
        return new PieceKind[]{PieceKind.KING, PieceKind.QUEEN, PieceKind.ROOK,
                PieceKind.BISHOP, PieceKind.KNIGHT, PieceKind.PAWN};
    }

    private static double height(PieceKind kind) {
        return (contentHeight(ChessPieceImages.get(PieceColor.BLACK, kind))
                + contentHeight(ChessPieceImages.get(PieceColor.RED, kind))) / 2.0;
    }

    /** 内容的实际高度（去掉四周透明留白）。 */
    private static int contentHeight(BufferedImage img) {
        int[] bbox = alphaBounds(img);
        return bbox[3] - bbox[1];
    }

    /** 返回 {minX, minY, maxX, maxY}。 */
    private static int[] alphaBounds(BufferedImage img) {
        int minX = img.getWidth();
        int minY = img.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if (((img.getRGB(x, y) >>> 24) & 0xFF) > 8) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        return new int[]{minX, minY, maxX, maxY};
    }

    /** 连通块面积，从大到小（8 邻域，alpha > 8 视为内容）。 */
    private static int[] componentAreas(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        boolean[] seen = new boolean[w * h];
        java.util.List<Integer> areas = new java.util.ArrayList<>();
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        for (int start = 0; start < w * h; start++) {
            int sx = start % w;
            int sy = start / w;
            if (seen[start] || ((img.getRGB(sx, sy) >>> 24) & 0xFF) <= 8) {
                continue;
            }
            int area = 0;
            seen[start] = true;
            queue.add(start);
            while (!queue.isEmpty()) {
                int cur = queue.poll();
                area++;
                int cx = cur % w;
                int cy = cur / w;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = cx + dx;
                        int ny = cy + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                            continue;
                        }
                        int ni = ny * w + nx;
                        if (!seen[ni] && ((img.getRGB(nx, ny) >>> 24) & 0xFF) > 8) {
                            seen[ni] = true;
                            queue.add(ni);
                        }
                    }
                }
            }
            areas.add(area);
        }
        return areas.stream()
                .sorted(java.util.Comparator.reverseOrder())
                .mapToInt(Integer::intValue)
                .toArray();
    }

    private static BufferedImage synthetic() {
        BufferedImage img = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
        for (int y = 3; y <= 5; y++) {
            for (int x = 3; x <= 5; x++) {
                img.setRGB(x, y, 0xFF2A2A2A);
            }
        }
        for (int y = 2; y <= 6; y++) {
            for (int x = 2; x <= 6; x++) {
                if (x >= 3 && x <= 5 && y >= 3 && y <= 5) {
                    continue;
                }
                img.setRGB(x, y, 0x80FFFFFF);
            }
        }
        img.setRGB(4, 1, 0x801E1E1E);
        return img;
    }

    private static int alpha(BufferedImage img, int x, int y) {
        return (img.getRGB(x, y) >>> 24) & 0xFF;
    }
}
