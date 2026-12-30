"""Checks that upgrading a database from V21 keeps existing learner data.

Applies migrations V1 to V21 to an empty database, adds sample learners, applies the later
migrations and compares every earlier row. Needs the `mysql` client; reads MYSQL_PWD, and
MYSQL_HOST and MYSQL_USER (default: root on the local server). The database is recreated.
"""
import glob
import os
import subprocess
import sys

MIGRATIONS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../backend/src/main/resources/db/migration")
CLIENT = ["mysql", "--default-character-set=utf8mb4", "-u", os.environ.get("MYSQL_USER", "root")]
if os.environ.get("MYSQL_HOST"):
    CLIENT += ["-h", os.environ["MYSQL_HOST"]]


def run(args, text=None):
    r = subprocess.run(CLIENT + args, input=text, capture_output=True, text=True)
    if r.returncode:
        sys.exit(r.stderr)
    return r.stdout


def q(sql):
    return run(["upgrade", "-N", "-B", "-e", sql])


def apply(path):
    with open(path, encoding="utf-8") as file:
        run(["upgrade"], file.read())


def version(path):
    return int(os.path.basename(path)[1:].split("__")[0])


run(["-e", "DROP DATABASE IF EXISTS upgrade; CREATE DATABASE upgrade CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"])
files = sorted(glob.glob(os.path.join(MIGRATIONS, "V*.sql")), key=version)
for f in files:
    if version(f) <= 21: apply(f)
now="UTC_TIMESTAMP(6)"
for i in (1,2,3):
    q(f"INSERT INTO users (id,email,password_hash,display_name,email_verified,enabled,created_at,updated_at) VALUES ({i},'u{i}@example.test','x','Learner {i}',1,1,{now},{now})")
    q(f"INSERT INTO lesson_progress (user_id,lesson_id,status,completed_at,last_activity_at,attempts,xp_earned) SELECT {i},id,'COMPLETED',{now},{now},1,20 FROM lessons ORDER BY id LIMIT {i*3}")
    q(f"INSERT INTO xp_transactions (user_id,source_type,source_id,xp_amount,idempotency_key,created_at) VALUES ({i},'LESSON',1,{i*40},'k{i}',{now})")
    q(f"INSERT INTO streak_states (user_id,current_streak,longest_streak,last_activity_date,updated_at) VALUES ({i},{i},{i+4},CURDATE(),{now})")
    q(f"INSERT INTO user_achievements (user_id,achievement_code,unlocked_at) SELECT {i},code,{now} FROM achievements LIMIT {i}")
    q(f"INSERT INTO tutor_conversations (user_id,title,teaching_language,created_at,updated_at) VALUES ({i},'chat','en',{now},{now})")
tables = q("SHOW TABLES").split()
cols = {t:q(f"SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position) FROM information_schema.columns WHERE table_schema='upgrade' AND table_name='{t}'").strip() for t in tables}
def dump(t): return sorted(q(f"SELECT {cols[t]} FROM `{t}`").splitlines())
before={t:dump(t) for t in tables}
for f in files:
    if version(f) > 21: apply(f)
bad=[]
for t in tables:
    after=dump(t)
    missing=[r for r in before[t] if r not in after]
    if missing: bad.append((t,len(missing),missing[:2]))
    elif len(after)!=len(before[t]): print(f"{t}: {len(before[t])} -> {len(after)} rows")
print("tables checked",len(tables),"| changed or lost rows:",bad or "none")
failures = [f"changed or lost rows: {bad}"] if bad else []
for name, sql, expected in [
        ("existing courses left outside Czech", "SELECT COUNT(*) FROM courses WHERE language_id<>1", "0"),
        ("XP tagged Czech", "SELECT SUM(xp_amount) FROM xp_transactions WHERE language_id=1", "240"),
        ("streaks copied", "SELECT COUNT(*) FROM streak_states s JOIN streak_language l ON l.user_id=s.user_id "
         "AND l.language_id=1 AND l.current_streak=s.current_streak AND l.longest_streak=s.longest_streak", "3"),
        ("learners enrolled", "SELECT COUNT(*) FROM user_languages", "3"),
        ("published C1/C2 courses", "SELECT COUNT(*) FROM courses WHERE cefr_code IN ('C1','C2') AND published", "2")]:
    actual = q(sql).strip()
    print(f"{name}: {actual}")
    if actual != expected:
        failures.append(f"{name}: expected {expected}, got {actual}")
if failures:
    sys.exit("\n".join(failures))
print("Upgrade check passed.")
