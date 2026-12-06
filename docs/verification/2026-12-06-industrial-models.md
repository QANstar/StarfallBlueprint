# 基础工业模型细化验证

- 风机：约两格高的视觉模型，分段塔筒、机舱散热片、检修门、法兰和引下线；世界叶轮改为三片有厚度的旋转模型，沿用现有工业方块实体渲染器。物品展示采用独立模型缩放。
- 电力管线：绝缘护套、压环、铜芯端面；母线与配电接线盒新增独立壳体与分线标识。保留原六向连接条件与方向规则。
- 基础机器：共用底座增加紧固件和嵌条；重新生成空闲和工作状态模型。

## 验证结果

- `python -m unittest discover -s tools -p test_industrial_models.py`：4/4通过，包含全体工业模型共面重叠检查。
- `python -m unittest discover -s tools -p test_machine_motion.py`：3/3通过。
- `python tools/verify_resources.py`：1358份JSON、全部PNG及本地模型和材质引用通过。
- 已有Gradle 8.14.3运行时，使用 `--offline --gradle-user-home .gradle-home -I .tools/local-run-config.init.gradle classes jar`：编译、资源处理、JAR构建通过。输出 `build/libs/starfall_blueprint-0.1.0.jar`。保留既有ClientSetup弃用警告。
- 已生成并检查 `docs/industrial-wind-cable.png` 和 `docs/industrial-redesign.png`。组合预览覆盖直线、转角、三通、竖直分支、母线与配电盒。

本轮未启动游戏客户端；旋转动画、世界光照、四向放置及邻近建筑中的视觉表现仍需实机验收。风机仍为底部单格锚点，上方模型不增加占位与碰撞。
