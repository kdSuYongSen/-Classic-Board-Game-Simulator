package com.example.gosim.chess;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** 国际象棋棋子贴图加载器：从 classpath 加载 12 张 PNG，按 兵种+颜色 缓存。 */
public final class ChessPieceImages {

    private static final String BASE = "/chess/pieces/";
    private static final Map<String, BufferedImage> CACHE = new HashMap<>();
    private static boolean loaded = false;

    private ChessPieceImages() {
    }

    /** 取棋子贴图；未找到返回 null（调用方降级为文字绘制）。 */
    public static BufferedImage get(PieceColor color, PieceKind kind) {
        if (!loaded) {
            loadAll();
        }
        return CACHE.get(key(color, kind));
    }

    /**
     * 贴图的基准高度：一组棋子里最高的那一枚（国际象棋里是王）。
     * <p>绘制时所有棋子按「同一像素比例」缩放，兵才会比王矮——如果每张图各自撑满格子，
     * 兵就会被放大到和王一样高，看起来像一排同高的木桩。</p>
     */
    public static int unitHeight() {
        if (!loaded) {
            loadAll();
        }
        int max = 0;
        for (BufferedImage img : CACHE.values()) {
            max = Math.max(max, img.getHeight());
        }
        return max > 0 ? max : 400;
    }

    /** 资源是否可用。 */
    public static boolean available() {
        if (!loaded) loadAll();
        return !CACHE.isEmpty();
    }

    private static void loadAll() {
        loaded = true;
        for (PieceColor color : PieceColor.values()) {
            for (PieceKind kind : new PieceKind[]{PieceKind.KING, PieceKind.QUEEN,
                    PieceKind.ROOK, PieceKind.BISHOP, PieceKind.KNIGHT, PieceKind.PAWN}) {
                String path = BASE + (color == PieceColor.RED ? "w" : "b") + kind.letter() + ".png";
                try (InputStream in = ChessPieceImages.class.getResourceAsStream(path)) {
                    if (in != null) {
                        BufferedImage img = ImageIO.read(in);
                        if (img != null) {
                            // 贴图是在白底上抠的，半透明边缘残留白色，直接缩放会出现白点
                            CACHE.put(key(color, kind), decontaminate(img));
                        }
                    }
                } catch (IOException ignored) {
                    // 单个资源失败不影响其它棋子
                }
            }
        }
    }

    /**
     * 去掉抠图白边：抠图时底色没清干净，棋子边缘（尤其底座）会残留一圈近白色像素。
     * <p>做法：从图片四边向内泛洪，把「与外界连通的近白像素」判为背景并置为透明；
     * 再用闭运算补回被误判的小孔（周围大多是棋子实心像素的补回来）。
     * 最后把半透明边缘的颜色替换成最近的实心颜色，缩放后不会再出现白圈。</p>
     */
    static BufferedImage decontaminate(BufferedImage src) {
        int width = src.getWidth();
        int height = src.getHeight();
        int total = width * height;
        int[] pixels = src.getRGB(0, 0, width, height, null, 0, width);
        boolean[] whiteish = new boolean[total];
        for (int i = 0; i < total; i++) {
            int argb = pixels[i];
            int alpha = (argb >>> 24) & 0xFF;
            if (alpha == 0) {
                whiteish[i] = true;
                continue;
            }
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            int min = Math.min(r, Math.min(g, b));
            int max = Math.max(r, Math.max(g, b));
            // 近白且几乎无彩：白色底/白色毛边；象牙色棋子偏暖（彩度更大），不会被误删
            whiteish[i] = min > 205 && max - min <= 20;
        }

        boolean[] fromOutside = new boolean[total];
        int[] queue = new int[total];
        int head = 0;
        int tail = 0;
        for (int x = 0; x < width; x++) {
            tail = seed(x, whiteish, fromOutside, queue, tail);
            tail = seed((height - 1) * width + x, whiteish, fromOutside, queue, tail);
        }
        for (int y = 0; y < height; y++) {
            tail = seed(y * width, whiteish, fromOutside, queue, tail);
            tail = seed(y * width + width - 1, whiteish, fromOutside, queue, tail);
        }
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            int y = index / width;
            if (x > 0) {
                tail = seed(index - 1, whiteish, fromOutside, queue, tail);
            }
            if (x < width - 1) {
                tail = seed(index + 1, whiteish, fromOutside, queue, tail);
            }
            if (y > 0) {
                tail = seed(index - width, whiteish, fromOutside, queue, tail);
            }
            if (y < height - 1) {
                tail = seed(index + width, whiteish, fromOutside, queue, tail);
            }
        }

        // 闭运算：周围 8 邻域大多是实心像素的，多半是棋子内部高光，补回来
        boolean[] remove = new boolean[total];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                if (!fromOutside[index]) {
                    continue;
                }
                int solidNeighbours = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) {
                            continue;
                        }
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx >= 0 && nx < width && ny >= 0 && ny < height
                                && !whiteish[ny * width + nx]) {
                            solidNeighbours++;
                        }
                    }
                }
                remove[index] = solidNeighbours < 6;
            }
        }

        int[] colors = new int[total];
        int[] alphas = new int[total];
        boolean[] known = new boolean[total];
        for (int i = 0; i < total; i++) {
            int argb = pixels[i];
            int alpha = (argb >>> 24) & 0xFF;
            if (remove[i]) {
                alpha = 0;
            }
            alphas[i] = alpha <= 8 ? 0 : alpha;
        }

        // 第二遍：紧贴透明背景的中性白（底座那一圈白毛边）逐层削掉。
        // 这些像素两侧都是棋子实心像素，第一遍的闭运算会把它们当成“内部高光”救回来，
        // 于是底座永远镶着一道白边——在深色棋子上尤其明显。
        boolean[] neutralWhite = new boolean[total];
        for (int i = 0; i < total; i++) {
            if (alphas[i] == 0) {
                continue;
            }
            int argb = pixels[i];
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            int min = Math.min(r, Math.min(g, b));
            int max = Math.max(r, Math.max(g, b));
            // 象牙色棋子偏暖（彩度 20+），这里只吃几乎无彩的白/灰残留
            neutralWhite[i] = min >= 200 && max - min <= 14;
        }
        for (int pass = 0; pass < 14; pass++) {
            boolean changed = false;
            for (int i = 0; i < total; i++) {
                if (!neutralWhite[i] || alphas[i] == 0) {
                    continue;
                }
                int x = i % width;
                int y = i / width;
                // 斜对角也算「贴边」：只擦正上下左右会漏掉轮廓上的零星白点
                boolean touchesEmpty = false;
                for (int dy = -1; dy <= 1 && !touchesEmpty; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx >= 0 && nx < width && ny >= 0 && ny < height && alphas[ny * width + nx] == 0) {
                            touchesEmpty = true;
                            break;
                        }
                    }
                }
                if (touchesEmpty) {
                    alphas[i] = 0;
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }

        head = 0;
        tail = 0;
        for (int i = 0; i < total; i++) {
            if (alphas[i] >= 250) {
                known[i] = true;
                colors[i] = pixels[i] & 0x00FFFFFF;
                queue[tail++] = i;
            }
        }
        // 半透明边缘继承最近的实心颜色，去掉白色混合
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            int y = index / width;
            int color = colors[index];
            if (x > 0) {
                tail = spread(index - 1, color, known, colors, queue, tail);
            }
            if (x < width - 1) {
                tail = spread(index + 1, color, known, colors, queue, tail);
            }
            if (y > 0) {
                tail = spread(index - width, color, known, colors, queue, tail);
            }
            if (y < height - 1) {
                tail = spread(index + width, color, known, colors, queue, tail);
            }
        }

        int[] out = new int[total];
        for (int i = 0; i < total; i++) {
            if (alphas[i] == 0) {
                out[i] = 0;
            } else {
                int color = known[i] ? colors[i] : (pixels[i] & 0x00FFFFFF);
                out[i] = (alphas[i] << 24) | color;
            }
        }
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, width, height, out, 0, width);
        return result;
    }

    private static int seed(int index, boolean[] whiteish, boolean[] marked, int[] queue, int tail) {
        if (whiteish[index] && !marked[index]) {
            marked[index] = true;
            queue[tail] = index;
            return tail + 1;
        }
        return tail;
    }

    private static int spread(int index, int color, boolean[] known, int[] colors, int[] queue, int tail) {
        if (known[index]) {
            return tail;
        }
        known[index] = true;
        colors[index] = color;
        queue[tail] = index;
        return tail + 1;
    }

    private static String key(PieceColor color, PieceKind kind) {
        return (color == PieceColor.RED ? "w" : "b") + kind.letter();
    }
}
