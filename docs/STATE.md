# STATE

Phase: P3 — fake Telegram login + empty shell through shim, one Build arm64 debug APK
Branch: master (head 3725ed8a0 before P3 commit; tree clean)
Pinned Telegram SHA: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7 (DrKLO/Telegram master)
Last green: run 50298117403 https://github.com/aparouz3/TGDelta/actions/runs/50298117403 (Checks + Build success; artifact tgdelta-debug-apk id 17233310150, 84 MB)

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
- P0 accepted 2026-12-14: owner screenshot shows Telegram's "Your phone
  number" screen running as TGDelta (installs beside Telegram). Tagged `p0-ok`.
- P1 done: `jni/{Android.mk,Application.mk,dc_wrapper.c}` +
  `scripts/{ndk-make,install-toolchains}.sh` + `jni/deltachat-core-rust`
  submodule (chatmail/core `706ee7a4`) copied from DeltaCat; wrappers in
  `TMessagesProj/src/delta/java/com/b44t/messenger/` (12 files;
  `FFITransport`/`DcJsonrpcInstance` and the Jackson-based `chat.delta.rpc`
  package are NOT ported — they are only used by the RPC path, not by the FFI
  path). `org.tgdelta.core.TgdDeltaCore.init()` loads `libnative-utils`,
  creates `files/delta`, logs the account count; called from
  `ApplicationLoader.onCreate` for debug builds only.
- P1 build green: run 49356214631, APK 88,329,481 B,
  `lib/arm64-v8a/libnative-utils.so` (20.8 MB) inside the APK. Core compile is
  cached per core submodule SHA.
- The core line is also appended to
  `Android/data/org.tgdelta.messenger(.beta)/files/tgdelta-core.log` so the
  owner can share it without adb.
- P1 accepted by the owner (log: `libnative-utils loaded ... accounts=0`),
  tag `p1-ok`.
- P2 done (run 50298117403, Checks + Build success): `TgdShim` hooked at the
  top of `ConnectionsManager.sendRequestInternal` intercepts every request and
  logs `REQ/RESP #token <TL class>` to
  `Android/data/org.tgdelta.messenger.beta/files/tgdelta-shim.log`. Startup
  handlers answer promo data, nearest DC, countries list, languages, app
  config, auto-download defaults, web-browser settings; everything else was
  `500 TGDELTA_SHIM_UNIMPLEMENTED`, so nothing ever reached the real network.
  P2 log confirmed app config + web-browser settings success; passkey login and
  `auth.sendCode` were still 500.

## Next

- P3.1: fake `auth.sendCode`/`auth.signIn`. Static test identity lives in
  `org.tgdelta.shim.ShimConfig` (user ID `777000001`, access hash
  `0x777000001`, phone `+989****0000`, code `12345`, names TGDelta User).
  `auth.signIn` returns `TL_auth_authorization` with the fixed self user after
  calling `org.tgdelta.core.DcBackend.ensureAccount()`. Also handles
  `auth.exportAuthorization`/`importAuthorization` and `auth.logOut`.
- P3.2: post-login empty shell handlers: `help.getConfig`, `updates.getState`,
  `users.getUsers`/`getFullUser`, `contacts.getContacts`,
  `messages.getDialogs`/`getPeerDialogs`, `account.getNotifySettings`,
  `account.updateNotifySettings`, `account.updateStatus`,
  `account.registerDevice`/`unregisterDevice`.
- P3 CI: native CMake build-cache restore/save around Gradle so Java-only
  changes rebuild shorter; workflow keys on `git ls-tree` of `jni/*` and build
  files. `actions/cache/save` only runs when the native build actually ran.
- Both P3.1 and P3.2 ship in the same Build arm64 debug APK.
- P4: real Delta Chat account/profile wired at `DcBackend.ensureAccount()` and
  Delta events translated into Telegram TL updates via `org.tgdelta.core.*`.

## Blocked / questions for owner

- `AGENTS.md` did not exist in this repo; created from the DeltaCat template
  and §2 item 5 rewritten for P3. Owner should confirm the file and section
  placement (`§2 بند ۵`) match intent.

## Decisions

- Base = new repo, not the old fork (owner confirmed).
- P3 = intentional stub stage: fake login and empty Telegram shell through the
  shim, no Telegram UI edits, no real network; real Delta integration starts at
  `DcBackend.ensureAccount()` in P4.
- P3.1 login uses fixed identity from `org.tgdelta.shim.ShimConfig`; no new
  Activity/UI for login (supersedes the earlier `DcSetupActivity` note now
  recorded in `AGENTS.md` §2 item 5).
- CI runs only on GitHub Actions (VPS: 2 vCPU, ~3.9 GB RAM, swap 2G,
  9.3 GB free disk; no local Gradle/NDK/cargo).

## Known issues

- VPS memory pressure frozen twice; keep local tools light (`git`, `gh`, `rg`,
  `sed`, `python`, `xmllint`, `curl`). All builds happen on GitHub Actions.
- `gh auth status` misses `read:org` scope; repo-level TGDelta polling works
  with the token in `/tmp/gh_token_valid`.
