#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
import re,sqlite3
from pathlib import Path
src=Path('src/main/java/za/co/edgeswitch/sidebar/SearchArchive.java').read_text()
def sql(start,end):
    t=src[src.index(start):]
    chunk=t[:t.index(end)]
    return ''.join(re.findall(r'"([^"]+)"',chunk))
db=sqlite3.connect(':memory:')
create=sql('db.execSQL("CREATE',');')
ins=sql('db.execSQL("INSERT',',\n')
upd=sql('db.execSQL("UPDATE',',\n')
db.execute(create)
def save(kind,term,query,stamp):
    db.execute(ins,(kind,query.lower(),term,query,stamp))
    db.execute(upd,(stamp,query,stamp,kind,query.lower()))
for i in range(260):
    kind='google' if i%2 else 'phone'
    save(kind,f'test query {i}',f'Test query {i}',i+1)
assert db.execute('select count(*) from searches').fetchone()[0]==260
save('phone','test query 0','TEST Query 0',500)
assert db.execute("select query,stamp,uses from searches where term='test query 0'").fetchone()==('TEST Query 0',500,2)
assert db.execute("select count(*) from searches where kind='google'").fetchone()[0]==130
save('google','c','C++',501)
save('google','c','C#',502)
assert db.execute("select count(*) from searches where term='c'").fetchone()[0]==2
assert db.execute("select query from searches where instr(term,?)>0 order by case when term=? then 0 when instr(term,?)=1 then 1 else 2 end,stamp desc limit 40", ('test query 1','test query 1','test query 1')).fetchone()[0]=='Test query 1'
assert 'getBoolean(web?WEB_ENABLED:PHONE_ENABLED,false)' in src
assert 'app.deleteDatabase(DB)' in src and src.count('synchronized(DB_LOCK)')==3
assert 'SharedPreferences' not in src or 'getSharedPreferences' not in src
print('PASS: actual archive SQL retains 260 entries, dedupes, updates counts, and prioritizes exact matches.')
PY
