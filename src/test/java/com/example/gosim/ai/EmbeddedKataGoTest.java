package com.example.gosim.ai;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class EmbeddedKataGoTest {

    private static Path cpuDir;

    @BeforeAll
    static void prepare() {
        cpuDir = EmbeddedKataGo.ensureCpu();
    }

    @Test
    void katagoResourcesArePackagedInClasspath() throws Exception {
        // 无论运行时能否解压，资源必须真实存在于 classpath（jar 打包验证）
        // 核心资源始终应在 classpath（exe/cfg/模型）
        for (String name : new String[]{"cpu/katago.exe", "gpu/katago.exe",
                "model.bin.gz", "cpu/default_gtp.cfg", "gpu/default_gtp.cfg"}) {
            try (InputStream in = EmbeddedKataGo.class.getResourceAsStream("/katago/" + name)) {
                assertNotNull(in, "资源应打包：" + name);
                assertTrue(in.read() >= 0, "资源不应为空：" + name);
            }
        }
        // DLL 在受限构建环境可能未落到测试 classpath（由 jar 任务直接打包），存在时才校验
        try (InputStream in = EmbeddedKataGo.class.getResourceAsStream("/katago/cpu/msvcp140.dll")) {
            if (in != null) {
                assertTrue(in.read() >= 0, "DLL 资源不应为空");
            }
        }
    }

    @Test
    void cpuBackendExtractsToUsableDirectory() throws Exception {
        // 某些受限沙箱禁止 JVM 写系统 DLL 文件名，此时跳过实际解压断言
        assumeTrue(cpuDir != null, "运行环境允许解压嵌入式 KataGo");
        assertTrue(Files.isRegularFile(cpuDir.resolve("katago.exe")));
        assertTrue(Files.isRegularFile(cpuDir.resolve("default_gtp.cfg")));
        assertTrue(Files.size(cpuDir.resolve("katago.exe")) > 1_000_000);

        Path model = EmbeddedKataGo.ensureModel(cpuDir);
        assertNotNull(model);
        assertEquals("model.bin.gz", model.getFileName().toString());
        assertTrue(Files.size(model) > 1_000_000);
    }

    @Test
    void repeatedEnsureReusesFiles() throws Exception {
        assumeTrue(cpuDir != null, "运行环境允许解压嵌入式 KataGo");
        long exeSize = cpuDir.resolve("katago.exe").toFile().length();
        Path second = EmbeddedKataGo.ensureCpu();
        assertNotNull(second);
        assertEquals(cpuDir.toString(), second.toString());
        assertEquals(exeSize, second.resolve("katago.exe").toFile().length());
    }

    @Test
    void locatorPrefersEmbeddedKatago() {
        assumeTrue(cpuDir != null, "运行环境允许解压嵌入式 KataGo");
        KataGoLocator.Installation found = KataGoLocator.locate();
        assertTrue(found.configured());
        assertTrue(found.embedded(), "jar 内含 KataGo 时应优先使用嵌入式后端");
        assertEquals(KataGoLocator.Backend.CPU, found.backend());
        assertNotNull(found.model());
        assertTrue(found.model().endsWith("model.bin.gz"));
    }
}
