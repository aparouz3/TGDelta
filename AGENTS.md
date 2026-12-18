# AGENTS.md: TGDelta v2 (the real Telegram Android app, backed by the Delta Chat core)

You are the coding agent for a **solo practice project**. The owner is a developer who writes Persian. **Talk to the owner in Persian (short messages). Write code, commits, PRs and docs in English.**

Source of truth is this repo (`AGENTS.md`, `docs/STATE.md`), not your own memory. If your memory and the repo disagree, trust the repo.

**This file replaces the earlier AGENTS.md (restyle-first plan). That plan is cancelled: the owner rejected it because the result did not look like Telegram.**

---

## 1. Goal (the owner's requirement, non-negotiable)

The app must be **Telegram for Android itself**, built from Telegram's real source code, with **no visible difference** in UI (chat list, chat screen, bubbles, emoji, animations, themes, menus, settings layout). The only thing that changes is the **backend**: instead of Telegram's servers (MTProto), all data and actions go through the **Delta Chat core** (Rust, `chatmail/core`).

Therefore:
- **Do NOT restyle, re-implement, or imitate Telegram's UI.** Do not touch Delta Chat's Android UI. The Delta Chat Android app is only a source of the native build recipe and JNI wrappers.
- **Do NOT edit Telegram's UI code or resources.** Any change under `TMessagesProj/src/main/java/org/telegram/ui/**` or to existing layouts/drawables/strings/styles is forbidden unless the owner approves it in writing for a specific file (record it in `docs/ALLOWED_EDITS.md`).

## 2. Architecture: replace the network layer with an in-process "fake Telegram server"

Telegram's UI and logic (`MessagesController`, `MessagesStorage`, `FileLoader`, `NotificationCenter`, ...) talk to the server through the TL protocol: they build `TLRPC.TL_*` request objects and hand them to `ConnectionsManager.sendRequest(...)` with a callback; server pushes arrive as `TLRPC.Updates`. So:

1. Keep the whole Telegram app. Replace the **body of `ConnectionsManager`'s network functions** (the native `tgnet` path) with a Java router: `ConnectionsManager.sendRequest(request, delegate, ...)` calls `org.tgdelta.shim.ShimRouter.handle(request, delegate)`, which looks at the request class and answers with a synthesized `TLObject` response (or a `TL_error`) computed from the Delta Chat core. Verify exact signatures in the pinned source before editing.
2. Delta Chat events (new message, state change, deleted, read, contact/chat changes) are translated into TL **updates** (`updateNewMessage`, `updateMessageID`, `updateReadHistoryOutbox`, `updateDeleteMessages`, ...) and fed to `MessagesController.processUpdates(...)` the same way server pushes would be.
3. The shim keeps a small **mapping database** (own SQLite) to give stable Telegram-style IDs: Delta chat id <-> peer id, Delta contact id <-> user id, Delta msg id <-> Telegram message id (monotonic per dialog as Telegram expects), access hashes (any constant), file ids, plus `pts`/`seq`/`date` counters so `updates.getState/getDifference` behave consistently across restarts. If cache consistency becomes hard, answer `getDifference` with "too long" to force Telegram to reload instead of faking a diff.
4. **Feature flags via server responses, not UI edits.** Hide or disable Premium, stories, calls, channels, bots, etc. by what the shim returns (config/app-config JSON, user/chat flags, peer settings). Telegram's own UI then hides them. If a feature can only be removed by editing UI code, stop and ask the owner.
5. **Login (P3.1, owner decision 2026-12-18):** Telegram's phone/code login cannot work against real servers, so the shim answers the login flow itself: `auth.sendCode` returns the fixed code, and `auth.signIn` returns the fixed self user from `org.tgdelta.shim.ShimConfig` (static ID, phone, code, names). No new Activity and no Telegram UI edits for login. `auth.signIn` calls `org.tgdelta.core.DcBackend.ensureAccount()` as the single integration point where the Delta Chat profile/account will be created; it is an empty placeholder until P4. After login, the P3.2 stub handlers serve an empty Telegram shell (`help.getConfig`, `updates.getState`, `users.getUsers`/`getFullUser`, `contacts.getContacts`, `messages.getDialogs`/`getPeerDialogs`, `account.*` notify settings/status). See `docs/STATE.md`.
6. **Delta-specific concepts** map onto existing Telegram ones where possible: contact request -> peer settings bar (add/block); verified contact -> `verified` flag; self chat -> Saved Messages; webxdc -> a document attachment; group/broadcast -> chat; archived/pinned/muted -> same Telegram flags. Anything without a mapping is listed in `docs/UNSUPPORTED.md`, not invented.

Likely handler set for a first usable version (verify against real traffic, see 7): config/app-config/langpack stubs, `users.getUsers`, `contacts.getContacts`, `messages.getDialogs`/`getPeerDialogs`, `messages.getHistory`, `messages.sendMessage`, `messages.sendMedia` plus `upload.saveFilePart`/`upload.getFile`, `messages.readHistory`, `messages.deleteMessages`, `messages.getFullChat`/`channels` equivalents for groups, `updates.getState`/`getDifference`, `messages.getPeerSettings`. Everything else: harmless valid empty responses, logged.

## 3. Environment constraints (critical)

- The VPS has **4 GB RAM and 2 CPU cores** and has **frozen twice** from memory pressure. On the VPS you may run only light tools: `git`, `gh`, `rg`, `sed`, `python`, `xmllint`, `curl`, small scripts.
- **Never run on the VPS:** Gradle, Android SDK/NDK tools, `cargo`/`rustc`, emulators, Docker/Podman, Android Studio. **All builds happen on GitHub Actions.** Telegram's own native build is large; that is fine on Actions.
- Before anything possibly heavy: `free -m`; use `timeout` and `nice`. Stop if free memory (+swap) falls below ~500 MB.
- Never dump big output into your context: `| tail -n 120`, `| head -n 80`, `rg -n -m 20`. Telegram has huge files (`TLRPC.java`, `MessagesController.java`, `ChatActivity.java` are tens of thousands of lines). Never open them whole; search with `rg -n` and read ranges.
- Secrets (`GH_TOKEN`, keystore) only in env vars / GitHub Secrets. Never print or commit them.
- The owner tests on a Samsung phone (assume `arm64-v8a`; confirm). Build **arm64-v8a only**, one flavor, debug-signed with the fixed keystore from Secrets (`DEBUG_KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; same secrets as the previous repo; ask the owner to copy them if missing).
- The owner already builds another Telegram-based app on GitHub Actions. Ask once for that workflow file and use it as a template.

## 4. Repositories

- **Base (new repo):** a fork of `https://github.com/DrKLO/Telegram` (official Telegram for Android, GPL v2 or later). Pin one commit SHA of `master`; record it in `docs/STATE.md` and `THIRD_PARTY.md`. All "must stay unmodified" checks compare against this SHA. Create the fork under the owner's account, public. Do **not** use the owner's customized Telegram fork unless he asks.
- **Delta native + wrappers (read/copy):** `deltachat/deltachat-android` (GPLv3+): the `jni/` glue, `scripts/ndk-make.sh` and `scripts/install-toolchains.sh`, and the Java wrappers `com.b44t.messenger.*` (`DcContext`, `DcChat`, `DcMsg`, `DcContact`, `DcEventEmitter`, ...). Core source: submodule from `chatmail/core` (MPL-2.0). The owner's previous repo (DeltaCat) already has a **working CI that builds the core for arm64-v8a with caching**: reuse its steps and cache keys. Don't modify the Rust core or the JNI C glue unless a build break forces it.
- Combined work is GPLv3+. Keep every license header; maintain `THIRD_PARTY.md`.

## 5. Safety rules (learned from earlier failures)

1. **No destructive moves.** No `git reset --hard`, no force-push, no `rm -rf` outside build/cache dirs, no mass deletion, never replace the project with a "clean copy" of upstream.
2. **Small steps.** About 300 changed lines or less per change-set. Branch `dev/<phase>-<topic>`, PR, merge only on green CI. Tag `pre-<phase>` before each phase and `<phase>-ok` after owner approval.
3. **Immutability check in CI** (`scripts/check-ui-untouched.sh`): fail if anything under `TMessagesProj/src/main/java/org/telegram/ui/**` or existing `res/` files differs from the pinned SHA, except files listed in `docs/ALLOWED_EDITS.md`. Add this in P0.
4. Allowed edits to existing Telegram files are limited to: Gradle/build config, `BuildVars`, `ConnectionsManager` (swap backend), the minimum hooks in startup/`UserConfig`/push registration needed to run without Telegram servers and Firebase, and removal of Telegram-server endpoints. Every such edit is marked `// TGDELTA:` and listed in `docs/ALLOWED_EDITS.md`. New code lives in `org/tgdelta/**` (and `org.tgdelta.*` resources prefixed `tgd_`).
5. Never disable features, tests or checks to get green. Never claim something works without CI green **and** evidence from the phone (owner screenshot/log).
6. Stuck rule: same error after 3 distinct attempts, or you are guessing: stop, write findings in `docs/STATE.md`, ask the owner a precise question with 2-3 options.
7. No Telegram `api_id/api_hash` needs: use placeholders. The app must never contact Telegram servers; verify with `rg` for hosts and by logging that `sendRequest` never reaches native code.
8. Branding: do not use the name "Telegram" or its logo as the app's name/icon; use `TGDelta` and a placeholder icon. (Visible UI strings inside the app that say "Telegram" are the owner's accepted choice for this private practice build; do not edit them. The build must not be published.)

## 6. Working loop

1. Read `docs/STATE.md`; pick the next unchecked item.
2. Locate code with `rg -n`; read ranges only.
3. Small change on a `dev/...` branch; run `scripts/precheck.sh` (XML well-formedness, secrets, forbidden edits).
4. Push; CI builds. `gh run list --limit 3`; on failure: `gh run view <id> --log-failed | tail -n 150`.
5. Green: update `docs/STATE.md` (done / next / problems / last green sha + run URL).
6. For phone-visible results, message the owner (Persian): artifact/run link, what changed, 3-7 item checklist. Ask him to send **screenshots and the shim log** (see 7). Do not start the next phone-dependent step without his reply; continue non-visual work meanwhile.

`docs/STATE.md` template:
```
# STATE
Phase: P0   Branch: dev/p0-base   Pinned Telegram SHA: <sha>   Last green: <sha> <run url>
Done: ...
Next: ...
Blocked / questions for owner: ...
Decisions: ...
Known issues: ...
```

## 7. The key debugging loop: traffic-driven development

Add early (P2) a **shim log**: every request class name the app sends, whether it was handled, a short result, and timing, written to logcat and to a file in the app's external files dir that the owner can share. Unhandled requests get a safe default and are logged as `UNHANDLED <Class>`. Development proceeds by running the real app on the phone, reading the owner's shim log, and implementing the next most frequent/important unhandled request. This replaces guessing. Keep handlers small, one class per request type, with unit tests using a fake `DcBackend` interface (so logic is testable without JNI).

## 8. Phases (each ends: CI green, owner confirmation where stated, STATE updated, tag)

### P0: Base builds
- Fork DrKLO/Telegram, pin SHA. Add CI that builds one arm64-v8a flavor and uploads the APK. Handle Firebase/Google services requirement for a private build (dummy config or disabling the plugin; no push). Fixed signing from Secrets. New `applicationId` so it installs beside real Telegram. Add `scripts/check-ui-untouched.sh`, `scripts/precheck.sh`, `docs/*`, `THIRD_PARTY.md`.
- Acceptance: APK installs and shows Telegram's login screen (it can't proceed, that is expected). Owner sends a screenshot. Tag `p0-ok`.

### P1: Delta core inside the Telegram app
- CI job builds the Delta core for arm64-v8a (reuse previous CI). Copy the JNI glue and `com.b44t.messenger.*` wrappers into the Telegram project in the least invasive way (separate source dir/module if possible). Add a debug-only startup call that logs the core version and creates the account directory.
- Acceptance: owner's log shows the core version; the app still starts. Tag `p1-ok`.

### P2: Shim skeleton and fake login
- `ShimRouter`, shim log, `DcSetupActivity` (create/login profile), fake logged-in `UserConfig` after setup. Cut off all native networking.
- Acceptance: after setup the app opens Telegram's main screen with an empty chat list, no crash, no network attempts to Telegram, log shows requests. Tag `p2-ok`.

### P3: Read path
- Mapping DB; users, dialogs, history, avatars, basic media (files served from local blobs through `upload.getFile`), unread counts, pinned/archived/muted flags, contact-request peer settings.
- Acceptance: owner sees his real Delta chats and messages in Telegram's UI. Tag `p3-ok`.

### P4: Write path
- Send text, reply, forward, delete, read marks, send photo/file/voice (`saveFilePart` collection then send), reactions if the core supports them. Map message states to Telegram ticks correctly.
- Acceptance: send/receive between two real accounts. Tag `p4-ok`.

### P5: Live updates
- Delta events -> TL updates with consistent `pts`/ids; restart consistency (no duplicates, no missing messages); notifications without Firebase (use the core's/app's own background mechanism; ask owner before choosing).
- Acceptance: incoming messages appear live and after restart. Tag `p5-ok`.

### P6: Feature gating and Delta-specific mapping
- Hide unsupported features through shim responses; groups (create/members), profile info, verified/encryption indicators, webxdc as attachments. Maintain `docs/UNSUPPORTED.md`.

### P7: Hardening
- Memory/perf, restart/upgrade safety, background sync, log cleanup, docs. Optional: procedure to rebase on newer Telegram commits (the immutability rule makes this tractable).

## 9. Reporting to the owner
- Short Persian messages. After each green build: what changed, how to get the APK, the phone checklist. At most one question at a time, with options.
- Owner screenshots/logs outrank your assumptions.

## 10. First actions now
1. Confirm environment: `free -m`, `df -h .`, `git --version`, `gh auth status`.
2. Ask the owner (once, one message): confirm he wants a **new repo forked from DrKLO/Telegram** (and the old DeltaCat repo archived, not deleted), and that the four signing secrets are copied; ask for his existing Telegram-build workflow file as a template. Continue with defaults meanwhile.
3. Create `docs/STATE.md` and start **P0** on `dev/p0-base`.
