# Contributor / AI agent guidance

1. Canonical GitHub repository: https://github.com/darkkyoung/Minecraft_BedDefense
2. Check current main and docs/GAME_DESIGN.md before edits. Never assume a design-only mechanic is implemented.
3. This branch targets Minecraft Java 26.4 / Fabric / Java 25. Preserve version-specific branch policy; keep the 26.3 build on main.
4. The unique Spawn Bed and its HP/respawn semantics are the core design contract. No "ordinary bed replaces Spawn Bed" shortcuts.
5. Keep "bed HP damage" separate from "vanilla block crack overlay" for obstacle blocks.
6. Siege AI must respect block filters, cooldowns, and bounded per-tick costs.
7. Persist challenge state server-side; verify atomic transitions for last-respawn edge cases before calling a feature complete.
8. CI compile is necessary but does not replace in-game survival testing. Describe shipped features accurately.
9. Do not add unrestricted debug/world modification commands to release builds.

## Owner-approved development delivery policy (2026-12-14)

- A requested gameplay or launcher implementation is not complete merely because code, a draft PR, or CI artifacts exist. The default delivery target is the publicly downloadable development release for the requested Minecraft version, so the owner can test it through the normal launcher.
- Use a candidate branch for implementation if needed; after required game/server/client/Windows checks pass, integrate the tested code into the matching release branch (`mc/26.4` for 26.4; preserve unrelated version branches). Let the existing release workflow publish immutable JAR, EXE, manifest and checksum assets. Never bypass a failed release gate or overwrite an existing release.
- Verify the release is published (not draft), the correct Minecraft/mod version and commit are in its manifest, and the public download/updater verification passes. Report the exact release link, version, and whether a new launcher EXE is required. If publication is pending or fails, explicitly say that the launcher cannot yet install the change; never call a PR/artifact a deployed update.
- No extra approval is required for routine requested development releases. Keep existing worlds and unrelated Fabric installations intact. Stable releases and destructive migrations remain separate decisions.
