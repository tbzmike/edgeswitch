#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
cat > "$out/ProtectedArchiveQuery.java" <<'JAVA'
package za.co.edgeswitch.sidebar;
public class ProtectedArchiveQuery {
 public static void main(String[] args) {
  java.util.Set<String> hidden=new java.util.HashSet<>();
  hidden.add("example.chat");
  hidden.add("x' OR '1'='1"); // malformed package must not become executable SQL.
  System.out.print(NotificationArchivePresentation.searchSql(Integer.parseInt(args[0]),hidden));
 }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$p/NotificationArchivePresentation.java" "$out/ProtectedArchiveQuery.java"
for n in 0 1 2; do java -cp "$out" za.co.edgeswitch.sidebar.ProtectedArchiveQuery "$n" > "$out/query$n.sql"; done
python - "$out" <<'PYTEST'
import pathlib,sqlite3,sys
root=pathlib.Path(sys.argv[1]); db=sqlite3.connect(':memory:')
db.execute('CREATE TABLE history(id TEXT PRIMARY KEY, posted INTEGER, pkg TEXT, title TEXT, body TEXT)')
db.executemany('INSERT INTO history VALUES (?,?,?,?,?)',[
 ('a',3,'example.chat','Secret sender','private text'),
 ('b',2,'example.other','Secret sender','public text'),
 ('c',1,'example.chat',None,'private words')])
def search(*terms,offset=0,limit=100):
 return db.execute((root/f'query{len(terms)}.sql').read_text(),(*terms,limit,offset)).fetchall()
assert search()==[(3,'example.chat','',''),(2,'example.other','Secret sender','public text'),(1,'example.chat','','')]
assert search('secret sender')==[(2,'example.other','Secret sender','public text')]
assert search('private')==[]
assert len(search('example.chat'))==2
assert search('example.chat','secret sender')==[]
assert search(offset=1,limit=1)==[(2,'example.other','Secret sender','public text')]
assert db.execute("SELECT title,body FROM history WHERE id='a'").fetchone()==('Secret sender','private text')
print('PASS: App Lock archive projection and literal search redact protected content; underlying records unchanged.')
PYTEST
