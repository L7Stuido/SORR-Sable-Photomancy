# Sable Photomancy

语言：[English](README.md) | 简体中文

Sable Photomancy 是围绕 Sable 子世界蓝图的独立 NeoForge 模组，提供结构捕获、胶卷保存、蓝图投影、编辑工具，以及 Create、Simulated Project 和 Synaxis 兼容功能。

## 功能

- 保存和加载 Sable sub-level 蓝图。
- 保存方块、方块实体、普通实体和 Create contraption 实体。
- 提供蓝图工具、OP 命令和开发者 API。
- 支持 Create Super Glue、Simulated Project 连接关系等兼容数据。
- Synaxis 焊接门模式：支持转轴型和滑动型焊接的两端限位、右键切换、红石切换和端点锁定。
- 门动画支持普通线性、预设贝塞尔和可编辑的自定义贝塞尔曲线。

## Synaxis 门模式

安装 Synaxis 后，先创建启用限位的转轴型或平移型焊接。在 Synaxis 焊接面板中启用“门模式”，再选择动画曲线。选择“自定义贝塞尔”时，可以直接编辑 P1/P2 的四个控制值，曲线会随焊接一起保存。

门模式运行时，右键被焊接的 B 方块会在两个限位之间切换；在 B 的控制/选取位置输入红石信号也会触发切换。B 会在每个物理子步持续锁定到当前限位，并清除速度，因此重力、加速度和工具枪大幅移动 A 都不会使 B 偏离限位。

## 依赖

必需：Minecraft `1.21.1`、NeoForge `21.1.226+`、Sable `1.1.3+`、LDLib2 `2.2.6+`。

可选兼容：Create `6.0.10+`、Simulated Project `1.1.3+`、Copycats+ `3.0.4+`、Drive By Wire `0.2.7+`、Synaxis `1.5.0+`。

Synaxis 仅作为运行时兼容依赖，源码和发布 JAR 不包含 Synaxis 本体。

## 构建

需要 JDK 21。使用仓库自带的 Gradle wrapper：

```powershell
./gradlew.bat build
```

发布 JAR 位于 `build/libs/`。

当前版本的可下载构建产物也放在 `dist/` 目录中。

## 许可证

源码使用 [MIT License](LICENSE.md)。第三方模组和本地兼容 JAR 遵循其各自许可证。

语言：[English](README.md) | 简体中文

**Capture form. Preserve memory. Project reality.**

Sable Photomancy 是一个围绕“用相机捕获建筑、以胶卷保存形态、再将蓝图投影回世界”构建的独立蓝图模组。它同时提供蓝图编辑、材料处理、放置工具，以及面向 Sable 子世界和受支持机械结构的兼容扩展。

当前公开 API 仍在演进，暂不承诺长期二进制兼容性。

## 功能

- 保存并加载 Sable sub-level 蓝图。
- 保存方块、方块实体、普通实体和 Create contraption entity。
- 提供 block mapper、entity mapper 和 global blueprint event 三类兼容扩展点。
- 提供 OP 命令保存/加载蓝图。
- 提供 LDLib2 驱动的 `sable_schematic_api:blueprint_tool` 游戏内工具。
- Create 兼容：
  - remap contraption entity 的 `Contraption.Anchor`。
  - 通过 sidecar 保存并恢复 Super Glue。
- Simulated Project 兼容：
  - 保存并恢复 swivel-bearing 与 plate 的连接关系。
  - 保存并恢复 rope-winch / rope-connector 的 rope strand。
  - 跳过临时的 launched plunger entity，避免蓝图保存无效运行态。

## 版本与依赖

必要运行依赖：

- Minecraft `1.21.1`
- NeoForge `21.1.226+`
- Sable `1.1.3+`
- LDLib2 `2.2.6+`

可选兼容依赖：

- Create `6.0.10+`
- Simulated Project `1.1.3+`
- Create: Copycats+ `3.0.4+`

只有安装对应可选 mod 时，相关兼容 mapper 和 event 才会注册。

## 使用

OP 命令：

```text
/sablebp save <pos> <radius> <name>
/sablebp load <name>
```

命令保存的蓝图位于世界目录下的 `sable_blueprints/<name>.nbt`。

游戏内工具：

```text
/give @p sable_schematic_api:blueprint_tool
```

- 手持工具左键依次选择 start / end。
- Shift + 左键清除当前选择和待加载蓝图。
- Tab 打开蓝图工具 UI。
- Save 会把选区导出为客户端本地 `Sable-Schematics/<name>.nbt`。
- 在 UI 中选择本地蓝图后，右键会把蓝图上传到服务器并放置到视线目标位置。

工具保存/加载同样要求玩家拥有 OP 权限，并且必须手持蓝图工具。

## 构建前置条件

- JDK 21。
- Git。
- Gradle wrapper 文件已随仓库提供，干净克隆后可直接使用 `./gradlew` 或 `./gradlew.bat`。
- 下载以下可选兼容测试 jar 到本项目的 `libs/` 目录：

```text
libs/create-aeronautics-1.1.3.jar
libs/copycats.jar
```

这些 jar 只用于本地编译和运行可选兼容代码。它们不是本项目源码的一部分，也不应被打包进本项目发布 jar。

构建：

```powershell
./gradlew.bat build
```

生成 Javadoc：

```powershell
./gradlew.bat javadoc
```

## 开发者入口

公共 API 位于：

```text
dev.rew1nd.sableschematicapi.api.blueprint
```

主要扩展点：

- `SableBlueprintBlockMapper`：修改或清理方块实体 NBT，并在加载后恢复运行态。
- `SableBlueprintEntityMapper`：修改、跳过或恢复实体 NBT。
- `SableBlueprintEvent`：为跨方块、跨实体或外部管理器状态保存 global sidecar。
- `BlueprintSaveSession` / `BlueprintPlaceSession`：提供蓝图内部引用、sub-level UUID 映射、block pos 映射和 UUID 分配。

当前开发者文档优先维护在源码 Javadoc 中，避免草案阶段的外部文档与 API 漂移。

## 已知限制

- 当前蓝图主要保存 Sable sub-level 内部内容，不把普通 root world blocks 纳入同一引用映射。
- 旋转和镜像尚未作为公开能力承诺；现有 compat 主要按整体平移处理。
- Blueprint NBT 格式当前为 v1，不支持旧的 legacy plot payload。
- 可选 mod 的 compat 依赖对应版本的运行时 NBT / API 结构，后续可能随上游变化调整。

## 许可

除非另有说明，本仓库源码采用 [MIT License](LICENSE.md)。

你可以在 MIT License 条款下使用、复制、修改、分发、再许可本项目源码，或将本 mod 打包到 modpack 中。请不要冒充 Sable、Sable Photomancy 或其官方兼容版本。

第三方依赖和本地 `libs/` 中的 jar 不属于本项目源码许可覆盖范围，请遵循它们各自的许可证和发布条款。
