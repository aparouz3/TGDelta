#!/usr/bin/env bash
# Fail when existing Telegram UI code or resources differ from the pinned SHA,
# except files recorded in docs/ALLOWED_EDITS.md.
set -euo pipefail
cd "$(dirname "$0")/.."

PIN=$(sed -nE 's/^Pinned Telegram SHA: ([0-9a-f]{40}).*/\1/p' docs/STATE.md | head -1)
[ -n "$PIN" ] || { echo "check-ui-untouched: no pinned SHA in docs/STATE.md"; exit 1; }

if ! git cat-file -e "$PIN^{commit}" 2>/dev/null; then
  echo "check-ui-untouched: pinned commit $PIN not in this clone; skipping (CI fetches it)"
  exit 0
fi

allowed=$(sed -nE 's/^\| `([^`]+)`.*/\1/p' docs/ALLOWED_EDITS.md)
status=0

for path in TMessagesProj/src/main/java/org/telegram/ui TMessagesProj/src/main/res; do
  # lines: "<status>\t<file>"
  while IFS=$'\t' read -r st file; do
    [ -n "$file" ] || continue
    case " $allowed " in
    *" $file "*) continue ;;
    esac
    # added tgd_-prefixed resources are allowed by AGENTS.md §5.4
    case "$st:$file" in
    A:*/res/*/tgd_*) continue ;;
    esac
    echo "FAIL: modified Telegram file not in docs/ALLOWED_EDITS.md: $file ($st)"
    status=1
  done < <(git diff --name-status "$PIN" -- "$path" 2>/dev/null || true)
done

# Untracked files inside the protected trees are also a violation.
while IFS= read -r f; do
  [ -n "$f" ] || continue
  case " $allowed " in
  *" $f "*) continue ;;
  esac
  # new tgd_-prefixed resources are allowed by AGENTS.md §5.4
  case "$f" in
  */res/*/tgd_*) continue ;;
  esac
  echo "FAIL: new file inside a protected Telegram tree: $f"
  status=1
done < <(git ls-files --others --exclude-standard -- TMessagesProj/src/main/java/org/telegram/ui TMessagesProj/src/main/res 2>/dev/null || true)

[ "$status" = 0 ] && echo "check-ui-untouched: OK"
exit "$status"
