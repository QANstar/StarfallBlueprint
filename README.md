# 星落蓝图 · Starfall Blueprint

**Minecraft 1.21.1 · NeoForge 21.1.228+ · Java 21 · 当前版本：`0.2.0`（开发原型）**

一款围绕探索、工业制造、阵营科技与灾后重建展开的 Minecraft 模组。从赤钛与灰硼起步，勘探陨相矿脉，搭建营地与自动化产线，并逐步解锁工程机甲、模块化战甲、轨道航空与超能力体系。

> **开发范围说明**：本模组专注探索、工业制造与科技玩法，可独立游玩，**不包含剧情任务、剧情 NPC、对话演出与剧情阵营关系**（由另行开发的独立剧情模组负责，详见 [本模组开发范围](docs/dev/SCOPE.md)）。澄海星与林海联盟及其月络相关内容目前仅作预留停用，待未来官方维度更新适配后再实装。

---

## 核心内容

[无线物流、信号地库与夜巡太刀指南](docs/guides/NIGHTWATCH.md) · 包含端口接线、地牢定位与按组件变化的搓招表。

### 1. 基础工业与自动化
- **矿物与材料起步**：主世界地下生成赤钛、灰硼与带品位属性的陨相矿脉（支持时运增产提品）；通过普通熔炉、统一整备台与合金混料炉逐步建立结构与电控材料体系。
- **加工与循环产线**：
  - **自动合成台**：支持样品槽选配方与九宫格预览，直接汇总库存连续生产。
  - **地脉共振仪**：支持 34 种原版基底（基础 5 种，安装广谱共振组件后开放其余 29 种），保留基底持续产出石材与矿物。
  - **相核凝矿阵**：2×2×2 多方块结构，搭配陨相/赤钛/灰硼专用基底循环凝结模组原矿。
  - **植物培养机 & 混凝土产线**：支持 88 种原版植物样本循环培养，以及 16 色混凝土全自动硬化流水线。
  - **特殊加工与统一升级**：包含 5 种特殊加工设备，加工机共用左侧按需扩展升级栏（通用提速、省能接头等）。
- **能源、物流与蓝图施工**：支持余烬多燃料、风力、水轮、光伏、熔流与地热发电；自动连接的细电缆/水管/物品导管；**蓝图施工器**支持测绘、材料清单预检、一键施工及蓝图文件导入导出。

### 2. 贝斯特工务与三机甲
- **轻型工程装备**：轻型装配台、轻型助力骨架（含跨步组件）、工程钻切器、便携整备包与工务诊断器。
- **水神计划三机**：**涓流工程机**、**激湍战斗机**与**归海全能机**均可在工务装配台独立制造，采用双足机动与耗能推进飞行，支持涉水与 F5 自由切换第一/第三人称视角。
- **终端与交互**：提供统一「机甲终端」（3D 预览、8 硬件槽拖放换装、强化组件、9/18/27 格实时货舱、一键整备/收纳）、快捷栏自定义与装备轮盘、立体光束与音效，以及高速充能与 3×3 维护平台。

### 3. 岭川黑狗战甲
- 提供层相晶/层相合金、5 种 2×2×2 专用机器与全窗口可缩放/拖动的研发画布。
- 模块化战甲采用 **24 种分级基底/核心 + 13 种可独立拆回的功能组件**（含追猎蜂群飞弹），配真实立体装甲模型、挂载外观与夜巡武装腕表。

### 4. 海岬轨道与航空
- 包含回声无线输能塔、织星装配台、天阶发射台、环港调度台与领航者终端，支持 4 类可重复发射卫星与 **HF-01 海隼战斗机**。
- 配套火药与航空弹药自动化产线（导弹、炸弹、集束导弹及飞机状态换弹界面），支持基于原版队伍的共享卫星发射、升级与调用。

### 5. 白湾自治邦超能力
- 在能力激发机选择**空间系**（含远程穿行视角「游离视界」）或**电系**技能树进行学习与训练，最多同时装配四项能力；可通过辅助计算单元、自空域设备与卫星终端叠加算力。

### 6. 图解说明书、个人设置与 JEI 适配
- **无科技树前置锁定**：物品制造、装配、装备使用与机甲驾驶不再要求先解锁科技树，仍遵循对应配方材料、机器、电量与装配条件；成长节点保留为图解说明书参考。
- **全窗口制作说明书**：首次登录自动发放「星落蓝图 · 制作说明书」（亦可从背包入口随时打开），支持分类浏览、搜索与交互式九宫格配方图。
- **个人设置**：说明书顶部提供「超能力破坏方块」与「黑狗战甲能力破坏方块」独立开关，仅对本人能力生效，死亡与重进后保留。
- **JEI 配方查询**：完整适配普通合成、工业加工、特殊强化、培养/凝矿、黑狗部件与机甲/轨道装配；JEI 为客户端可选依赖（当前验证版本 `19.27.0.340`）。

---

## 视觉预览

![星落蓝图重绘物品图标精选](docs/images/art-preview.png)

![星落蓝图重制工业机器与设施模型](docs/images/industrial-redesign.png)

---

## 快速开始

### 运行环境
- **Minecraft**：`1.21.1`
- **NeoForge**：`21.1.228` 或更高的 `21.1.x` 版本（加载范围 `[21.1.228, 21.2)`）
- **Java**：`Java 21`
- **前置模组**：无必需前置；推荐在客户端安装 **JEI `19.27+`** 方便查询配方（联机时本模组需客户端与服务端同时安装）

### 生存起步
1. 首次进入世界会自动获得「星落蓝图 · 制作说明书」（亦可用纸与圆石合成营地手册，或从背包入口打开）。
2. 使用铁镐采集地下**赤钛**与**灰硼**，先通过熔炉制取辅料并制作基础工坊与探索装备。
3. 采集主世界地下**陨相矿脉**，搭建整备台、供水与发电设备，逐步向自动化产线、机甲、战甲、轨道与超能力阶段推进。

### 从源码构建
需要安装 **JDK 21**，首次构建需联网下载依赖：

```powershell
# 构建模组 JAR（输出至 build/libs/starfall_blueprint-0.2.0.jar）
.\gradlew.bat build

# 启动开发环境客户端 / 服务端
.\gradlew.bat runClient
.\gradlew.bat runServer

# 运行服务端 GameTest 自动化测试
.\gradlew.bat runGameTestServer
```

> Linux / macOS 请使用 `sh gradlew <task>`。资源文件已随仓库提交，常规构建无需 Python；如需重新生成或校验美术/数据资源，详见 [玩法、配方与构建指南](docs/dev/PROJECT_DETAILS.md)。

---

## 文档导航

完整分类目录见 [docs/README.md](docs/README.md)：

### 开发与总览（`docs/dev/`）
- [本模组开发范围](docs/dev/SCOPE.md) — 本体与独立剧情模组的职责边界
- [玩法、配方与构建指南](docs/dev/PROJECT_DETAILS.md) — 生存起步、设备机制与本地构建说明
- [开发进度](docs/dev/PROGRESS.md) — 各阶段实现记录
- [实现说明](docs/dev/IMPLEMENTATION.md) — 技术机制与兼容边界
- [JEI 指南](docs/dev/JEI.md) · [制作说明书与成长面板](docs/dev/PROGRESSION.md) · [玩家模型兼容](docs/dev/PLAYER_MODEL_COMPATIBILITY.md)

### 工业与自动化（`docs/guides/industrial/`）
- [材料与制造阶段](docs/guides/industrial/MATERIAL_PROGRESSION.md) · [界面与外观改版](docs/guides/industrial/INDUSTRIAL_DESIGN.md) · [统一升级面板](docs/guides/industrial/MACHINE_UPGRADES.md)
- [统一整备台](docs/guides/industrial/UNIFIED_PREPARATION.md) · [自动合成台](docs/guides/industrial/AUTOMATIC_CRAFTING.md) · [特殊加工设备](docs/guides/industrial/SPECIAL_PROCESSING.md)
- [共振与凝矿](docs/guides/industrial/RESONANCE_BASES.md) · [能源与热源利用](docs/guides/industrial/ENERGY.md) · [植物培养机](docs/guides/industrial/PLANT_CULTIVATION.md) · [混凝土流水线](docs/guides/industrial/CONCRETE_PRODUCTION.md)
- [蓝图施工器与文件分享](docs/guides/industrial/CONSTRUCTION_BLUEPRINTS.md) · [军需产线指南](docs/guides/industrial/AMMUNITION_PRODUCTION.md)
- [核聚变试验场](docs/guides/industrial/FUSION_TEST_SITE.md) · [贝斯特重核聚变堆搭建指南](docs/guides/industrial/HEAVY_FUSION_REACTOR.md)

### 阵营科技与能力（`docs/guides/factions/`）
- **贝斯特工务**：[三机指南](docs/guides/factions/BEST_THREE_MECHS.md) · [轻型工程指南](docs/guides/factions/BEST_ENGINEERING.md) · [水神计划路线](docs/guides/factions/BEST_WATER_GOD_PLAN.md)
- **岭川黑狗**：[黑狗战甲指南](docs/guides/factions/LINGCHUAN_BLACKDOG.md) · [追猎蜂群飞弹](docs/guides/factions/BLACKDOG_MISSILE_SWARM.md)
- **海岬轨道**：[海岬轨道与航空指南](docs/guides/factions/HAIJIA_ORBITAL.md)
- **白湾自治邦**：[超能力指南](docs/guides/factions/BAIWAN_ESPER.md)

---

## 美术与许可

本模组采用原创像素美术（方块、物品、机器模型与工业界面）。  
项目当前未声明开源许可证；代码、设定与美术资源的使用权限以权利人授权为准。
