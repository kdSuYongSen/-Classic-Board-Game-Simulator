package com.example.gosim.record;

import static com.example.gosim.i18n.I18n.t;

import com.example.gosim.model.Move;
import com.example.gosim.model.Stone;

/** 棋谱中的一条记录。 */
public record RecordEntry(int step, Stone player, int row, int col, int captured) {

    public RecordEntry(int step, Move move, int captured) {
        this(step, move.stone(), move.row(), move.col(), captured);
    }

    public Move move() {
        return new Move(row, col, player);
    }

    @Override
    public String toString() {
        String base = String.format("%2d. %s %s", step, player.displayName(), move().notation());
        return captured > 0 ? t("record.captured", base, captured) : base;
    }
}
