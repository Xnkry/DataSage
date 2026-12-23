#!/usr/bin/env python3
"""Exercise real MariaDB and JavaFX using disposable local database resources.
Requires local socket-authenticated MariaDB administration and xvfb-run.
Never reads .env or uses the existing datasage database.
"""
import os
from pathlib import Path
import secrets
import subprocess

ROOT = Path(__file__).resolve().parents[1]
name = "datasage_test_" + secrets.token_hex(5)
user = "ds_test_" + secrets.token_hex(5)
password = secrets.token_hex(32)


def sql(statement):
    result = subprocess.run(
        ["mariadb", "--protocol=socket", "--batch", "--skip-column-names"],
        input=statement, text=True, capture_output=True, check=False,
    )
    if result.returncode:
        raise RuntimeError("Isolated test database operation failed. Check local admin permissions.")
    return result.stdout


sql("CREATE DATABASE " + name + ";")
try:
    schema = (ROOT / "database/schema.sql").read_text()
    schema = schema.replace("CREATE DATABASE IF NOT EXISTS datasage;", "").replace("USE datasage;", "USE " + name + ";")
    sql(schema)
    for host in ["localhost", "127.0.0.1"]:
        sql("CREATE USER '" + user + "'@'" + host + "' IDENTIFIED BY '" + password + "'; "
            "GRANT SELECT,INSERT,UPDATE,DELETE ON " + name + ".* TO '" + user + "'@'" + host + "';")
    env = dict(os.environ, DB_HOST="127.0.0.1", DB_PORT="3306", DB_NAME=name,
               DB_USER=user, DB_PASSWORD=password, DATASAGE_TEST_DB="true")
    result = subprocess.run(["rtk", "proxy", "xvfb-run", "-a", "mvn", "-q", "-Ddatasage.ui.tests=true", "test"],
                            cwd=ROOT, env=env, check=False)
    print("Isolated MariaDB + JavaFX test exit:", result.returncode)
    raise SystemExit(result.returncode)
finally:
    sql("DROP DATABASE " + name + ";")
    for host in ["localhost", "127.0.0.1"]:
        sql("DROP USER IF EXISTS '" + user + "'@'" + host + "';")
    print("Removed disposable test database and users. Existing datasage records were not used.")
