package com.example.gosim.ai;

import com.example.gosim.i18n.I18n;
import com.example.gosim.core.Game;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

/** 内置启发式引擎：KataGo 不可用时的自动降级方案，完整支持五档难度。 */
public final class HeuristicEngine implements AiEngine {

    @Override
    public String name() {
        return I18n.t("ai.builtinHeuristic");
    }

    @Override
    public Point chooseMove(Game game, Stone side, Difficulty difficulty) {
        return AiPlayer.bestMove(game, side, difficulty);
    }
}
