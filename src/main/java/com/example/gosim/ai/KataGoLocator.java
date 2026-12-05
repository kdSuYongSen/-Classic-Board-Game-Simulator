package com.example.gosim.ai;

import static com.example.gosim.i18n.I18n.t;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 定位本机 KataGo：优先 CUDA 版（GPU 性能足够时），否则 CPU 版，最后系统 PATH。
 * 探测顺序：GPU 版 → CPU 版 → 用户目录 → PATH。
 */
public final class KataGoLocator {

    public enum Backend {
        CUDA("CUDA/GPU"),
        CPU("CPU");

        private final String label;

        Backend(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Installation(String executable, String model, String config,
                               Backend backend, GpuProbe.GpuInfo gpu, boolean embedded) {
        public Installation(String executable, String model, String config) {
            this(executable, model, config, Backend.CPU, null, false);
        }

        public Installation(String executable, String model, String config, Backend backend,
                            GpuProbe.GpuInfo gpu) {
            this(executable, model, config, backend, gpu, false);
        }

        public boolean configured() {
            return executable != null && !executable.isBlank();
        }

        public String describe() {
            if (!configured()) {
                return t("engine.notInstalled");
            }
            String base = t("engine.path", t(embedded ? "engine.embedded" : "engine.external"),
                    backend.label(), executable);
            if (backend == Backend.CUDA && gpu != null) {
                base += t("engine.gpuSuffix", gpu.name());
            }
            return base;
        }
    }

    private KataGoLocator() {
    }

    /** 自动探测：优先 jar 内嵌 KataGo，回退外部目录，最后 PATH。 */
    public static Installation locate() {
        GpuProbe.GpuInfo gpu = GpuProbe.detect();

        // 0) 嵌入式（jar 自包含）：GPU 足够强先解 CUDA 版，否则解 CPU 版
        if (gpu != null && gpu.powerfulEnough()) {
            Installation embeddedGpu = fromEmbedded(EmbeddedKataGo.ensureGpu(), Backend.CUDA, gpu);
            if (embeddedGpu != null) {
                return embeddedGpu;
            }
        }
        Installation embeddedCpu = fromEmbedded(EmbeddedKataGo.ensureCpu(), Backend.CPU, gpu);
        if (embeddedCpu != null) {
            return embeddedCpu;
        }

        // 1) GPU 版：仅在检测到足够强的 NVIDIA GPU 时启用
        if (gpu != null && gpu.powerfulEnough()) {
            Installation cuda = find("tools/katago/gpu/katago.exe", "tools/katago/gpu/katago");
            if (cuda.configured()) {
                Path base = Path.of(cuda.executable()).toAbsolutePath().getParent();
                // 模型/配置从 GPU 目录或 CPU 目录取（两者共用同一模型）
                String model = firstExisting(base, "model.bin.gz");
                String config = firstExisting(base, "default_gtp.cfg");
                if (model.isBlank()) {
                    model = firstExisting(Path.of("tools/katago"), "model.bin.gz");
                }
                if (config.isBlank()) {
                    config = firstExisting(Path.of("tools/katago"), "default_gtp.cfg");
                }
                return new Installation(cuda.executable(), model, config, Backend.CUDA, gpu);
            }
        }

        // 2) CPU 版
        Installation cpu = find("tools/katago/katago.exe", "tools/katago/katago",
                System.getProperty("user.home") + "/katago/katago.exe");
        if (cpu.configured()) {
            return cpu;
        }

        // 3) 系统 PATH
        if (KataGoEngine.isAvailable("katago")) {
            return new Installation("katago", "", "", Backend.CPU, gpu);
        }
        return new Installation("", "", "", Backend.CPU, gpu);
    }

    /** 从嵌入式解压目录构造 Installation；exe 不可执行或模型缺失则返回 null。 */
    private static Installation fromEmbedded(Path dir, Backend backend, GpuProbe.GpuInfo gpu) {
        if (dir == null) {
            return null;
        }
        String exe = dir.resolve("katago.exe").toString();
        if (!KataGoEngine.isAvailable(exe)) {
            return null;
        }
        Path model = EmbeddedKataGo.ensureModel(dir);
        if (model == null) {
            return null;
        }
        String config = firstExisting(dir, "default_gtp.cfg");
        return new Installation(exe, model.toString(), config, backend, gpu, true);
    }

    /** 在候选路径中找第一个可执行的 katago。 */
    private static Installation find(String... candidates) {
        for (String candidate : candidates) {
            if (KataGoEngine.isAvailable(candidate)) {
                Path base = Path.of(candidate).toAbsolutePath().getParent();
                return new Installation(candidate,
                        firstExisting(base, "model.bin.gz"),
                        firstExisting(base, "default_gtp.cfg"));
            }
        }
        return new Installation("", "", "", Backend.CPU, null);
    }

    private static String firstExisting(Path base, String name) {
        if (base == null) {
            return "";
        }
        Path p = base.resolve(name);
        return Files.exists(p) ? p.toAbsolutePath().toString() : "";
    }
}
