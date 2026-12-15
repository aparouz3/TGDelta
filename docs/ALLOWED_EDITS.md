# Allowed edits to existing Telegram files

Everything under `TMessagesProj/src/main/java/org/telegram/ui/**` and every
existing `res/` file must match the pinned SHA (`docs/STATE.md`) unless listed
here, file by file. Each edit is marked `// TGDELTA:` (Java/Gradle) or
`<!-- TGDELTA -->` (XML/resource). New code lives in `org/tgdelta/**`; new
resources use the `tgd_` prefix.

| File | Reason | Phase |
| --- | --- | --- |
| `gradle.properties` | `APP_PACKAGE=org.tgdelta.messenger`, own version code | P0 |
| `TMessagesProj_App/build.gradle` | arm64-v8a only (`afat` flavour ABI filter) | P0 |
| `build.gradle` (root) | CI wiring only if required | P0 |
| `TMessagesProj_App/google-services.json` | client entries renamed to `org.tgdelta.messenger*`; Firebase is stubbed out entirely in P2 | P0 |
| `TMessagesProj/build.gradle` | add `src/delta/java` and root `libs/` (prebuilt `libnative-utils.so`) to the main source set | P1 |
| `TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java` | one guarded call `org.tgdelta.core.TgdDeltaCore.init(this)` right after `super.onCreate()`; core wrapper classes pulled out with the jni dir | P1 |
| `TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java` | one 3-line hook at the top of `sendRequestInternal`: `if (org.tgdelta.shim.TgdShim.handle(...)) return;` — the network-layer replacement AGENTS.md §2.1 requires; no other line touched | P2 |
| `TMessagesProj/config/debug/AndroidManifest.xml` | launcher label/icon → TGDelta placeholder (owner-approved in AGENTS.md §5.8) | P0 |
| `TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java` | backend swap to `org.tgdelta.shim.ShimRouter` | P2 |
| startup / `UserConfig` / push registration hooks | run without Telegram servers or Firebase | P2 |
