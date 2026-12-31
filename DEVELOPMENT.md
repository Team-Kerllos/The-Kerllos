# 开发指南

本文档包含 The Kerllos 的版本信息、开发环境配置与目录结构。模组的简介与许可信息见 [README](README.md)。

## 版本

- 模组版本: **0.1.0**（Beta）
- Minecraft: **1.20.1**
- Forge: **47.3.0**
- Java: **JDK 17**
- Gradle Wrapper: **8.8**
- 模组 ID: `thekerllos`

## Windows 开发环境（PowerShell）

安装 JDK 17 后，把 `JAVA_HOME` 指向 JDK 的**根目录**，而不是 `bin` 目录或 `java.exe`。本机 Java 17 位于 `D:\bin`，因此 JDK 根目录是 `D:\`；其他电脑请替换成自己的 JDK 17 安装目录。

```powershell
$env:JAVA_HOME = 'D:\'  # 本机示例，请替换为你的 JDK 17 根目录
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat --version
.\gradlew.bat clean build
.\gradlew.bat runClient
```

首次构建会下载 Gradle、Forge 与 Minecraft 依赖，需要联网。Java 不会自动使用 Windows 系统代理，如果直连超时，请只在当前终端临时设置代理（端口换成你自己的代理端口，本机当前使用 `127.0.0.1:7890`）：

```powershell
$env:JAVA_TOOL_OPTIONS = '-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.nonProxyHosts=localhost|127.*'
```

直连正常的网络无需上述设置；在当前终端移除该设置可运行 `Remove-Item Env:JAVA_TOOL_OPTIONS`。

如需使用**Minecraft 游戏资源**的第三方国内镜像（例如首次 `runClient` 时），有一个可选的 Gradle 参数，只切换 ForgeGradle 的 `downloadAssets` 任务；Mojang 的资源索引和其他依赖仓库仍保持官方地址。不带该参数时默认使用 Minecraft 官方资源服务器：

```powershell
.\gradlew.bat runClient '-PminecraftAssetsRepository=https://bmclapi2.bangbang93.com/assets/'
```

该镜像并非 Mojang 官方运营；ForgeGradle 会对缓存资源校验哈希。镜像不可用时去掉参数，配合上面的代理走官方源即可。镜像服务说明见 [BMCLAPI](https://github.com/bangbang93/openbmclapi)。

构建产物 jar 输出到 `build/libs/`。开发客户端使用 `run/` 目录，关闭游戏窗口即结束 `runClient`。`runServer` 同样可用，运行前需自行接受 Minecraft EULA。

### 强制前置依赖（LDLib2 / Lodestone / Kotlin for Forge，仅本机步骤）

`mods.toml` 已将 **Kotlin for Forge**（`kotlinforforge`，`[4.11.0,)`）、**LDLib2**（`ldlib2`，`[2.2,2.3)`）与 **Lodestone**（`lodestone`，`[1.20.1-1.6.4,1.20.1-1.7)`）设为**强制前置**；`build.gradle` 通过 `fg.deobf` 引用 LDLib2 与 Lodestone，并在开发/GameTest 运行时加载 `kotlinforforge`（Patchouli 仅作可选软联动，不作为依赖声明）。Modrinth/CurseForge 分发的生产 jar 为 SRG 命名，当前本机做法是把三个 jar 装进 `mavenLocal`。**新环境/CI 构建前必须安装一次**（jar 可从测试实例 `mods/` 目录取出）：

```powershell
# 1. LDLib2 2.2.41
mvn install:install-file -Dfile="ldlib2-forge-1.20.1-2.2.41.jar" `
  -DgroupId=maven.modrinth -DartifactId=ldlib2 -Dversion=2.2.41 `
  -Dpackaging=jar -DgeneratePom=true

# 2. Lodestone 1.20.1-1.6.4.1
mvn install:install-file -Dfile="lodestone-1.20.1-1.6.4.1.jar" `
  -DgroupId=team.lodestar.lodestone -DartifactId=lodestone -Dversion=1.20.1-1.6.4.1 `
  -Dpackaging=jar -DgeneratePom=true

# 3. Kotlin for Forge 4.11.0（LDLib2 运行时依赖）
mvn install:install-file -Dfile="kotlinforforge-4.11.0-all.jar" `
  -DgroupId=thedarkcolour -DartifactId=kotlinforforge -Dversion=4.11.0 `
  -Dpackaging=jar -DgeneratePom=true
```

完成后 `gradlew build` 与 `gradlew runGameTestServer` 即可离线解析并真实加载强制前置。

Linux/macOS 请自行配置 JDK 17，并使用 `./gradlew` 代替。

## 指令

本模组所有指令的用法集中在 [指令文档](docs/command.md)；目前包含 `/mana` 的完整说明（变量、配置、子命令、天赋与返回值）。

## 机制说明

- [当前生存发展流程](docs/survival-progression.md)：从开荒到三系仪式、衍构装配与魔导典的完整生存进度与当前缺口。
- [原初徽章](docs/primal-badge.md)：一次性资质判定道具的重铸规则、失败爆炸与天赋状态。
- [装备魔力消耗与上限系统](docs/equipment-mana.md)：玩家四系总上限、自然恢复、各武器耗魔与配置项。
- [魔力守恒](docs/mana-conservation.md)：全链路工作台、熔炉、高炉、切石、富集池与仪式守恒规则。
- [富集系统](docs/enrichment-system.md)：本源富集池储液、掉落物转化、各类催化反应与黑名单。
- [荧红悬浊液](docs/redglow-suspension.md)：流体、本源镶晶炼药锅投水转化、连锁结晶与萤红混合粉。
- [本源树与源质果](docs/source-tree.md)：1×1 / 2×2 树形参数、源质果再生、果汁、本源木套与防误枯萎。
- [异构蜜脾](docs/isomeric-honeycomb.md)：自然蜂巢全局战利品修改器与首保规则。
- [虚无机器与灵魂献祭](docs/void-machines.md)：虚无储罐、献祭台物理脉冲、3×2×3 献祭法阵与虚无沙。
- [虚无与本源仪式阵](docs/void-ritual-array.md)：两套仪式阵结构门禁、LDLib2 界面、顶部特效与引力法杖自动搭阵。
- [仪式合成](docs/ritual-crafting.md)：本源/虚无仪式全套配方、营火摄魂与高炉煅烧。
- [衍构解离与储运](docs/dissociator.md)：双辊解离机、结晶融合、储罐/单元、萤红粉线与衍构接口自动储运。
- [衍构装配阵](docs/construct-assembly.md)：15×13×15 装配阵结构、八核供魔正式装配配方与粒子打印。
- [蚀刻系统](docs/etching-system.md)：三相/四相蚀刻台、4×4 棋盘五档刻印、无序系列、聚魔水晶扩容与砂轮洗净。
- [第四态保密机制](docs/fourth-state.md)：第四态物品标签、玩家标记、JEI 隐藏、悬浮窗乱码与魔导典双态封面。
- [物品自定义悬浮窗](docs/item-tooltip.md)：逐字符流光数值、武器霓虹边框与 Modern UI 兼容实现。

## 回归测试

```powershell
.\gradlew.bat build runGameTestServer --offline
```

GameTest 使用独立的 `run-gametest/` 世界，当前包含 **135 项**服务端行为与序列化回归测试，真实加载 LDLib2、Kotlin for Forge 与 Lodestone；测试源码和结构资源不会进入发布 JAR，完整说明见 [物品能力回归测试](src/gametest/RUNNING.md)。客户端视觉与真实多人性能仍需单独验收。

## 目录结构

- `src/main/java/io/github/andrewnovkerllos/thekerllos/`：Java 代码
- `src/main/resources/META-INF/mods.toml`：Forge 模组元数据
- `src/main/resources/pack.mcmeta`：资源包描述
- `src/main/resources/assets/thekerllos/`：贴图、模型、语言文件
- `src/main/resources/data/thekerllos/`：配方、战利品等数据
- `gradle.properties`：模组标识与依赖版本
- `build.gradle`：构建与开发运行配置
