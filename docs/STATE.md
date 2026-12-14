# STATE

Phase: P0 — base builds
Branch: dev/p0-base
Pinned Telegram SHA: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7 (DrKLO/Telegram master)
Last green: —

## Done

- Repo `aparouz3/TGDelta` created (public) from upstream master at the pinned
  SHA. The older `aparouz3/Telegram` fork is left untouched.
- DeltaCat (restyle-first attempt) is cancelled per the new `AGENTS.md`; PR #7
  there stays unmerged.

## Next

- P0: arm64-v8a debug APK on GitHub Actions, signed with the fixed keystore,
  distinct `applicationId` (`org.tgdelta.messenger`), Firebase/push stubbed.
  Acceptance: APK installs and shows Telegram's login screen.

## Blocked / questions for owner

- none yet

## Decisions

- Base = new repo, not the old fork (owner confirmed).

## Known issues

- VPS: 2 vCPU, 3.9 GB RAM, 9.3 GB free disk; no local Gradle/NDK/cargo.
