package com.example.gosim.chess;

import com.example.gosim.ai.Difficulty;

import java.util.List;
import java.util.Random;

/** 棋类 AI 引擎接口：根据难度返回着法。便于内置搜索与外部引擎（如 Stockfish）切换。 */
public interface ChessAiEngine {
    String name();
    ChessMove chooseMove(ChessGame game, PieceColor side, Difficulty difficulty);
}

