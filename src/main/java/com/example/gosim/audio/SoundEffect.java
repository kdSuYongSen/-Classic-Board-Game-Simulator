package com.example.gosim.audio;

/** 四种界面音效；具体音色由 {@link SoundBank} 现场合成。 */
public enum SoundEffect {

    /** 落子：短促的木石相击。 */
    STONE(0.85f),

    /** 吃子：两声连击加一点低频闷响。 */
    CAPTURE(0.95f),

    /** 发牌：纸张摩擦的“唰”声。 */
    DEAL(0.75f),

    /** 按钮：轻巧的木质点击。 */
    CLICK(0.55f),

    /** 掷骰：几颗骰子在桌面上跳动的连续脆响。 */
    DICE(0.90f),

    /** 洗牌：一叠牌快速搓开的沙沙声。 */
    SHUFFLE(0.80f),

    /** 读秒：最后几秒的滴答。 */
    TICK(0.45f),

    /** 超时：两声下行的提示音。 */
    TIMEOUT(0.70f);

    private final float trim;

    SoundEffect(float trim) {
        this.trim = trim;
    }

    public float trim() {
        return trim;
    }
}
