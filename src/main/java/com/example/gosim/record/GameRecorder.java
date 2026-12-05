package com.example.gosim.record;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.model.GameMode;
import com.example.gosim.model.Move;
import com.example.gosim.model.Stone;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 棋谱记录工具：记录落子、支持悔棋，并可保存/加载文本文件。 */
public final class GameRecorder {

    private static final String HEADER = "GOSIM-RECORD-v1";

    private final List<RecordEntry> entries = new ArrayList<>();
    private GameMode mode;
    private int boardSize;

    public GameRecorder(GameMode mode, int boardSize) {
        this.mode = mode;
        this.boardSize = boardSize;
    }

    public void record(Move move, int captured) {
        entries.add(new RecordEntry(entries.size() + 1, move, captured));
    }

    public void undoLast() {
        if (!entries.isEmpty()) {
            entries.remove(entries.size() - 1);
        }
    }

    public void clear(GameMode mode, int boardSize) {
        entries.clear();
        this.mode = mode;
        this.boardSize = boardSize;
    }

    public List<RecordEntry> entries() {
        return List.copyOf(entries);
    }

    public int size() {
        return entries.size();
    }

    public GameMode mode() {
        return mode;
    }

    public int boardSize() {
        return boardSize;
    }

    /** 生成可读棋谱文本。 */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(t("record.header", mode.label(), boardSize, boardSize, entries.size()) + "\n");
        sb.append("─".repeat(46)).append('\n');
        if (entries.isEmpty()) {
            sb.append(t("record.empty") + "\n");
        }
        for (RecordEntry entry : entries) {
            sb.append(entry).append('\n');
        }
        return sb.toString();
    }

    /** 保存为可再次加载的文本格式。 */
    public void save(Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        lines.add("mode=" + mode.name());
        lines.add("size=" + boardSize);
        for (RecordEntry e : entries) {
            lines.add(String.join("|",
                    String.valueOf(e.step()), e.player().name(),
                    String.valueOf(e.row()), String.valueOf(e.col()),
                    String.valueOf(e.captured())));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    /** 从文本文件恢复棋谱。 */
    public static GameRecorder load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).equals(HEADER)) {
            throw new IOException(t("record.badFile"));
        }
        GameMode mode = GameMode.GOMOKU;
        int size = 15;
        List<RecordEntry> loaded = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("mode=")) {
                mode = GameMode.valueOf(line.substring(5));
            } else if (line.startsWith("size=")) {
                size = Integer.parseInt(line.substring(5));
            } else {
                String[] parts = line.split("\\|");
                if (parts.length != 5) {
                    throw new IOException(t("record.badLine", i + 1));
                }
                loaded.add(new RecordEntry(
                        Integer.parseInt(parts[0]),
                        Stone.valueOf(parts[1]),
                        Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3]),
                        Integer.parseInt(parts[4])));
            }
        }
        GameRecorder recorder = new GameRecorder(mode, size);
        recorder.entries.addAll(loaded);
        return recorder;
    }
}
