#!/usr/bin/env bash
# Synthetic export only. Requires JDK, Kotlin and Python; no real session data is used.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc scripts/session-csv-stubs/SessionEntity.kt app/src/main/java/com/doxaiz/netoptimizer/core/session/SessionCsv.kt \
    scripts/SessionCsvSmoke.kt -include-runtime -d "$tmp/csv.jar"
java -jar "$tmp/csv.jar" "$tmp/sessions.csv"
python3 - "$tmp/sessions.csv" <<'PY'
import csv, sys
from pathlib import Path

with Path(sys.argv[1]).open(encoding='utf-8-sig', newline='') as source:
    rows = list(csv.reader(source, delimiter=';', strict=True))
headers, *data = rows
assert len(headers) == 16 and len(data) == 33
assert all(len(row) == len(headers) for row in data)
inputs = [space + prefix + '1+1;"x"' for prefix in '=+-@＝＋－＠' for space in ('', ' ', '　')]
inputs += ['\tplain', ' \tplain', '\rplain', ' \rplain', '\nplain', ' \nplain', 'Обычная сессия', 'multiline\ntext']
for i, (row, name) in enumerate(zip(data[:32], inputs)):
    expected = "'" + name if i < 30 else name
    assert row[2] == expected, (i, row[2], expected)
    assert row[10] == '-90' and row[8] == '1.5' and row[4] == '61'
    assert row[14] == '40,60' and row[15] == '0'
large = ' ' * 4097 + '=value' + 'x' * 4090 + '";\nend'
assert data[32][2] == "'" + large
print('CSV: 33 synthetic rows (including a long field) round-trip through Python, Unicode/control prefixes mitigated, numeric values preserved')
print('This checks serialization, not formula handling by Excel or LibreOffice')
PY
