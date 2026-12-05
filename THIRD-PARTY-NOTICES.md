# 第三方组件与素材来源清单

本文件记录项目随发行包分发的第三方代码、二进制与美术资源，以及各自的许可义务。
维护规则：**新增任何第三方依赖、贴图、音频或字体前，先在这里登记一行**，否则不要合并。

> 本清单是工程侧的合规台账，不构成法律意见。

## 一、随包分发的第三方代码与二进制

| 组件 | 位置 | 许可 | 义务 | 状态 |
|---|---|---|---|---|
| KataGo（`katago.exe`、`default_gtp.cfg`、依赖 DLL） | `src/main/resources/katago/{cpu,gpu}/` | MIT（Copyright 2025 David J Wu "lightvector"） | 分发时必须附带版权声明与许可全文 | ✅ 已附 `src/main/resources/katago/LICENSE` |
| KataGo 神经网络权重 `model.bin.gz` | `src/main/resources/katago/model.bin.gz` | 上游 README 与 LICENSE 均未单独说明权重的许可 | 需向权重下载页确认后再分发 | ⚠️ 待确认来源 |
| Scoria 国际象棋引擎 `scoria.jar` | `src/main/resources/ai/scoria.jar` | MIT（Copyright 2025 Ian Nathan Kusmiantoro） | 附带许可全文 | ✅ 已附 `LICENSE-SCORIA.txt` |
| OpenSSL 3（`libcrypto-3-x64.dll`、`libssl-3-x64.dll`） | `katago/` | Apache-2.0 | 保留声明；改动文件需标注 | ✅ 未改动，随 KataGo 二进制原样分发 |
| zlib（`libz.dll`、`z.dll`） | `katago/` | zlib License | 不得虚假标注来源 | ✅ 原样分发 |
| libzip（`libzip.dll`、`zip.dll`） | `katago/` | BSD-3-Clause | 保留版权与免责声明 | ✅ 原样分发 |
| bzip2（`bz2.dll`） | `katago/gpu/` | bzip2 License（BSD 类） | 保留声明 | ✅ 原样分发 |
| MSVC 运行库（`msvcp140*.dll`、`vcruntime140*.dll`） | `katago/` | Microsoft Visual C++ Redistributable 许可 | 只能随程序整体分发，不得单独分发、不得反向工程 | ✅ 符合 |
| JUnit 5 | `build.gradle`（仅 `testImplementation`） | EPL-2.0 / Apache-2.0 | 不进发行包 | ✅ 测试期依赖 |

运行期不存在第三方 Java 依赖：发行包只包含本项目代码 + JDK + 上述两个外部可执行程序。

## 二、美术与音频素材

| 资源 | 用途 | 来源 | 状态 |
|---|---|---|---|
| `Main_menu.png` | 大厅封面背景 | 引用图（无 PNG 元数据，无授权记录） | ⚠️ 待确认 |
| `board-background.png` | 棋盘木纹底 | 无元数据 | ⚠️ 待确认 |
| `chess/pieces/*.png`（12 张） | 国际象棋棋子 | 抠图得来（本轮已做白边处理），来源无记录 | ⚠️ 待确认 |
| 扑克牌面/牌背 | 21 点、炸金花、斗地主、德州、接龙 | `ui/CardArt` 用 Java2D 现画 | ✅ 本项目原创 |
| 棋桌、匾额、按钮、图标、棋子轮廓 | 界面 | `LobbyPanel` / `PokerPanel` / `SolitairePanel` 矢量绘制 | ✅ 本项目原创 |
| 背景音乐与音效 | 大厅/对局/洗牌/发牌/落子/倒计时 | `audio` 包现场合成（Karplus-Strong 拨弦、噪声爆发），无音频文件 | ✅ 本项目原创 |
| 字体 | 界面文字 | 只按名称引用系统字体（KaiTi、SimSun、Microsoft YaHei、Microsoft JhengHei、Segoe UI 等），不随包分发字体文件 | ✅ 无分发义务 |

## 三、代码

- 自有代码约 13 500 行，无第三方源码拷贝，无 `@author` 版权头。
- 文案（四语种共 800+ 条）为本项目撰写；棋类规则描述属事实性内容，不涉及文本版权。

## 四、数据与网络

- 无账号体系、无遥测、无统计上报、无云端接口；不收集个人信息。
- 唯一的对外链接是「GitHub」按钮打开 `https://github.com/`（当前指向站点首页）。
- 联机对局为局域网 TCP/UDP（端口 47655 / 47654），不经过第三方服务器。
- 本地写入：`java.util.prefs` 存语言偏好；KataGo 二进制与模型解压到系统临时目录；`gtp_logs/` 记录引擎通信日志（仅棋局数据）。
- 仓库内未发现任何密钥、令牌或私钥。

## 五、仍需项目方确认的事项

1. **素材授权**：三处图片没有授权记录，是当前唯一无法靠代码解决的硬缺口。
   建议替换为本项目自绘/自生成素材，或补一份可追溯的书面授权（来源、许可、作者）。
2. **KataGo 权重来源**：`model.bin.gz` 需确认来自官方发布页并核对许可。
3. **发行形态**：单机自用、局域网联机、或公开发行（境内上架需版号；含筹码下注的棋牌玩法属审核敏感项），
   不同形态对应的合规要求差别很大，需产品侧决定。

## 六、已做的加固

- KataGo 与 Scoria 的许可全文随资源打包，分发 jar 时自动带上。
- 代码内不引用第三方素材路径之外的资源；所有贴图读取失败都有纯色/矢量兜底。
