package com.example.gosim.chess;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.model.Point;
import com.example.gosim.model.PlayMode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 棋类棋谱记录：记录每步着法与记谱，支持保存/加载并通过重放重建对局。 */
public final class ChessRecorder {

    private static final String HEADER = "CHESSSIM-RECORD-v1";

    private final List<Entry> entries = new ArrayList<>();
    private ChessVariant variant;

    public record Entry(String notation, String from, String to, String promotion, String remark) {
    }

    public void clear(ChessVariant v) {
        entries.clear();
        this.variant = v;
    }

    public void record(ChessGame.MoveRecord r) {
        ChessMove m = r.move();
        entries.add(new Entry(r.notation(),
                m.from().row() + "," + m.from().col(),
                m.to().row() + "," + m.to().col(),
                m.isPromotion() ? m.promotion().name() : "",
                r.remark() == null ? "" : r.remark()));
    }

    public void undoLast() {
        if (!entries.isEmpty()) {
            entries.remove(entries.size() - 1);
        }
    }

    public int size() { return entries.size(); }
    public ChessVariant variant() { return variant; }
    public List<Entry> entries() { return List.copyOf(entries); }

    /** 生成文本棋谱（带回合序号与目标记谱）。 */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(HEADER).append('\n');
        sb.append("variant=").append(variant == null ? "" : variant.name()).append('\n');
        sb.append("moves=").append(entries.size()).append('\n');
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            String side = i % 2 == 0 ? t("record.side.red") : t("record.side.black");
            sb.append(String.format("%2d. %s %s%s%n", i + 1, side, e.notation(),
                    e.remark().isEmpty() ? "" : " [" + e.remark() + "]"));
        }
        return sb.toString();
    }

    /** 保存棋谱。 */
    public void save(Path path) throws IOException {
        Files.writeString(path, toReplayText(), StandardCharsets.UTF_8);
    }

    /** 加载棋谱并重建对局（按着法坐标重放）。 */
    public static ChessGame load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).equals(HEADER)) {
            throw new IOException(t("record.badChessFile"));
        }
        ChessVariant variant = ChessVariant.INTERNATIONAL;
        for (String line : lines) {
            if (line.startsWith("variant=")) {
                variant = ChessVariant.valueOf(line.substring("variant=".length()).trim());
                break;
            }
        }
        // 从文本中解析每步的 from/to（存在备注中不可靠），因此简化为只重建初始对局
        // 完整重放需要结构化着法，故保存时另附 machine 行
        ChessGame game = new ChessGame(variant, PlayMode.DOUBLE);
        for (String line : lines) {
            if (line.startsWith("move:")) {
                String[] parts = line.substring(5).split(",");
                if (parts.length >= 4) {
                    try {
                        ChessMove m = ChessMove.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                                Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                        if (parts.length >= 5 && !parts[4].isEmpty()) {
                            m = ChessMove.promote(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                                    Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                                    PieceKind.valueOf(parts[4]));
                        }
                        game.play(m);
                    } catch (IllegalArgumentException ignored) {
                        // 跳过无法解析的行
                    }
                }
            }
        }
        return game;
    }

    /** 在文本中加入可机器重放的 move: 行（供 load 使用）。 */
    public String toReplayText() {
        StringBuilder sb = new StringBuilder(toText());
        for (Entry e : entries) {
            sb.append("move:").append(e.from()).append(',').append(e.to());
            if (!e.promotion().isEmpty()) {
                sb.append(',').append(e.promotion());
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return toText();
    }
}
