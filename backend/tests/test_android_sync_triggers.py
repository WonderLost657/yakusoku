"""Execute actual checked-in SQLite triggers, without Gradle or Android data."""
from pathlib import Path
import re
import sqlite3


def test_remote_apply_suppresses_version_echo_and_restores_local_tracking():
    root=Path(__file__).resolve().parents[2]
    with sqlite3.connect(':memory:') as db:
        db.executescript('''
            CREATE TABLE animes(_id INTEGER PRIMARY KEY,url TEXT,description TEXT,favorite INTEGER,
              version INTEGER,is_syncing INTEGER,last_modified_at INTEGER,favorite_modified_at INTEGER);
            CREATE TABLE episodes(_id INTEGER PRIMARY KEY,anime_id INTEGER,seen INTEGER,bookmark INTEGER,
              last_second_seen INTEGER,version INTEGER,is_syncing INTEGER,last_modified_at INTEGER);
            INSERT INTO animes VALUES(1,'/anime','description',1,1,0,0,0);
            INSERT INTO episodes VALUES(1,1,0,0,0,1,0,0);
        ''')
        for table in ('animes','episodes'):
            sql=(root/f'data/src/main/sqldelightanime/dataanime/{table}.sq').read_text()
            for trigger in re.findall(r'CREATE TRIGGER\b.*?\bEND;',sql,re.S):
                db.executescript(trigger)
        db.execute('UPDATE episodes SET seen=1,last_second_seen=50,version=9,is_syncing=1 WHERE _id=1')
        db.execute('UPDATE episodes SET is_syncing=0 WHERE _id=1')
        assert db.execute('SELECT version,is_syncing FROM episodes').fetchone() == (9,0)
        assert db.execute('SELECT version FROM animes').fetchone()[0] == 1
        db.execute('UPDATE episodes SET seen=0,last_second_seen=0,is_syncing=0 WHERE _id=1')
        assert db.execute('SELECT version FROM episodes').fetchone()[0] == 10
        assert db.execute('SELECT version FROM animes').fetchone()[0] == 2
        # Existing triggers remain epoch seconds. The sync adapter normalizes them.
        value=db.execute('SELECT last_modified_at FROM episodes').fetchone()[0]
        assert 1_000_000_000 < value < 10_000_000_000
