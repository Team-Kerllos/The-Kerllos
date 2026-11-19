# 开发指南

本文档包含 The Kerllos 的版本信息、开发环境配置与目录结构。模组的简介与许可信息见 [README](README.md)。

## 版本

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

### LDLib2 编译依赖（仅本机步骤）

`build.gradle` 以 `compileOnly fg.deobf("maven.modrinth:ldlib2:2.2.41")` 引用 LDLib2。Modrinth 分发的 jar 是 SRG 名生产包，`fg.deobf` 需要其位于 Gradle 可解析的仓库；当前本机的做法是把 SRG jar 装进 mavenLocal。**新环境/CI 构建前必须执行一次**（jar 可从装有 LDLib2 的测试实例 `mods/` 目录取出，或从 Modrinth 下载 `ldlib2-2.2.41.jar`）：

```powershell
# 例：jar 已放到 %TEMP%\ldlib2-2.2.41.jar
mvn install:install-file -Dfile="$env:TEMP\ldlib2-2.2.41.jar" `
  -DgroupId=maven.modrinth -DartifactId=ldlib2 -Dversion=2.2.41 `
  -Dpackaging=jar -DgeneratePom=true
```

完成后 `gradlew build` 才能解析该坐标。未装 LDLib2 时模组本体照常构建与运行（可选依赖），仅虚无仪式台相关类不注册。

Linux/macOS 请自行配置 JDK 17，并使用 `./gradlew` 代替。

## 指令

本模组所有指令的用法集中在 [指令文档](docs/command.md)；目前包含 `/mana` 的完整说明（变量、配置、子命令、天赋与返回值）。

## 机制说明

[原初徽章](docs/primal-badge.md)：一次性资质判定道具的重铸规则、失败爆炸与天赋状态。

[富集系统](docs/enrichment-system.md)：富集池的储液容量、掉落物转化规则、富集黑名单与液面映射。

[荧红悬浊液](docs/redglow-suspension.md)：材料流体的注册信息、桶与「水中粘液球 + 充能粉」转化来源。

[第四态保密机制](docs/fourth-state.md)：第四态物品标签、玩家标记与指令、JEI 隐藏与悬浮窗乱码。

## 回归测试

```powershell
.\gradlew.bat build
.\gradlew.bat runGameTestServer
```

GameTest 使用独立的 `run-gametest/` 世界，覆盖冰弹碰撞销毁、取消蓄力、连射间隔、冻结持续时间、古植之心效果与催熟、领域包序列化。测试源码和结构资源不会进入发布 JAR；完整说明见 [物品能力回归测试](src/gametest/RUNNING.md)。客户端视觉与真实多人性能仍需使用 `runClient` 单独验证。

## 目录结构

- `src/main/java/io/github/andrewnovkerllos/thekerllos/`：Java 代码
- `src/main/resources/META-INF/mods.toml`：Forge 模组元数据
- `src/main/resources/pack.mcmeta`：资源包描述
- `src/main/resources/assets/thekerllos/`：贴图、模型、语言文件
- `src/main/resources/data/thekerllos/`：配方、战利品等数据
- `gradle.properties`：模组标识与依赖版本
- `build.gradle`：构建与开发运行配置
