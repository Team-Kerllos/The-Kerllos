# The Kerllos

一个由 AndrewNovKerllos 开发的 Minecraft Forge 1.20.1 模组。

## 项目状态

模组仍在开发中，目前包含冰之刃（蓄力发射冰弹）与古植之心（领域效果、农作物催熟）两件物品，并已加入凯尔洛斯创造栏。暂未发布正式版本。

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

Linux/macOS 请自行配置 JDK 17，并使用 `./gradlew` 代替。

## 目录结构

- `src/main/java/io/github/andrewnovkerllos/thekerllos/`：Java 代码
- `src/main/resources/META-INF/mods.toml`：Forge 模组元数据
- `src/main/resources/pack.mcmeta`：资源包描述
- `gradle.properties`：模组标识与依赖版本
- `build.gradle`：构建与开发运行配置

后续贴图放在 `src/main/resources/assets/thekerllos/`，配方、战利品等数据放在 `src/main/resources/data/thekerllos/`。

## 许可与第三方声明

模组的原创代码与文档采用 [MIT 许可证](LICENSE)，© 2026 AndrewNovKerllos。构建出的 jar 内附带一份许可文本（`META-INF/licenses/thekerllos-LICENSE.txt`），Forge 元数据同样标注 `MIT`。任何复制或实质性引用，都必须保留 MIT 版权与许可声明。

[第三方声明](THIRD_PARTY_NOTICES.md)单独保留了 [Forge MDK 许可证](third_party/forge/LICENSE.txt)与 [Forge 致谢](third_party/forge/CREDITS.txt)，并说明了 Gradle Wrapper 与 Minecraft 依赖的归属。它们不会使模组原创代码变为 LGPL，也不会把 Forge、Minecraft、MCP 数据或他人作品重新按 MIT 授权。未来引入第三方代码或素材时，请先核实其条款并保留所有必需的署名。

本地工具记忆、构建产物、IDE 配置与游戏运行目录均不得提交到仓库。
