#!/usr/bin/env bash
# Light checks that run on the VPS before pushing. No heavy tooling.
set -euo pipefail
cd "$(dirname "$0")/.."

fail=0
say() { printf '%s\n' "$*"; }

# 1. no secrets in the tree
if grep -rIl --exclude-dir=.git -E 'ghp_[A-Za-z0-9]{20,}|BEGIN (RSA |EC |)PRIVATE KEY' . ; then
  say "FAIL: possible secret in tree"; fail=1
fi
if [ -f TMessagesProj/config/release.keystore ] && ! git ls-files --error-unmatch TMessagesProj/config/release.keystore >/dev/null 2>&1; then
  say "note: local keystore present, untracked (fine)"
fi

# 2. XML well-formedness for every changed/added xml file
changed=$(git status --porcelain | awk '{print $2}' | grep -E '\.xml$' || true)
for f in $changed; do
  [ -f "$f" ] || continue
  python3 - "$f" <<'PY' || fail=1
import sys, xml.etree.ElementTree as ET
p = sys.argv[1]
try:
    ET.parse(p)
except Exception as e:
    print("FAIL xml:", p, e); sys.exit(1)
if not open(p, "rb").read().endswith(b"\n"):
    print("FAIL xml: missing trailing newline:", p); sys.exit(1)
PY
done

# 3. UI immutability vs pinned SHA
if [ -x scripts/check-ui-untouched.sh ]; then
  scripts/check-ui-untouched.sh || fail=1
fi

# 4. no accidental Telegram API endpoints in new code
if grep -rIn --exclude-dir=.git --exclude-dir=build --include='*.java' 'api_id\|149\.154\.' org/tgdelta 2>/dev/null | grep -v '// placeholders' ; then
  say "FAIL: telegram endpoint/api_id reference in org/tgdelta"; fail=1
fi

[ "$fail" = 0 ] && say "precheck: OK"
exit "$fail"
