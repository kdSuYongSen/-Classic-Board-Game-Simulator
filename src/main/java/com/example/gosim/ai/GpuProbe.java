package com.example.gosim.ai;

import com.example.gosim.i18n.I18n;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** 通过 nvidia-smi 探测 NVIDIA GPU 及算力/显存，判断是否足以运行 CUDA 版 KataGo。 */
public final class GpuProbe {

    /** CUDA 版最低要求：算力 6.0（Pascal）+ 显存 2GB。 */
    public static final double MIN_COMPUTE_CAPABILITY = 6.0;
    public static final int MIN_VRAM_MB = 2048;

    private GpuProbe() {
    }

    public record GpuInfo(String name, double computeCapability, int vramMb, String driver) {
        /** 性能是否满足 CUDA 版 KataGo 要求。 */
        public boolean powerfulEnough() {
            return computeCapability >= MIN_COMPUTE_CAPABILITY && vramMb >= MIN_VRAM_MB;
        }

        @Override
        public String toString() {
            return I18n.t("ai.gpu.detail", name, String.format("%.1f", computeCapability),
                    vramMb, driver);
        }
    }

    /** 探测 GPU；无 NVIDIA GPU 或查询失败返回 null。 */
    public static GpuInfo detect() {
        try {
            Process p = new ProcessBuilder(
                    "nvidia-smi",
                    "--query-gpu=name,compute_cap,memory.total,driver_version",
                    "--format=csv,noheader,nounits")
                    .redirectErrorStream(true)
                    .start();
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                if (line == null || line.isBlank()) {
                    return null;
                }
                return parse(line);
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return null;
        }
    }

    static GpuInfo parse(String csvLine) {
        String[] parts = csvLine.split(",");
        if (parts.length < 4) {
            return null;
        }
        try {
            String name = parts[0].trim();
            double cap = Double.parseDouble(parts[1].trim());
            int vram = (int) Double.parseDouble(parts[2].trim());
            String driver = parts[3].trim();
            return new GpuInfo(name, cap, vram, driver);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
