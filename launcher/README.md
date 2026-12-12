# Bed Defense Launcher — 26.3 and 26.4

Download a Windows x64 `BedDefense-Setup.exe` from the [26.4 development release list](https://github.com/darkkyoung/Minecraft_BedDefense/releases). The original 26.3 launcher only searches the 26.3 channel. Download this dual-version EXE once for 26.4 support.

- **기존 Fabric에 설치** selects an existing 26.3 or 26.4 Fabric profile. The official profile and installed Loader/API are left alone. Check the actual game folder. Distinct Minecraft versions may not share the same folder. Each version gets its own compatible Bed Defense JAR, and incompatible metadata blocks installation.
- **처음 사용자 권장** creates an independent instance and profile for the selected Minecraft version. Run that vanilla version in the official launcher once and close it first. The 26.3 and 26.4 folders are separate. There is no automatic world migration.
- **업데이트 조회** looks up a version-matched mod. **런처 업데이트** is separately checked against the 26.4 launcher channel, even if a 26.3 profile is selected.
- If an installation is interrupted, reopen the launcher, reselect the same profile/version and use **업데이트 조회** to recover. Existing local game data and other mods aren't overwritten.

## 26.4 acceptance

Run the published EXE first on Windows 11 x64 in a disposable Minecraft setup. Check existing 26.3 and 26.4 selection, both independent instances, wrong-version rejection and that the 26.3 environment stays intact. Check initial game startup, the first raid, HUD, recovery beacon beam and both restoration stages in a new 26.4 world.

Automated fixtures and GameTests are not manual gameplay acceptance. See the [detailed test coverage](../docs/TESTING.md) and [26.3 installer troubleshooting](https://github.com/darkkyoung/Minecraft_BedDefense/blob/main/launcher/README.md).
