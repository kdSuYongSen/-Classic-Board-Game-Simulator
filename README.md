# Classic Board Game Simulator · 经典棋牌模拟器

一个用 Java Swing 写的桌面棋牌合集：十几种棋类与牌类玩法、内置 AI 与专业引擎、局域网联机（含观战），界面支持简体中文 / 繁體中文 / English / Русский。

A desktop board-and-card game collection written in Java Swing: a dozen-plus games, built-in AI plus real engines, LAN multiplayer with spectating, and four UI languages.

| 麻将牌桌 | 观战视角（房间卡片显示玩家/观战人数） |
|---|---|
| ![麻将](docs/mahjong.jpg) | ![观战](docs/spectator.jpg) |

| 34 种标准牌面 | 国际象棋 |
|---|---|
| ![牌面](docs/mahjong-tiles.jpg) | ![象棋](docs/chess.jpg) |

---

## 玩法

| 类别 | 玩法 |
|---|---|
| 棋盘 | 五子棋、吃子、目数（围棋规则） |
| 象棋 | 国际象棋、中国象棋 |
| 军棋 | 翻棋、明棋、布阵 |
| 跳棋 | 中国跳棋、国际跳棋 |
| 其它 | 井字棋、飞行棋、接龙 |
| 扑克 | 21 点、炸金花、斗地主、德州扑克 |
| 麻将 | 四人中式规则：吃 / 碰 / 杠 / 胡、七对、十三幺 |

- **AI**：每种玩法都有内置 AI；棋盘类可切换到内嵌的 **KataGo**（自动识别 GPU/CPU），国际象棋可切换到内嵌的 **Scoria** 引擎。
- **界面**：牌面、棋盘、匾额、按钮全部用 Java2D 现画；音乐与音效现场合成，不依赖任何音频文件。
- **多语言**：简中 / 繁中 / 英 / 俄四套文案，键集完全对称。

## 联机

- **建房 / 加入**：支持六位房间号（局域网广播发现）或直接填 `IP:端口`，可设密码、可随时改密码。
- **安全**：握手用 X25519 协商，之后全部走 AES-256-GCM 加密帧，每条连接独立密钥与序号。
- **权威裁决**：发牌、掷骰、暗棋、麻将牌墙都在房主进程内，客人只发“意图”；隐藏信息按座位裁剪后才下发。
- **观战**：每个房间都有 6 个观战位，观战只读（服务端直接丢弃观战者的走子与动作）。
- **麻将多桌**：2~12 人，每 4 人一桌（最多 3 桌），空位由 AI 补；观战可换桌、换视角；抢牌按反应速度自动判定，右侧有“抢牌手速”榜。

## 运行

需要 **JDK 21+**（开发时用 21 编译，24 上验证通过）。

```bash
# Maven
./mvnw -B package          # 产出 target/ChessSimulator.jar
java -jar target/ChessSimulator.jar

# 或者 Gradle
./gradlew build            # 产出 build/libs/ChessSimulator.jar
```

联机默认端口 `47655`，被占用时自动改用随机端口；也可以用 `-Dgosim.roomPort=端口` 指定。

## 测试

```bash
./mvnw -B test             # 528 个用例：引擎规则、联机协议、多桌与观战、界面冒烟
```

## 目录结构

```
src/main/java/com/example/gosim/
  ai/            内置 AI、KataGo 定位与内嵌解压、引擎管理
  audio/         现场合成的音乐与音效
  chess/ checkers/ flight/ junqi/ mahjong/ poker/ solitaire/ tictactoe/
                 各玩法的规则引擎与 AI
  net/           房间服务端/客户端、加密、状态编解码、联机会话
  ui/            主窗口、各玩法面板、牌面与棋盘绘制
src/main/resources/
  i18n/          四语文案
  katago/ ai/    内嵌引擎与模型（许可见 THIRD-PARTY-NOTICES.md）
tools/           i18n 自检脚本等开发工具
```

## 已知限制

- 联机面向局域网：跨网段需要玩家之间网络可达（房间号发现依赖 UDP 广播，跨网段请直接填 IP）。
- 抢牌手速由各端本地计时上报，房主只校验动作本身；朋友局够用，比赛级防作弊需要改成服务端按到达时间折算。

## 待修复问题（上传前代码审查结论，尚未修）

以下问题来自上传前的一轮只读审查（联机协议层 + 麻将多桌与观战）。**功能可用、全量测试通过，但这些缺陷确实存在**，按严重程度列出，方便后续修复与提 issue。

| 严重度 | 问题 | 位置 |
|---|---|---|
| 高 | 加密帧的“封装”和“写出”不在同一把锁里，多线程并发发送时可能乱序；客户端发现序号倒退会直接断开 | `net/RoomServer.java`、`net/RoomClient.java` |
| 高 | 某个客户端不读数据时，房主的广播线程会阻塞在它身上，整房跟着卡住（没有写超时） | `net/RoomServer.java` |
| 高 | 麻将快照里带着随机种子，客人可以据此推算牌墙和别家手牌 | `mahjong/MahjongGame.java`（`seed` 字段） |
| 高 | 抢牌窗口还没结束时，`lastReactionMs` / `lastAction` / `passed` 已随快照下发，能看出谁已经出手 | `mahjong/MahjongAuthority.java` 的裁剪规则 |
| 高 | 玩家列表变化（有人进出）时，AI 节奏控制器可能替**真人**座位提交抢牌 | `mahjong/MahjongAutoPlayer.java`（`setAutoSeat`） |
| 高 | 观战 `sync` 在扑克 / 军棋里返回的是“客人视角”，观战能看到客人的底牌或暗棋 | `ui/MainFrame.java` 的观战分支 |
| 高 | 麻将第 2、3 桌没有“下一局”入口，一局结束后该桌卡住 | `ui/MahjongPanel.java` |
| 中 | 离开房间后，麻将面板不会恢复成可玩的单机状态（AI 停摆、手牌是占位牌） | `ui/MahjongPanel.java` 的 `setAuthority(null)` |
| 中 | 客人发来的走子由房主按“是否轮到我”过滤，但服务端已先写入历史并广播，两端可能不一致 | `net/RoomServer.java` 的 `MOVE` 分支 |
| 中 | 握手与每帧读取没有长度上限、聊天与棋谱历史没有条数上限，超长报文可能撑大内存 | `net/RoomServer.java`、`net/RoomClient.java` |
| 中 | 麻将座位换人时，新玩家会继承上一位玩家留下的手牌；观战位复用沿用上一位的桌号与视角 | `mahjong/MahjongHall.java` |
| 中 | `StateCodec` 的类名来自报文且没有白名单，理论上可被诱导写任意类的静态字段 | `net/StateCodec.java` |
| 中 | `close()` 会在调用线程上最多等 3 秒（若由界面线程调用会卡界面） | `net/RoomServer.java` |
| 低 | 房间密码明文出现在握手 `HELLO` 里，且错误次数不限 | `net/RoomServer.java` |
| 低 | 房间端口被占用时会静默改用随机端口，只按 IP 连接的客人可能连错房间 | `net/RoomServer.java`、`net/MultiplayerSession.java` |
| 低 | 观战者双击“跟随座位”的手牌会发出出牌意图（服务端会拒绝，但会触发一次全房广播） | `ui/MahjongPanel.java` |

**已确认不是缺陷**：抢牌结算不按“胡 > 杠 > 碰 > 吃”的优先级，而是纯按反应速度——这是设计要求，不是遗漏。

## 第三方组件

内嵌的 KataGo、Scoria、OpenSSL、zlib、libzip、bzip2、MSVC 运行库的来源与许可义务登记在 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)。运行期没有第三方 Java 依赖。

## 许可

MIT，见 [LICENSE](LICENSE)。
