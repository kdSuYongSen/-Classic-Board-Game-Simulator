package com.example.gosim.ai;

import com.example.gosim.i18n.I18n;

/**
 * AI 五档难度。visits 为 KataGo 的搜索访问数上限；文案取自 difficulty.* 资源键。
 *
 * <p>{@code budgetMs} 是这一档的「思考预算」：AI 在这段时间内算不出结果就视为卡顿，
 * 由 {@link AiMoveRunner} 自动降到下一档并提示玩家。预算随档位递增——低档本就该秒回，
 * 高档允许想久一点，但任何一档都不允许把界面冻住。</p>
 */
public enum Difficulty {
    EASY(100, 400),
    NORMAL(500, 900),
    MEDIUM(2000, 1600),
    HARD(8000, 2600),
    EXPERT(32000, 4000);

    private final int visits;
    private final int budgetMs;

    Difficulty(int visits, int budgetMs) {
        this.visits = visits;
        this.budgetMs = budgetMs;
    }

    public String label() {
        return I18n.t("difficulty." + name() + ".label");
    }

    public int visits() {
        return visits;
    }

    /** 单步思考预算（毫秒）；超时即自动降档。 */
    public int budgetMs() {
        return budgetMs;
    }

    /** 降一档；已是最低档时返回自身。 */
    public Difficulty easier() {
        return this == EASY ? EASY : values()[ordinal() - 1];
    }

    /** 是否已达最低档（再降无可降）。 */
    public boolean isLowest() {
        return this == EASY;
    }

    public String description() {
        return I18n.t("difficulty." + name() + ".desc");
    }
}
