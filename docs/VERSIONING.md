# Version policy

- `main` retains Minecraft Java 26.3 and its existing release channel.
- `mc/26.4` targets exactly Minecraft Java 26.4, Java 25, Fabric Loader 0.20.1 and Fabric API 0.169.3+26.4. The previous JAR is not reused.
- 26.4 development publishing requires server and client GameTests, Windows runner checks, and a coherent bundle. Releases remain immutable. The public updater has a post-publication verification step; failures hide that release.
- The dual-version launcher filters mods and releases by the selected profile or independent install target. Neither the launcher nor CI migrates worlds or profile data. Real gameplay and use with other mods need PC testing.
- For subsequent official Java releases use a version-specific branch. Snapshot and RC IDs are not supported install targets.
