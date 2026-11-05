# The Kerllos

A Minecraft Forge 1.20.1 mod by AndrewNovKerllos.

## Project status

A minimal mod entry point, ready for feature development. The MDK's example blocks,
items, creative tab, and example configuration have been removed. No gameplay
content is included yet.

## Versions

- Minecraft: **1.20.1**
- Forge: **47.3.0**
- Java: **JDK 17**
- Gradle wrapper: **8.8**
- Mod ID: `thekerllos`

## Development on Windows (PowerShell)

Install a JDK 17 and set `JAVA_HOME` to its **root directory**, not `bin` or
`java.exe`. On this development machine the root is `D:\` (its Java executables
are in `D:\bin`); on other machines substitute the JDK 17 installation directory.

```powershell
$env:JAVA_HOME = 'D:\'  # Example for this computer; replace with your JDK 17 root
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat --version
.\gradlew.bat clean build
.\gradlew.bat runClient
```

The first build downloads Gradle, Forge, and Minecraft dependencies and requires
network access. Java does not automatically use the Windows HTTP proxy. If direct
connections time out, set a proxy **only for the current terminal**, using the port
of your own running proxy (this machine currently uses `127.0.0.1:7890`):

```powershell
$env:JAVA_TOOL_OPTIONS = '-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.nonProxyHosts=localhost|127.*'
```

This setting is not required on networks with working direct access. To remove it
from the current terminal, run `Remove-Item Env:JAVA_TOOL_OPTIONS`.

For a third-party Chinese mirror of **Minecraft asset objects** (e.g. the first
`runClient`), an optional Gradle property switches only ForgeGradle's `downloadAssets`
task; Mojang's asset index and other dependency repositories keep their original
URLs. The default without this flag is the official Minecraft asset server:

```powershell
.\gradlew.bat runClient '-PminecraftAssetsRepository=https://bmclapi2.bangbang93.com/assets/'
```

The mirror is not operated by Mojang; ForgeGradle verifies cached asset hashes.
If the mirror is unavailable, omit the flag and use the official server with
an optional local proxy as shown above. [BMCLAPI](https://github.com/bangbang93/openbmclapi)
documents its service.

Output jars are written to `build/libs/`. The development client uses `run/`;
close its window to finish `runClient`. `runServer` is also available
and requires accepting Minecraft's EULA yourself before running a server.

On Linux/macOS, configure your own JDK 17 installation and use `./gradlew` instead.

## Layout

- `src/main/java/io/github/andrewnovkerllos/thekerllos/`: Java code.
- `src/main/resources/META-INF/mods.toml`: Forge mod metadata.
- `src/main/resources/pack.mcmeta`: Resource pack metadata.
- `gradle.properties`: Mod identity and dependency versions.
- `build.gradle`: Build and development run configuration.

Future assets belong under `src/main/resources/assets/thekerllos/`; recipes, loot
and other data belong under `src/main/resources/data/thekerllos/`.

## License and third-party notices

The Kerllos's original mod code and documentation are licensed under the
[MIT License](LICENSE), © 2026 AndrewNovKerllos. The mod jar includes a copy at
`META-INF/licenses/thekerllos-LICENSE.txt`, and Forge's mod metadata also says
`MIT`. Anyone redistributing a copy or substantial portion must keep the MIT
copyright and license notice.

The [third-party notices](THIRD_PARTY_NOTICES.md) retain the
[Forge MDK license](third_party/forge/LICENSE.txt) and
[Forge credits](third_party/forge/CREDITS.txt) **separately**, and identify
Gradle Wrapper and Minecraft dependencies. They do not make this mod's original
code LGPL, nor relicense Forge, Minecraft, MCP data, or other people's work as MIT. If future
features include third-party code or assets, verify their terms and preserve
all required attributions before redistributing them.

Local tool memory, build outputs, IDE configuration, and game run directories must
not be committed.
