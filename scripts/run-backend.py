#!/usr/bin/env python3
"""Local-only launcher; production must use explicit deployment configuration."""
import os
from pathlib import Path
import subprocess

env = os.environ.copy()
for line in Path('.env').read_text().splitlines():
    if line.startswith('DATABASE_PASSWORD='):
        env['DATABASE_PASSWORD'] = line.split('=', 1)[1].strip().strip('"')
env['SESSION_COOKIE_SECURE'] = 'false'
raise SystemExit(subprocess.call(['/usr/lib/jvm/java-21-openjdk-amd64/bin/java', '-jar', 'backend/target/examledger-api-0.1.0-SNAPSHOT.jar'], env=env))
