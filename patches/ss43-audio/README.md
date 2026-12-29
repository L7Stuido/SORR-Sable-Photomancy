# SS43 Photomancy 走行音 V1

[联调候选包](../../dist/sable-photomancy-1.0.27-joint-blueprint-fix.1-consist-v3.2-audio.1.jar) 基于 [consist-v3.2](../../dist/sable-photomancy-1.0.27-joint-blueprint-fix.1-consist-v3.2.jar)。游戏 mods 目录中只放一个 Photomancy JAR。候选包的 SHA-256 为 `b50aeb6354ed13b6f421771df417d7ec0d39037d3f98637a111711bce42ee3b9`。

本目录用 ASM 为指定版本补入走行音资源接口。原生单节、相机本地放置、蓝图台和手稿上传调用 DP 的 `VehicleAudioAssets.offerBlueprint`。蓝图台及手稿在服务端批准后调用 `register`。相机与工具放置成功后沿用 `ConsistService.recordSingle`。转向架的 `options.type.extra.omiya_audio_profile` 仅保存配置和资源哈希。OGG 由 DP 独立传输，缺少接口时保留原有放置流程。

## 构建与验证

在仓库根目录使用 Python 3.10+ 和 JDK 21，设置 `JAVA_HOME` 或使用 `--jdk`。提供 NeoForge 1.21.1 开发环境的编译类路径文件（UTF-8，绝对路径按系统分隔符连接，含 ASM 9.8、NeoForge 21.1.228、Sable 及其依赖）和一张含旧音效字段的原始 BP101-P 蓝图。

```text
python patches/ss43-audio/build.py --classpath-file compile-classpath.txt --legacy BP101-P.nbt
```

脚本校验 v3.2 基线，生成补丁并运行无 DP 和模拟传输测试。产物与校验报告写到本目录的 `build/`。根目录 Gradle 工程对应早期版本。

可在 Windows 追加 `--samples <走行音V1目录>`，使用其中 `候选包/` 的 DP、loco-sound 和 `样车/` 下的 Sable-Schematics、OGG，以及用户 Gradle 缓存中的 LWJGL 3.3.3 和 STB。该测试覆盖引用一致性、空缓存请求、资源校验和解码恢复。网络发送使用本地替身。
