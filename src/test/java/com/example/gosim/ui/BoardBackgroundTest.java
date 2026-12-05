package com.example.gosim.ui;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoardBackgroundTest {

    @Test
    void bundledBackgroundIsLoadable() {
        BufferedImage image = BoardBackground.load();
        assertNotNull(image, "预留的背景 PNG 应能从 classpath 加载");
        assertTrue(image.getWidth() > 0);
        assertTrue(image.getHeight() > 0);
    }
}
