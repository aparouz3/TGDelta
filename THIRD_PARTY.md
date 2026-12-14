# Third party

This repository is a private practice build. **Treat every artifact built from
it as private and non-distributable.** No store publication, no public APK
links.

| Component | Upstream | Commit | License |
| --- | --- | --- | --- |
| Telegram for Android | `DrKLO/Telegram` (`TelegramMessenger/Telegram-Android`) | `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7` (`master`, pinned 2026-12-14) | GPL v2 or later |
| Delta Chat core | `chatmail/core` (submodule `jni/deltachat-core-rust`) | `706ee7a48ca509229bb75c836c00a4268e095a02` (pin inherited from DeltaCat 2.64.0) | MPL-2.0 |
| deltachat-android JNI + Java wrappers | `deltachat/deltachat-android` 2.64.0, copied via the DeltaCat tree (`jni/dc_wrapper.c`, `jni/Android.mk`, `com.b44t.messenger.*`) | 2.64.0 | GPLv3+ |

The combined work is distributed under GPLv3+ for private use only.
