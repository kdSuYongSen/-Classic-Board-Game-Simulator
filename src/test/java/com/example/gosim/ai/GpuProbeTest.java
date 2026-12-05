package com.example.gosim.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GpuProbeTest {

    @Test
    void parsesNvidiaSmiCsv() {
        GpuProbe.GpuInfo gpu = GpuProbe.parse("NVIDIA GeForce RTX 3060, 8.6, 12288, 550.54");
        assertNotNull(gpu);
        assertEquals("NVIDIA GeForce RTX 3060", gpu.name());
        assertEquals(8.6, gpu.computeCapability(), 1e-9);
        assertEquals(12288, gpu.vramMb());
        assertEquals("550.54", gpu.driver());
        assertTrue(gpu.powerfulEnough());
    }

    @Test
    void weakGpuIsRejected() {
        // 算力不足（5.0 < 6.0）
        GpuProbe.GpuInfo old = GpuProbe.parse("NVIDIA GeForce GTX 780, 3.5, 3072, 470.0");
        assertNotNull(old);
        assertFalse(old.powerfulEnough());

        // 显存不足（1024 < 2048）
        GpuProbe.GpuInfo small = GpuProbe.parse("NVIDIA GeForce MX150, 6.1, 2048, 530.0");
        assertNotNull(small);
        assertTrue(small.powerfulEnough(), "2GB 显存恰好达标");

        GpuProbe.GpuInfo tiny = GpuProbe.parse("NVIDIA GeForce MX110, 5.0, 1024, 530.0");
        assertNotNull(tiny);
        assertFalse(tiny.powerfulEnough());
    }

    @Test
    void malformedLineReturnsNull() {
        assertEquals(null, GpuProbe.parse("garbage"));
        assertEquals(null, GpuProbe.parse("GPU, not-a-number, 8192, 550"));
    }

    @Test
    void locateReturnsConsistentBackendInfo() {
        KataGoLocator.Installation found = KataGoLocator.locate();
        assertTrue(found.backend() == KataGoLocator.Backend.CUDA
                || found.backend() == KataGoLocator.Backend.CPU);
        assertNotNull(found.describe());
        if (found.configured()) {
            assertNotNull(found.executable());
        }
        // CPU 版始终存在（本项目自带），本机无 GPU 时应选择 CPU
        if (found.gpu() == null || !found.gpu().powerfulEnough()) {
            assertEquals(KataGoLocator.Backend.CPU, found.backend());
        }
    }
}
