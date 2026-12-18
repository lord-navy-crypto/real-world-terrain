# RealScale Terrain

Minecraft 1.21.1 / NeoForge 21.1.x / Java 21 的实验性真实尺度地形与生态系统模组。当前源码版本为 **2.0.0-preview.2-test.13-season-bridge**；这是实验开发版本，不是 Stable 发布版。

**实验兼容分支：Seasonal Climate Bridge** — 目标为 Serene Seasons 10.1.0.9；保留原季节规则，仅在指定天气作用域中修正 Extended 的海拔温度，Climate Inspector 尝试读取共同季节时钟。当前仅为候选，需实际客户端及服务端验证。参见 [兼容设计](docs/SERENE_SEASONS_BRIDGE.md)。

本仓库正在进行一次统一架构整合。目标是把地形、生态、维度、结构、可视化和性能系统放入一致的产品结构，而不是继续增加互相重复的预设和配置入口。

**独立实验预设：Extended Terrain（扩展地形）** — 新世界专用，维度范围 Y=-2032 至 2031（4064 格）；海平面下移至 -1905，保留 127 格海下高度，新增 1968 格供地表高差及天空使用，并保留原有三界、相对矿物高度和当地地表以下的洞穴生态，不生成天空岛。该预设不自动替换旧存档，尚需真实世界验证。详见 [设计及验证说明](docs/EXTENDED_TERRAIN.md)。

**共享兼容层（两个公开预设）** — 新建 Natural Automate 和 Extended Terrain 均禁用天空岛，原生外部群系优先；合适候选齐全时，第三方 / 原版 / RealScale 地区选择权重为 40 / 30 / 30。支持可追加的数据包群系标签，原有结构、矿物及维度注册保持有效；具体第三方模组仍需运行验证。详见 [兼容接口和验证矩阵](docs/TERRAIN_FIRST_BIOME_COMPATIBILITY.md)。

## 当前新世界菜单

`normal` 与 `extended` 世界类型菜单现在都提供 **两个 RealScale 选项**：

1. **Natural Automate Three Realms** — 统一地形与生态预设，保留现有高度和行为。
2. **Extended Terrain** — 可选 4064 格高度范围，高山高差、洞穴及矿物兼容实验。

Natural Automate 以经过平滑处理的 Natural 地形信号为基线，将 Alpine、Glacial、Canyon、Volcanic、Karst 和 Dune 六种拟合形态作为内部计算核。系统依据区域地质先验、温度、湿度和局部地形适宜性自动分配权重，在适合的区域叠加相应地貌，在过渡区平滑混合，在不适合的区域精确保留 Natural 基线。基础大型洞穴与 Cave Exploration V2 的环形洞室、附属洞室和多层连接网络也已进入这一默认生成引擎。为保护旧存档，新的公开世界预设使用独立的 `natural_automate_v2` 噪声设置 ID；旧的 `natural_automate` 注册 ID 保持原样，已有世界不会因为升级而自动切换洞穴结构。普通玩家不再需要在六种地貌或 Natural 之间手动选择。Extended Terrain 是独立的高度扩展选项。

Natural 基线和六个独立拟合预设的 JSON / registry ID 仍保留在 JAR 中，供兼容性、受控 QA 和开发对照使用；它们不再作为普通新世界菜单选项。隐藏独立预设不等于删除六种算法：六个拟合核仍由 Natural Automate 调用。

**USGS Big Sur / Big Sur v2 仍按此前决定从普通新世界菜单中移除。** 实测地形资源和内部配置继续保留，用于兼容、数据导入和受控实验；不要将其误认为当前公开菜单选项。USGS 3DEP 数据导入是离线、可选流程，不代表整个世界都是实测地形。

## 核心系统

- **Terrain Engine：** Realism MAX、Terrain Archetype、DEM、山脉起伏、侵蚀、地层和河流地形。
- **Ecology Engine：** Natural Ecotones、Sky Ocean、Sky Islands、Cave Depth Habitats、海洋和洞穴生态、可选 Geological Wonders。
- **World Systems：** 扩展 Overworld 洞穴、Grand Nether / End、隐藏实验预设中的可选天空岛、结构密度包、100 结构建筑库和可选水上载具。
- **RealScale Studio：** 统一 Terrain Lab、Climate Inspector 与 Performance Studio；World Atlas 已从当前产品中移除。
- **Performance：** 世界生成采样、缓存诊断、客户端帧间隔和可选区块上传节流。
- **Compatibility：** 可选 Distant Horizons / Chunky 兼容钩子及外部客户端视觉工具。

完整 41 个世界预设的公开、隐藏和历史分类见 [Preset Catalog](docs/PRESET_CATALOG.json)。详细功能清单、状态分级、冲突判断和最终整合路线见 [Unified Feature Consolidation](docs/UNIFIED_FEATURE_CONSOLIDATION.md)。

## 当前可视化状态

这些功能已经存在，但尚未整合成统一工作台：

- **Terrain Lab：** 只提供 Natural Automate 的玩家配置入口，支持自适应六种拟合地貌、地形起伏和 1:20 气候配置。旧版 Landscape / Alpine / Canyon 混合噪声配置及导出兼容仍保留在内部，不再作为普通玩家可选模式。尚无实时地形预览。
- **World Atlas：** 已移除，不再扫描本地存档。
- **Geographic Climate Inspector：** 只读显示当前坐标的 1:20 地理纬度、虚拟太阳季节、日照和高度温度估算；不是实时天气模拟。
- **Performance Studio：** 已提供四种性能配置、缓存容量管理、FPS/帧间隔、区块上传队列和 JVM 堆内存遥测。

这些能力现在通过统一的 **RealScale Studio** 入口访问，但尚未成为一个完整的实时 3D 工作台。不能把尚未实现的实时预览或完整地形热力图描述成现有功能。

## Optional architecture library

主模组包含可选的 100 结构建筑库。新世界创建时可在 Data Packs 中启用；它不是强制加入所有世界的功能。结构密度包之间有互斥限制，创建世界前应只选择一套适用的 Overworld 密度配置。

## Distant Horizons / Chunky compatibility

当前 main 在主模组中嵌入可选的 DH–Chunky 兼容钩子，针对已测试的 Distant Horizons 3.3.3 + Chunky 1.4.23 组合。历史独立 `dhchunkyguard` 插件与当前嵌入版本不应同时安装；本分支没有独立的顶层 `dh-chunky-guard/` 子项目。

World Atlas 的存档扫描和地图读取代码已从当前分支删除；没有保留替代存档扫描器。

## Repository layout

- `neoforge/` — NeoForge 主模组源码、注册、世界生成资源和客户端界面。
- `scripts/` — Terrain Lab exporter、USGS 3DEP importer、结构模板生成和开发工具。
- `qa/` — 源码完整性、数据、Anvil、世界生成和性能回归检查。
- `docs/` — 当前架构、验证范围、来源记录和历史设计。
- `assets/architecture/` — 建筑模板源素材及许可记录。
- `archive/` — 历史数据包和旧版本材料。
- `research/` — 尚未完整集成的数值地质、水文和数据导入研究原型。
- `dist/v1.1/` — 历史 v1.1 测试候选 JAR，不是当前单一 Natural Automate 菜单构建。

## Build and validation

要求 Java 21、Minecraft 1.21.1、NeoForge 21.1.x 和 Python 3。

```sh
python3 qa/verify_repository.py
cd neoforge
gradle --no-daemon build
```

**当前验证状态：** 本分支的单一 Natural Automate 入口、六核融合、默认 Cave Exploration V2、Legacy 配置迁移和服务器验收均纳入自动检查。此版本仍是实验性候选，不应标记为 Stable；客户端 FPS、特定光影与所有外部模组组合仍需真实客户端 A/B 验证。

不要在已有世界上替换生成器配置。创建新世界测试前备份实例，并且不要同时安装多个 RealScale 主模组 JAR。

## Version and licensing

当前源码版本以 `neoforge/build.gradle` 和 `META-INF/neoforge.mods.toml` 为准；更新记录见 [CHANGELOG](neoforge/CHANGELOG.md)。历史恢复状态见 [VERSIONS](docs/VERSIONS.md)。

原始源码没有明确的开源许可授权，本次没有擅自补成 MIT。请阅读 [LICENSE](LICENSE) 和 [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES.md)。
