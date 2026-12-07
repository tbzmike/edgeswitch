#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
main=za.co.edgeswitch.sidebar.NotificationArchivePresentationTest
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$p/NotificationArchivePresentation.java" tests/NotificationArchivePresentationTest.java
java -cp "$out" "$main"
for n in 0 1 2; do java -cp "$out" "$main" "$n" > "$out/query$n.sql"; done
python - "$out" <<'PY'
import pathlib,sqlite3,sys
root=pathlib.Path(sys.argv[1])
db=sqlite3.connect(':memory:')
db.execute('CREATE TABLE history(id TEXT PRIMARY KEY, posted INTEGER, pkg TEXT NOT NULL, title TEXT, body TEXT)')
db.executemany('INSERT INTO history VALUES (?,?,?,?,?)', [
 ('id1',4,'example.chat','Invoice 50%',"It's ready 🌄"),
 ('id2',3,'example.email','Invoice 501','ready now'),
 ('id3',2,'example.chat',None,'A second line has THABO'),
 ('id4',1,'example.calendar',None,None)])
def search(*tokens, offset=0, limit=100):
    sql=(root/f'query{len(tokens)}.sql').read_text()
    return db.execute(sql,(*tokens,limit,offset)).fetchall()
assert [r[0] for r in search('invoice')]==[4,3]
assert [r[0] for r in search('50%')]==[4] # literal %, not wildcard
assert [r[0] for r in search("it's","example.chat")]==[4]
assert [r[0] for r in search('🌄')]==[4]
assert [r[0] for r in search("thabo")]==[2]
assert not search("x' or 1=1 --")
assert [r[0] for r in search(offset=1,limit=2)]==[3,2]
assert [r[0] for r in search('example.calendar')]==[1]
print('Archive SQLite browse: literal and multi-term matching, emoji, null fields, ordering and paging passed.')
PY
