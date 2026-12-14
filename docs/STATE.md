# STATE

Phase: P1 — Delta core inside the app (P0 accepted)
Branch: master (P1 will start on dev/p1-core)
Pinned Telegram SHA: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7 (DrKLO/Telegram master)
Last green: c80df03 (build 49299763836) https://github.com/aparouz3/TGDelta/actions/runs/49299763836

## Done

- Repo `aparouz3/TGDelta` created (public) from upstream master at the pinned
  SHA. The older `aparouz3/Telegram` fork is left untouched.
- P0 build pipeline green (run 49299763836, 55 min): arm64-v8a `afat` debug
  APK, 73,123,046 B artifact `tgdelta-debug-apk` (id 16764485455), signed with
  the fixed DeltaCat keystore (alias `tgdelta`), secrets set on the repo.
- P0 edits so far: `APP_PACKAGE=org.tgdelta.messenger`, version 0.1.0/1,
  afat ABI list -> arm64 only, debug manifest label TGDelta + `tgd_` icon,
  google-services.json clients renamed. CI fixes: sdkmanager path,
  tgd_-prefix rule in immutability check.
- DeltaCat (restyle-first attempt) is cancelled per the new `AGENTS.md`; PR #7
  there stays unmerged.

## Next

- P0 accepted 2026-12-14: owner screenshot shows Telegram's "Your phone
  number" screen running as TGDelta (installs beside Telegram). Tagged `p0-ok`.
- P1: Delta core build (arm64) + JNI glue + `com.b44t.messenger.*` wrappers
  inside the app; debug startup logs the core version.

## Blocked / questions for owner

- none yet

## Decisions

- Base = new repo, not the old fork (owner confirmed).

## Known issues

- VPS: 2 vCPU, 3.9 GB RAM, 9.3 GB free disk; no local Gradle/NDK/cargo.
