"""Verify the archive SQL against SQLite, including the result-returning pragma."""
from pathlib import Path
import re
import sqlite3
import tempfile
import time

src=Path('src/main/java/za/co/edgeswitch/sidebar/NotificationArchiveStore.java').read_text()
assert 'db.execSQL("PRAGMA secure_delete' not in src
pragma=re.search(r'DatabaseUtils.longForQuery\(db,"(PRAGMA [^"]+)"',src)[1]
sqls=re.findall(r'db\.execSQL\(([^;]+)\);',src)
ddl=[''.join(re.findall(r'"([^"]*)"',s)) for s in sqls if '"CREATE ' in s]
assert len(ddl)==2
with tempfile.TemporaryDirectory() as scratch:
    name=Path(scratch)/'archive.db'
    def init(db):
        # Android's primary-connection setup runs inside a transaction.
        db.execute("BEGIN")
        op=db.execute(pragma)
        assert op.description and op.fetchone()==(1,)
        for sql in ddl:db.execute(sql)
        db.commit()
    now=int(time.time()*1000)
    with sqlite3.connect(name) as db:
        init(db)
        cutoff=now-30*86400000
        for row in [('new',now,'fixture','current','test'),
                    ('new',now,'fixture','duplicate','test'),
                    ('same-body',now+1,'fixture','current','test'),
                    ('old',cutoff,'fixture','old','test')]:
            db.execute('INSERT OR IGNORE INTO history VALUES(?,?,?,?,?)',row)
        db.execute('DELETE FROM history WHERE posted <= ?', (cutoff,))
        assert db.execute('SELECT COUNT(*) FROM history').fetchone()==(2,)
    with sqlite3.connect(name) as reopened:
        init(reopened)
        found=reopened.execute('SELECT id,title FROM history ORDER BY posted DESC,id DESC').fetchall()
        assert found==[('same-body','current'),('new','current')]
print('Archive database: result-returning setup, first open/reopen, duplicate rejection, expiry and preservation passed.')
