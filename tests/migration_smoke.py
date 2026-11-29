#!/usr/bin/env python3
"""Rehearse generated import SQL in a disposable database, never the application DB."""
import csv
import importlib.util
import json
import subprocess
import tempfile
from pathlib import Path
from uuid import uuid4

spec = importlib.util.spec_from_file_location('legacy_import', 'scripts/migration/prepare_legacy_import.py')
migration = importlib.util.module_from_spec(spec)
spec.loader.exec_module(migration)


def csv_file(root, name, rows):
    with (root / (name + '.csv')).open('w', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)


def fixture(root):
    csv_file(root, 'Students', [{'AccaId': 'fixture-1', 'FullName': "O'Neil", 'Email': 'fixture@example.test', 'Batch': 'Batch A', 'PasswordHash': 'DO_NOT_IMPORT_HASH', 'PasswordSalt': 'DO_NOT_IMPORT_SALT'}])
    question = {'question_number': 1, 'question_text': "What's an asset?", 'option_a': 'Land', 'option_b': 'Inventory', 'option_c': 'Cash', 'option_d': 'Equipment', 'correct_option': 'B', 'marks': 2}
    csv_file(root, 'Mocks', [{'MockID': 'mock-1', 'MockName': 'Fixture exam', 'Subject': 'FA', 'TimeLimitMinutes': '30', 'PassPercentage': '50', 'Batches': '["Batch A"]', 'Status': 'published', 'QuestionsJSON': json.dumps([question])}])
    csv_file(root, 'Results', [{'MockID': 'mock-1', 'AccaId': 'fixture-1', 'Batch': 'Batch A', 'MarksObtained': '2', 'TotalMarks': '2', 'Percentage': '100', 'TimeTakenSeconds': '60', 'SubmissionTime': '2026-01-01T12:00:00Z', 'ResponsesJSON': '{"1":"B"}'}])
    csv_file(root, 'Sessions', [{'MockID': 'mock-1', 'AccaId': 'fixture-1', 'Submitted': 'TRUE'}])


def docker(*args, input=None, check=True):
    result = subprocess.run(['docker', 'compose', 'exec', '-T', 'database', *args], input=input, text=True, capture_output=True)
    if check and result.returncode:
        raise RuntimeError(result.stderr)
    return result


def main():
    teacher = str(uuid4())
    database = 'examledger_import_test_' + uuid4().hex[:12]
    with tempfile.TemporaryDirectory(prefix='examledger-import-') as folder:
        root = Path(folder)
        fixture(root)
        report, sql = migration.prepare(root, teacher)
        assert not report['errors']
        assert 'DO_NOT_IMPORT_HASH' not in sql and 'DO_NOT_IMPORT_SALT' not in sql
        assert "O''Neil" in sql
        docker('createdb', '-U', 'examledger', database)
        try:
            ddl = '\n'.join(path.read_text() for path in sorted(Path('backend/src/main/resources/db/migration').glob('V*.sql')))
            setup = f"INSERT INTO users(id,email,full_name,status,email_verified_at) VALUES ('{teacher}','teacher@example.test','Fixture teacher','ACTIVE',now()); INSERT INTO teacher_profiles(user_id,verification_status) VALUES ('{teacher}','APPROVED');"
            docker('psql', '-U', 'examledger', '-d', database, '-v', 'ON_ERROR_STOP=1', input=ddl + '\n' + setup)
            docker('psql', '-U', 'examledger', '-d', database, '-v', 'ON_ERROR_STOP=1', input=sql)
            counts = docker('psql', '-U', 'examledger', '-d', database, '-Atc', "select count(*) from users where status='RESET_REQUIRED' and password_hash is null; select count(*) from results where percentage=100; select count(*) from enrollments where status='APPROVED';").stdout.strip().splitlines()
            assert counts == ['1', '1', '1'], counts
            assert docker('psql', '-U', 'examledger', '-d', database, '-v', 'ON_ERROR_STOP=1', input=sql, check=False).returncode != 0
            print('PASS normalized PostgreSQL import, reset-required accounts, historical score and duplicate-run protection')
        finally:
            docker('dropdb', '-U', 'examledger', database)
        csv_file(root, 'Sessions', [{'MockID': 'mock-1', 'AccaId': 'fixture-1', 'Submitted': 'FALSE'}])
        report, sql = migration.prepare(root, teacher)
        assert report['errors'] and sql is None
        print('PASS active legacy attempts block cutover')


if __name__ == '__main__':
    main()
