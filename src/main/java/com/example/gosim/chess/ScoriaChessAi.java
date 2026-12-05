package com.example.gosim.chess;

import com.example.gosim.ai.AiTiming;
import com.example.gosim.ai.Difficulty;
import com.example.gosim.i18n.I18n;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 内嵌开源引擎 Scoria（MIT，CCRL ~2723 Elo）的国际象棋 AI 适配器。
 * 通过 UCI 协议与子进程通信：从 jar 内 resources 解压引擎 → 启动 java -jar →
 * position fen / go depth → 解析 bestmove → 转 ChessMove。
 * 中国象棋不支持，chooseMove 返回 null 由调用方回退内置 AI。
 */
public final class ScoriaChessAi implements ChessAiEngine, AutoCloseable {

    private static final String JAR_RESOURCE = "/ai/scoria.jar";
    private Process process;
    private BufferedReader reader;
    private Writer writer;
    private Path engineJar;
    private boolean initialized;

    @Override
    public String name() {
        return I18n.t("chess.ai.scoria");
    }

    /** 引擎是否可用（仅国际象棋）。 */
    public boolean available() {
        return init();
    }

    @Override
    public ChessMove chooseMove(ChessGame game, PieceColor side, Difficulty difficulty) {
        if (game.variant() != ChessVariant.INTERNATIONAL) return null;
        if (!init()) return null;
        String fen = ChessFen.toFen(game);
        if (fen == null) return null;
        int depth = depthFor(difficulty);
        // 深度只是上限，时间才是硬约束：KataGo 式的「想多久」由 movetime 兜住，
        // 免得某个复杂局面在子进程里算到几十秒、界面干等。
        long movetimeMs = Math.max(100, (long) (AiTiming.budgetMs(difficulty) * 0.6));
        try {
            send("position fen " + fen);
            send("go depth " + depth + " movetime " + movetimeMs);
            String best = null;
            // 引擎自己限时了，这里再留一点网络/排队余量；真超了就当没算出来
            long deadline = System.currentTimeMillis() + movetimeMs + 3000;
            String line;
            while (System.currentTimeMillis() < deadline && (line = reader.readLine()) != null) {
                if (line.startsWith("bestmove")) {
                    best = line.split("\\s+")[1];
                    break;
                }
            }
            if (best == null || best.equals("(none)")) return null;
            ChessMove move = ChessFen.fromUci(best);
            if (move == null) return null;
            // 校验：必须是当前合法走法之一
            List<ChessMove> legal = game.legalMoves();
            for (ChessMove m : legal) {
                if (ChessFen.toUci(m).equals(ChessFen.toUci(move))) return m;
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /** 懒初始化：解压 jar 并启动 UCI 进程。 */
    private boolean init() {
        if (initialized) return process != null && process.isAlive();
        try {
            Path dir = Files.createTempDirectory("chesssim-scoria");
            engineJar = dir.resolve("scoria.jar");
            try (InputStream in = ScoriaChessAi.class.getResourceAsStream(JAR_RESOURCE)) {
                if (in == null) return false;
                Files.copy(in, engineJar, StandardCopyOption.REPLACE_EXISTING);
            }
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            ProcessBuilder pb = new ProcessBuilder(java, "-jar", engineJar.toString());
            pb.redirectErrorStream(false);
            process = pb.start();
            reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));
            send("uci");
            waitFor("uciok", 8000);
            send("isready");
            waitFor("readyok", 5000);
            initialized = true;
            return process.isAlive();
        } catch (Exception e) {
            initialized = true;
            close();
            return false;
        }
    }

    private void send(String cmd) throws IOException {
        writer.write(cmd + "\n");
        writer.flush();
    }

    private boolean waitFor(String token, int timeoutMs) throws IOException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        String line;
        while (System.currentTimeMillis() < deadline && (line = reader.readLine()) != null) {
            if (line.trim().equals(token)) return true;
        }
        return false;
    }

    private static int depthFor(Difficulty d) {
        return switch (d) {
            case EASY -> 1;
            case NORMAL -> 2;
            case MEDIUM -> 3;
            case HARD -> 4;
            case EXPERT -> 5;
        };
    }

    /** 让引擎重新开局（清空其置换表/状态）。 */
    public void newGame() {
        if (!init()) return;
        try { send("ucinewgame"); } catch (IOException ignored) { }
    }

    @Override
    public void close() {
        try {
            if (writer != null) { send("quit"); writer.close(); }
        } catch (IOException ignored) { }
        if (process != null) {
            process.destroy();
            try { process.waitFor(2, TimeUnit.SECONDS); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            if (engineJar != null) Files.deleteIfExists(engineJar);
            Path dir = engineJar == null ? null : engineJar.getParent();
            if (dir != null) Files.deleteIfExists(dir);
        } catch (IOException ignored) { }
        process = null;
        reader = null;
        writer = null;
        initialized = false;
    }
}
