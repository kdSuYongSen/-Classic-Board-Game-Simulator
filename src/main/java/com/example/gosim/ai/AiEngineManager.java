package com.example.gosim.ai;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.core.Game;
import com.example.gosim.model.GameMode;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

/**
 * AI 引擎管理器：优先使用 KataGo（仅目数模式），不可用时自动降级到内置启发式 AI。
 * 五子棋/吃子规则 KataGo 不支持，始终使用内置引擎。
 */
public final class AiEngineManager implements AiEngine, AutoCloseable {

    private static final String DEFAULT_EXECUTABLE = "katago";

    private final HeuristicEngine fallback = new HeuristicEngine();
    private String executable = DEFAULT_EXECUTABLE;
    private String modelPath = "";
    private String configPath = "";
    private KataGoEngine kataGo;
    private boolean kataGoConfigured;
    private boolean preferKataGo = true;
    private String activeEngineName = t("engine.builtinName");

    public void configure(String executable, String modelPath, String configPath) {
        this.executable = executable == null || executable.isBlank() ? DEFAULT_EXECUTABLE : executable.trim();
        this.modelPath = modelPath == null ? "" : modelPath.trim();
        this.configPath = configPath == null ? "" : configPath.trim();
        closeKataGo();
        this.kataGoConfigured = KataGoEngine.isAvailable(this.executable);
        if (kataGoConfigured) {
            this.kataGo = new KataGoEngine(this.executable, this.modelPath, this.configPath);
        }
        refreshEngineName();
    }

    /** 自动探测本机 KataGo（项目内 tools/katago 或 PATH），找到则配置。 */
    public KataGoLocator.Installation autoConfigure() {
        KataGoLocator.Installation found = KataGoLocator.locate();
        if (found.configured()) {
            configure(found.executable(), found.model(), found.config());
        }
        return found;
    }

    public void setPreferKataGo(boolean prefer) {
        this.preferKataGo = prefer;
        refreshEngineName();
    }

    public boolean isUsingKataGo() {
        return kataGo != null && preferKataGo;
    }

    @Override
    public String name() {
        return activeEngineName;
    }

    /** 返回当前引擎的详细介绍，供 UI 展示。 */
    public String statusText(GameMode mode) {
        if (mode != GameMode.TERRITORY) {
            return t("engine.noSupport");
        }
        if (kataGo == null) {
            return t("engine.notFound");
        }
        if (!preferKataGo) {
            return t("engine.disabled");
        }
        return t("ai.kataGo.ready");
    }

    @Override
    public Point chooseMove(Game game, Stone side, Difficulty difficulty) {
        // KataGo 仅适用于围棋（目数）规则
        if (preferKataGo && kataGo != null && game.mode() == GameMode.TERRITORY) {
            try {
                return kataGo.chooseMove(game, side, difficulty);
            } catch (KataGoEngine.KataGoException e) {
                closeKataGo();
                refreshEngineName();
                // 运行时失败自动降级，保证对局不中断
            }
        }
        return fallback.chooseMove(game, side, difficulty);
    }

    private void refreshEngineName() {
        activeEngineName = isUsingKataGo() ? kataGo.name() : fallback.name();
    }

    private void closeKataGo() {
        if (kataGo != null) {
            kataGo.close();
            kataGo = null;
        }
        kataGoConfigured = false;
    }

    @Override
    public void close() {
        closeKataGo();
    }
}
