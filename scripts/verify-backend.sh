#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -f .env ]; then
  set -a
  source .env
  set +a
fi
if [[ "${RIDECIRCLE_DB_URL:-}" == *'/ridecircle_fresh?'* ]]; then
  RIDECIRCLE_DB_URL="${RIDECIRCLE_DB_URL/\/ridecircle_fresh?/\/ridecircle_fresh_test?}"
  export RIDECIRCLE_DB_URL
fi
case "${RIDECIRCLE_DB_URL:-}" in
  jdbc:mysql:*/ridecircle_fresh_test|jdbc:mysql:*/ridecircle_fresh_test\?*) ;;
  *) echo 'Set RIDECIRCLE_DB_URL to the dedicated ridecircle_fresh_test database.' >&2; exit 2 ;;
esac
if command -v mvn >/dev/null 2>&1; then
  mvn test
elif [ -x "$HOME/.m2/wrapper/dists/apache-maven-3.9.9/bin/mvn" ]; then
  "$HOME/.m2/wrapper/dists/apache-maven-3.9.9/bin/mvn" test
else
  echo 'Maven is not installed or on PATH.' >&2
  exit 2
fi
python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree
files = list(Path('target/surefire-reports').glob('TEST-*.xml'))
assert files, 'No test reports found'
tests = failures = errors = skipped = 0
for file in files:
    root = ElementTree.parse(file).getroot()
    tests += int(root.attrib['tests'])
    failures += int(root.attrib['failures'])
    errors += int(root.attrib['errors'])
    skipped += int(root.attrib['skipped'])
print(f'{tests} tests, {failures} failures, {errors} errors, {skipped} skipped')
assert not (failures or errors or skipped), 'Backend verification is incomplete'
PY
