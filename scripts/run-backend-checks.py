#!/usr/bin/env python3
"""Run integration checks using the local disposable database, without printing secrets."""
import os
from pathlib import Path
import subprocess
import sys

env = os.environ.copy()
for line in Path('.env').read_text().splitlines():
    if line.startswith('DATABASE_PASSWORD='):
        env['DATABASE_PASSWORD'] = line.split('=', 1)[1].strip().strip('"')
env['EXAMLEDGER_DB_TESTS'] = 'true'
env.setdefault('JAVA_HOME', '/usr/lib/jvm/java-21-openjdk-amd64')
command = sys.argv[1:] or ['mvn']
raise SystemExit(subprocess.call(command + ['-B', '-f', 'backend/pom.xml', 'verify'], env=env))
