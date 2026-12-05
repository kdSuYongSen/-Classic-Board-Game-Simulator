package com.example.gosim.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * 嵌入式 KataGo：jar 内含 katago.exe/DLL/模型资源，运行时解压到临时目录后执行。
 * Windows 无法从 jar 内部直接启动 exe，故必须落地到真实文件系统。
 * 解压过程用 synchronized + .ready 标记保证并发安全与完整性。
 */
public final class EmbeddedKataGo {

    private static final String RESOURCE_ROOT = "/katago/";
    /** 优先解压到项目目录内（部分沙箱仅允许工作区执行 exe），失败回退系统临时目录。 */
    private static final String LOCAL_ROOT = ".katago-embedded";
    private static final String TEMP_ROOT = "chesssimulator-katago";
    private static final String READY_MARKER = ".ready";

    /** 各后端需要落地到同一目录的文件清单（jar 内无法列目录，故显式列出）。 */
    private static final List<String> CPU_FILES = List.of(
            "katago.exe", "default_gtp.cfg",
            "libcrypto-3-x64.dll", "libssl-3-x64.dll", "libz.dll", "libzip.dll",
            "msvcp140.dll", "msvcp140_1.dll", "msvcp140_2.dll",
            "msvcp140_atomic_wait.dll", "msvcp140_codecvt_ids.dll",
            "vcruntime140.dll", "vcruntime140_1.dll"
    );

    private static final List<String> GPU_FILES = List.of(
            "katago.exe", "default_gtp.cfg",
            "libcrypto-3-x64.dll", "libssl-3-x64.dll",
            "bz2.dll", "z.dll", "zip.dll",
            "msvcp140.dll", "msvcp140_1.dll", "msvcp140_2.dll",
            "msvcp140_atomic_wait.dll", "msvcp140_codecvt_ids.dll",
            "vcruntime140.dll", "vcruntime140_1.dll", "vcruntime140_threads.dll"
    );

    private static final String MODEL = "model.bin.gz";

    private EmbeddedKataGo() {
    }

    /** 解压 CPU 后端，返回落地目录；资源缺失或不可写返回 null。 */
    public static synchronized Path ensureCpu() {
        return ensure("cpu", CPU_FILES);
    }

    /** 解压 GPU 后端，返回落地目录；资源缺失或不可写返回 null。 */
    public static synchronized Path ensureGpu() {
        return ensure("gpu", GPU_FILES);
    }

    /** 解压共享模型到指定后端目录，返回模型绝对路径。 */
    public static synchronized Path ensureModel(Path backendDir) {
        Path target = backendDir.resolve(MODEL);
        Path ready = backendDir.resolve(".model-ready");
        try {
            if (Files.exists(ready) && Files.isRegularFile(target) && Files.size(target) > 0) {
                return target;
            }
        } catch (IOException e) {
            return null;
        }
        if (extractOne(RESOURCE_ROOT + MODEL, target)) {
            try {
                Files.write(ready, new byte[0]);
            } catch (IOException ignored) {
                // 标记写入失败不影响本次使用
            }
            return target;
        }
        return null;
    }

    private static Path ensure(String backend, List<String> files) {
        Path dir = pickDirectory(backend);
        if (dir == null) {
            return null;
        }
        Path ready = dir.resolve(READY_MARKER);
        if (Files.exists(ready) && allPresent(dir, files)) {
            return dir; // 之前已完整解压
        }
        // 上次解压不完整：清空目录重新来，避免残留半截文件
        if (Files.exists(ready)) {
            try (var stream = Files.list(dir)) {
                for (Path p : stream.toList()) {
                    Files.deleteIfExists(p);
                }
            } catch (IOException e) {
                return null;
            }
        }
        for (String name : files) {
            Path target = dir.resolve(name);
            if (!extractOne(RESOURCE_ROOT + backend + "/" + name, target)) {
                return null;
            }
        }
        try {
            Files.write(ready, String.valueOf(files.size()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null; // 标记写不成功，下次会重新解压，安全
        }
        return dir;
    }

    private static boolean allPresent(Path dir, List<String> files) {
        for (String name : files) {
            Path p = dir.resolve(name);
            if (!Files.isRegularFile(p) || p.toFile().length() == 0) {
                return false;
            }
        }
        return true;
    }

    /** 依次尝试：当前目录内 → 系统临时目录；选第一个可创建的。 */
    private static Path pickDirectory(String backend) {
        Path local = Path.of(LOCAL_ROOT, backend).toAbsolutePath();
        Path temp = Path.of(System.getProperty("java.io.tmpdir"), TEMP_ROOT, backend);
        for (Path candidate : new Path[]{local, temp}) {
            try {
                Files.createDirectories(candidate);
                Path testFile = candidate.resolve(".write-test-" + Thread.currentThread().getId());
                Files.write(testFile, new byte[0]);
                Files.delete(testFile);
                return candidate;
            } catch (IOException e) {
                // 继续尝试下一个位置
            }
        }
        return null;
    }

    /** 资源存在时解压；目标已存在且非空则跳过（避免覆盖被进程占用的 DLL），返回是否成功。 */
    private static boolean extractOne(String resource, Path target) {
        try {
            if (Files.isRegularFile(target) && Files.size(target) > 0) {
                return true; // 已解压，不覆盖（Windows 上 exe 运行时会锁定 DLL）
            }
        } catch (IOException e) {
            return false;
        }
        try (InputStream in = EmbeddedKataGo.class.getResourceAsStream(resource)) {
            if (in == null) {
                return false;
            }
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
            return Files.size(target) > 0;
        } catch (IOException e) {
            return false;
        }
    }
}
