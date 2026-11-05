# Third-party notices

The repository's root [MIT license](LICENSE) covers the project's original
contributions, **not** code, data, or assets owned by Minecraft, Minecraft Forge,
Gradle, or other third parties.

- **Minecraft Forge MDK:** the unmodified Forge license text and credits shipped
  with the MDK are archived in
  [third_party/forge/LICENSE.txt](third_party/forge/LICENSE.txt) and
  [third_party/forge/CREDITS.txt](third_party/forge/CREDITS.txt). Those notices
  concern Forge and its included third-party material; ordinary dependence on
  Forge does not make this mod's original code subject to the Forge LGPL.
- **Gradle Wrapper:** `gradlew`, `gradlew.bat`, and
  `gradle/wrapper/gradle-wrapper.jar` originate from the Gradle distribution.
  Gradle's licensing information is available at
  <https://gradle.org/licensing/>; the wrapper scripts contain Apache License 2.0
  copyright headers. The root MIT license does not relicense Gradle.
- **Minecraft and Mojang mappings:** Minecraft is downloaded as a build/runtime
  dependency and is not distributed in this repository. Refer to
  <https://www.minecraft.net/en-us/eula> and
  <https://github.com/MinecraftForge/MCPConfig/blob/master/Mojang.md> for their
  respective terms. The Forge MDK notices also describe limitations on MCP data
  redistribution; do not copy Forge/Minecraft/MCP source or assets into mod
  releases without checking the applicable permissions.

For each future vendored library, code fragment, sound, image, or texture, record
its origin and applicable license here before distributing it.
