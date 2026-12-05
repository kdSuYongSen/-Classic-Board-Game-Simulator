package com.example.gosim.ai;

import com.example.gosim.core.Game;
import com.example.gosim.model.Point;
import com.example.gosim.model.Stone;

/** AI 引擎统一接口，KataGo 与内置启发式 AI 均实现它。 */
public interface AiEngine {

    /** 引擎显示名，例如 "KataGo 3.9.3" 或 "内置启发式 AI"。 */
    String name();

    /** 为指定一方选择落子点；无可下点返回 null。 */
    Point chooseMove(Game game, Stone side, Difficulty difficulty);
}
