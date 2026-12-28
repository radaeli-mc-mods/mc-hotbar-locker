# Development and Verification

## Project layout

- `shared/` — loader-independent domain rules (`HotbarLocker`, `HotbarLockState`, `ReplacementPlanner`), shared animation timeline/geometry (`LockAnimation`), `en_us`/`pt_br` language resources, and pure JUnit 5 unit tests (`:shared:test`).
- `targets/<mc>/` — self-contained per-Minecraft-version multi-loader Gradle builds:
  - `targets/1.20.1/` (Java 17, Gradle 8.11.1): `forge`, `fabric`
  - `targets/1.21.1/` (Java 21, Gradle 8.11.1): `neoforge`, `fabric`, `forge`
  - `targets/1.21.11/` (Java 21, Gradle 9.5.1): `neoforge`, `fabric`, `forge`
  - `targets/26.1.2/` (Java 25, Gradle 9.4.0): `neoforge`, `fabric`
  - `targets/26.2/` (Java 25, Gradle 9.5.1): `neoforge`, `fabric`
  - `targets/26.3/` (Java 25, Gradle 9.6.0): `neoforge`, `fabric`
- `gradle/target-conventions.gradle` — shared convention script expanding metadata and wiring Java toolchains/sourcesJar.
- `.github/mod-pipeline.json` — canonical 14-target matrix driving the root Gradle coordinator and CI checks.
- `tools/check_jar.py` — validates every production JAR (`hotbarlocker-<mod_version>+<mc>-<loader>.jar`) for exact naming, expanded metadata, split common/client Mixin configurations, Forge 1.20.1 refmap & reobfuscation, zero client bytecode leakage in server/common classes, translation keys, Java class-file major version, and absence of test/other-loader classes.

## Coordinator tasks

Run from the repository root (`JAVA_HOME` pointing to JDK 25):

```powershell
.\gradlew.bat buildAll --no-daemon --no-parallel --console=plain
.\gradlew.bat verifyAll --no-daemon --no-parallel --console=plain
```

Per-target tasks derived from `.github/mod-pipeline.json`:

- `build-<target-id>` (builds the target JAR)
- `ci-<target-id>` (builds, runs configured GameTest / dedicated-server smoke checks, and validates the JAR with `tools/check_jar.py`)
- `verifyForge1201` (runs `ci-forge-1.20.1` plus real Create 0.5.1.j and 6.0.9 GameTest validation and client validation smoke)

## Create compatibility validation matrix

| Target | Create Compat | Status |
|---|---|---|
| `forge-1.20.1` | `ToolboxEquipPacket1201Mixin` (`@Pseudo`) | Validated automatically with real Create `0.5.1.j` and `6.0.9` via `-PcreateValidationVersion` and `:forge:runGameTestServer`. |
| `neoforge-1.21.1`, `fabric-1.21.1`, `forge-1.21.1` | `ToolboxEquipPacketMixin` (`@Pseudo`) | Declared in `hotbarlocker.mixins.json`; loads safely without Create; live Create Toolbox testing remains manual. |
| `neoforge-1.21.11`, `fabric-1.21.11`, `forge-1.21.11` | Not bundled | No official Create build for Minecraft `1.21.11`. |
| `fabric-1.20.1` | Not bundled | Create Fabric `1.20.1` depends on external Devos/Porting-Lib Maven repos and is omitted rather than shipping an untested mixin. |
| `neoforge-26.1.2`, `fabric-26.1.2`, `neoforge-26.2`, `fabric-26.2`, `neoforge-26.3`, `fabric-26.3` | Not bundled | No compatible Create build for Minecraft `26.x`. |

## Minecraft 1.21.11 notes

- 1.21.11 shares `Identifier`, `KeyMapping.Category`, `ValueInput`/`ValueOutput` and `Inventory#addAndPickItem` with the 26.x line, but still uses `GuiGraphics`, `Gui#renderItemHotbar`, `ClickType` and Java 21. It therefore has its own version sources.
- Forge 61 needs ForgeGradle 7 and EventBus 7. The first Forge build prepares Minecraft locally and can take several minutes. `org.gradle.configureondemand` keeps that setup out of the Fabric and NeoForge builds.
- `HotbarLockerScenarios` runs on every loader and adds scenarios for the 1.21.11 pick packets, toggle feedback packets and stored-mask handling. `Minecraft12111ArtifactTest` checks each production JAR, including Fabric's remapped Mixin targets.
- `runClientSmoke` drives a real client through `ClientValidation`: key binding, packets, HUD pixels, pick block, Creative clear, dimension change, respawn and world reload. It needs a display, so it is not part of `verifyAll`:

```powershell
cd targets/1.21.11
.\gradlew.bat :neoforge:runClientSmoke
.\gradlew.bat :fabric:runClientSmoke
.\gradlew.bat :forge:runClientSmoke
```

Results are written to `<loader>/build/client-smoke/result.txt`, with screenshots next to it.

## Automated vs. manual verification

- **Automated (`verifyAll`):** `:shared:test` JUnit suite, Forge `1.20.1` JUnit + `runGameTestServer` + `runClientSmoke`, Fabric `1.20.1`/`26.1.2`/`26.2`/`26.3` `runGametest`, the `1.21.11` artifact JUnit suite and GameTests on all three loaders, NeoForge `1.21.11`/`26.1.2`/`26.2`/`26.3` `runGameTestServer` + `runServerSmoke`, NeoForge `1.21.1` `runServerSmoke`, and `tools/check_jar.py` across all 14 targets.
- **Manual in-game acceptance checklist:**
  - Verify **Toggle hotbar slot lock** starts unbound (`None` / `Not Bound`) and can be bound/remapped in **Options → Controls → Key Binds**, especially on **Minecraft 26.3** (SDL keyboard backend).
  - Verify lock/unlock gold frame trace animation, padlock settle animation, and selected-slot gold outline/tint across `1.20.1`, `1.21.1`, `1.21.11`, `26.1.2`, `26.2` (`HudMixin`), and `26.3` (`HudMixin` + `RenderPearl`), plus different GUI scales.
  - Verify distinct lock/unlock sounds and actionbar/overlay translations in `en_us` and `pt_br`.
  - Verify Creative Shift-click clear preserves locked hotbar slots, Creative/Survival pick block visually syncs, and lock masks sync across multiplayer login/dimension change/respawn.
