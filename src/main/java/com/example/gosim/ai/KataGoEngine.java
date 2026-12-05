package com.example.gosim.ai;

import com.example.gosim.i18n.I18n;
import com.example.gosim.core.Game;
import com.example.gosim.model.Move;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * KataGo GTP 引擎适配器。通过 GTP 协议驱动外部 katago 进程。
 * 仅适用于围棋类规则（目数模式）；其他规则由管理器自动降级到内置引擎。
 */
public final class KataGoEngine implements AiEngine, AutoCloseable {

    private final String executable;
    private final String modelPath;
    private final String configPath;
    private Process process;
    private BufferedReader reader;
    private BufferedWriter writer;
    private boolean ready;

    public KataGoEngine(String executable, String modelPath, String configPath) {
        this.executable = executable;
        this.modelPath = modelPath;
        this.configPath = configPath;
    }

    /** 探测 katago 可执行文件是否可用（执行 version 子命令）。 */
    public static boolean isAvailable(String executable) {
        if (executable == null || executable.isBlank()) {
            return false;
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(executable, "version")
                    .redirectErrorStream(true);
            // Windows 上 DLL 依赖 exe 所在目录，设置工作目录确保嵌入式解压版可启动
            Path exePath = Path.of(executable).toAbsolutePath();
            Path parent = exePath.getParent();
            if (parent != null) {
                pb.directory(parent.toFile());
            }
            Process p = pb.start();
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void ensureStarted() throws IOException {
        if (ready) {
            return;
        }
        ProcessBuilder pb = new ProcessBuilder(executable, "gtp");
        if (modelPath != null && !modelPath.isBlank()) {
            pb.command().add("-model");
            pb.command().add(modelPath);
        }
        if (configPath != null && !configPath.isBlank()) {
            pb.command().add("-config");
            pb.command().add(configPath);
        }
        Path exePath = Path.of(executable).toAbsolutePath();
        Path parent = exePath.getParent();
        if (parent != null) {
            pb.directory(parent.toFile());
        }
        process = pb.start();
        reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        ready = true;
    }

    @Override
    public String name() {
        return "KataGo (GTP)" + (modelPath == null || modelPath.isBlank() ? I18n.t("ai.kataGo.noModel") : "");
    }

    @Override
    public Point chooseMove(Game game, Stone side, Difficulty difficulty) {
        try {
            ensureStarted();
            syncBoard(game);
            send("kata-set-param maxVisits " + difficulty.visits());
            // visits 只是期望值，局面复杂时仍可能算很久；再压一条时间硬线，
            // 让引擎自己按时收手，而不是等调用方超时后发现进程还在忙。
            send("kata-set-param maxTime " + String.format(java.util.Locale.ROOT, "%.2f",
                    Math.max(0.2, AiTiming.budgetMs(difficulty) / 1000.0 * 0.6)));
            String response = send("genmove " + gtpColor(side));
            return parsePoint(response, game.board().size());
        } catch (IOException | IllegalStateException e) {
            throw new KataGoException(I18n.t("ai.kataGo.commFailed", e.getMessage()), e);
        }
    }

    /** 用落子序列重建引擎内部棋盘，保证与 UI 状态一致。 */
    private void syncBoard(Game game) throws IOException {
        send("boardsize " + game.board().size());
        send("clear_board");
        for (Move move : game.moves()) {
            send("play " + gtpColor(move.stone()) + " " + toGtpCoord(move, game.board().size()));
        }
    }

    /** 发送一条 GTP 命令并返回响应文本（已去掉状态前缀）。 */
    private String send(String command) throws IOException {
        if (writer == null) {
            ensureStarted();
        }
        writer.write(command);
        writer.newLine();
        writer.flush();

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            char status = line.charAt(0);
            String body = line.length() > 1 ? line.substring(1).trim() : "";
            if (status == '?') {
                throw new IllegalStateException(I18n.t("ai.kataGo.rejected", command, body));
            }
            if (status == '=') {
                return body;
            }
        }
        throw new IOException(I18n.t("ai.kataGo.noResponse"));
    }

    @Override
    public void close() {
        if (writer != null) {
            try {
                writer.write("quit");
                writer.newLine();
                writer.flush();
            } catch (IOException ignored) {
                // 进程可能已退出
            }
        }
        if (process != null) {
            process.destroy();
        }
        ready = false;
        writer = null;
        reader = null;
    }

    private static String gtpColor(Stone stone) {
        return stone == Stone.BLACK ? "B" : "W";
    }

    /** 棋盘坐标 → GTP 坐标（列字母跳过 I，行号自下而上）。 */
    static String toGtpCoord(Move move, int size) {
        int col = move.col();
        char letter = (char) ('A' + col + (col >= 8 ? 1 : 0));
        int rowFromBottom = size - move.row();
        return letter + String.valueOf(rowFromBottom);
    }

    /** GTP 坐标 → 棋盘坐标。 */
    static Point parsePoint(String response, int size) {
        String token = response.trim().split("\\s+")[0];
        if (token.equalsIgnoreCase("PASS") || token.equalsIgnoreCase("resign")) {
            return null;
        }
        if (token.length() < 2) {
            return null;
        }
        try {
            char letter = Character.toUpperCase(token.charAt(0));
            int col = letter - 'A';
            if (letter > 'I') {
                col--; // GTP 跳过 I
            }
            int rowFromBottom = Integer.parseInt(token.substring(1));
            int row = size - rowFromBottom;
            if (row < 0 || row >= size || col < 0 || col >= size) {
                return null;
            }
            return new Point(row, col);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static final class KataGoException extends RuntimeException {
        public KataGoException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
