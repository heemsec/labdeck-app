# Build log

## 2026-11-30 — Phase 1: Skeleton

### What was built

- Gradle Kotlin DSL project with a version catalog and the Gradle wrapper, including `gradle-wrapper.jar`.
- An empty Compose app, package `dev.heems.labdeck`, with the design-brief theme: dark by default, a light scheme, and optional Material You that cannot recolor status or error.
- `NavigationSuiteScaffold` for Dashboard, Devices, Tools, and Settings. Each screen is an empty state. Folded and tabletop windows get a bottom bar. Other windows get a rail.
- `AppContainer`, created from `LabDeckApplication` and provided to Compose.
- Manifest hard rules: `allowBackup="false"`, data-extraction rules that exclude every domain, a network security config that permits cleartext and trusts only system CAs, WebView Safe Browsing off and metrics opted out, the original four permissions, and `ACCESS_LOCAL_NETWORK`.
- `docs/DESIGN.md` and `docs/research/feasibility.md`.
- Example `app/src/main/assets/template.json` using `example.lab` and `192.168.1.x`.
- CI (`lint`, unit tests, and `assembleDebug` on every push and pull request) and a tag workflow that signs `assembleRelease` from the keystore secrets and publishes `labdeck-<version>.apk`.
- Dependabot for Gradle and GitHub Actions.
- MIT license, copyright heems.sec. README, NOTES, and SETUP stubs.

### Decisions

- compileSdk is 37.2. The installed platform's `source.properties` says `AndroidVersion.ApiLevel=37.2`, `PreviewSdkInt=0`, and an empty beta version, so it is a stable minor platform. `sdkmanager --list` also offers 37.0 and 37.1, with 37.2 betas listed separately. targetSdk is 37 because a minor level cannot be targeted. minSdk is 31. Official Android 17 behavior changes say local-network protection is mandatory for target 37 or higher.
- Android Gradle Plugin 9.5.3 with built-in Kotlin. Kotlin 2.4.21 comes from the Compose compiler plugin. Gradle wrapper is 9.9.3. Compose BOM is 2026.11.01. JDK language level is 17, matching CI.
- Material You defaults to off. Theme mode defaults to Dark, with Light and System available. None of that is stored. DataStore is a later phase.
- Visual tokens follow `docs/DESIGN.md`: Fidelity colors from `#6D5CDE`, Manrope plus IBM Plex Mono, the spacing scale, and hairline 20dp settings cards. `NavigationSuiteScaffold` replaces an always-on bottom bar. That is a deliberate spec deviation, checked against the adaptive-navigation guide. Fleet strip and first-run stay out of this phase.
- `ACCESS_LOCAL_NETWORK` is declared and not requested. Onboarding must request it. Denial is UNKNOWN, not DOWN. The platform docs exclude VPN and cellular from the permission; the checks engine will have to honor that later.
- Cleartext is allowed by the network security config. Phase 1 opens no sockets. LanGate, which will restrict destinations, is Phase 2. Trust anchors are system certificates only.
- Release signing config is created only when the keystore file exists and all four signing values are non-blank. Missing secrets do not fail debug or unsigned release builds.
- R8 is off. There is nothing to shrink yet.
- Destinations are a saveable enum. The suite is Material 3 adaptive navigation, not a second navigation graph.
- Navigation icons are bundled Material Symbols (dashboard, devices, handyman, settings), outlined unless selected. `androidx.core`'s signature `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is removed at merge time.
- `MainActivity` handles fold-related `configChanges` so the activity is not recreated.
- `template.json` is shipped and not parsed yet.
- Packages for data, net, checks, integrations, security, and widget are not created yet. Empty directories are not stored in git. They arrive with the phases that fill them.
- CI installs the SDK with the repo script because lint needs platform 37.2. The job also runs `assembleDebug` so a broken manifest fails the same way a local check does.

### Problems hit

- `mipmap-anydpi` drops adaptive icons. They stay in `mipmap-anydpi-v26`, and `app/lint.xml` ignores `ObsoleteSdkInt` for that folder only.
- `ListItem`'s `headlineContent` overload is deprecated. Settings uses the trailing `content` lambda.
- `currentWindowAdaptiveInfo` and the old width and height size-class enums are deprecated. The suite type uses `currentWindowAdaptiveInfoV2` and `isWidthAtLeastBreakpoint` / `isHeightAtLeastBreakpoint`.
- `navigationSuiteItems` is not a composable lambda, so `stringResource` has to live inside `label`.
- `stripDebugDebugSymbols` cannot strip `libandroidx.graphics.path.so` and packages it as-is.
- `sdkmanager` in command-line tools 15859902 prints a deprecation warning and still installs packages.

### Verification

On JDK 17, `./gradlew assembleDebug lint testDebugUnitTest` finished BUILD SUCCESSFUL. Lint reported 0 issues. Unit tests: `DestinationTest` and `StatusColorTest`, 2 tests, 0 failures. `assembleRelease` with no signing secrets produced an unsigned APK. The merged debug manifest lists only the five permissions above.

### Launcher icon

Replaced the placeholder with the Pulse-L adaptive icon. The concept SVGs became vector drawables: foreground stroke gradient and end dot, radial background plus the 9dp grid, and a white monochrome glyph for themed icons. `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` reference those three layers. Preview PNGs were not added. Re-ran `./gradlew assembleDebug lint testDebugUnitTest` on JDK 17: BUILD SUCCESSFUL. Lint reported 0 issues. Unit tests stayed at 2 tests, 0 failures.
