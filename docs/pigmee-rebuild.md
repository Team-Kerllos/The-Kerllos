# Beta 0.1.0 普通猪咪修改与重建

[发行页](https://github.com/Team-Kerllos/The-Kerllos/releases/tag/v0.1.0-beta)的 `thekerllos-0.1.0-source.zip` 含许可修订版的完整项目源码、资源、构建脚本和 Gradle Wrapper。GitHub 自动生成的标签源码对应首次发行，适用于原始 JAR。两版均可按下列步骤重建。

1. 解压源码，安装 JDK 17 与 Apache Maven，设置 JAVA_HOME。首次构建需要联网。在各项目发布页下载 Minecraft 1.20.1 Forge 版 [LDLib2](https://modrinth.com/mod/ldlib2) 2.2.41、[Lodestone](https://www.curseforge.com/minecraft/mc-mods/lodestone) 1.20.1-1.6.4.1、[Kotlin for Forge](https://www.curseforge.com/minecraft/mc-mods/kotlin-for-forge) 4.11.0。按 DEVELOPMENT.md 的三个 Maven 命令安装至本地仓库，文件名按实际下载路径填写。Forge、JEI 和 Jade 由 Gradle 解析。
2. 从项目根目录进入 `src/main/java/io/github/andrewnovkerllos/thekerllos/`，修改或替换 `pigmee/` 和 `client/pigmee/`，保持注册接口兼容或同步修改调用处。美术资源位于 `src/main/resources/assets/thekerllos/`，搜索 `pigmee_fumo` 可定位模型、贴图和方块状态。掉落表在 `src/main/resources/data/thekerllos/loot_tables/blocks/`。
3. 回到项目根目录，在 Windows PowerShell 执行 `.\gradlew.bat clean build`，Linux 或 macOS 执行 `sh gradlew clean build`。缓存齐全后可追加 `--offline`。可另运行 `.\gradlew.bat runGameTestServer` 验证放置、旋转及佩戴。
4. 关闭游戏和服务端，用 `build/libs/thekerllos-0.1.0.jar` 替换两端 mods 目录中的同模组文件，保留三个运行前置。无需原作者签名或密钥。再分发时保留版权、许可及修改记录，并向接收者提供对应源码和重建条件。
