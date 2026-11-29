#!/usr/bin/env python3
"""Validate four Sheets CSV exports and prepare an atomic PostgreSQL import.

No network access or database writes. The generated SQL contains personal data;
keep it private, review it, and apply only to a rehearsed migration database.
"""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
from decimal import Decimal, ROUND_HALF_UP
from datetime import datetime, timedelta, timezone
from urllib.parse import urlparse
from uuid import UUID, uuid5, NAMESPACE_URL


def ident(kind, value):
    return str(uuid5(NAMESPACE_URL, 'examledger/legacy/' + kind + '/' + str(value)))


def literal(value):
    if value is None:
        return 'NULL'
    if isinstance(value, bool):
        return 'TRUE' if value else 'FALSE'
    return "'" + str(value).replace("'", "''") + "'"


def timestamp(value):
    return datetime.fromisoformat(value.replace('Z', '+00:00')).astimezone(timezone.utc)


def prepare(source, teacher_id):
    UUID(teacher_id)
    errors = []
    tables = {}
    checksum = hashlib.sha256()
    for name in ['Students', 'Mocks', 'Sessions', 'Results']:
        path = source / (name + '.csv')
        raw = path.read_bytes()
        checksum.update(name.encode() + b'\0' + raw)
        with path.open(encoding='utf-8-sig', newline='') as stream:
            tables[name] = list(csv.DictReader(stream))
    students = {}
    emails = set()
    mocks = {}
    results = {}

    def fail(table, row, message):
        errors.append({'table': table, 'row': row, 'message': message})

    for index, row in enumerate(tables['Students'], 2):
        try:
            key = row['AccaId'].strip()
            email = row['Email'].strip().lower()
            if not key or len(key) > 100 or key in students or email in emails:
                raise ValueError('Duplicate or invalid student identifier/email')
            if '@' not in email or '.' not in email.rsplit('@', 1)[1] or len(email) > 254:
                raise ValueError('Invalid email')
            if not row['FullName'].strip() or len(row['FullName']) > 160:
                raise ValueError('Invalid student name')
            if len(row['Batch']) > 160:
                raise ValueError('Invalid batch')
            students[key] = row
            emails.add(email)
        except (KeyError, ValueError) as error:
            fail('Students', index, str(error))
    for index, row in enumerate(tables['Mocks'], 2):
        try:
            key = row['MockID']
            if not key or key in mocks:
                raise ValueError('Duplicate or missing mock identifier')
            questions = json.loads(row['QuestionsJSON'])
            batches = json.loads(row['Batches'])
            if not isinstance(questions, list) or not questions or not isinstance(batches, list):
                raise ValueError('Invalid questions or batches')
            if len(row['MockName']) > 200 or not row['MockName'].strip():
                raise ValueError('Invalid examination title')
            if not row['Subject'].strip() or len(row['Subject']) > 32:
                raise ValueError('Invalid subject code')
            if any(not isinstance(batch, str) or not batch or len(batch) > 160 for batch in batches):
                raise ValueError('Invalid batch name')
            numbers = set()
            for q in questions:
                number = q['question_number']
                if not isinstance(number, int) or number < 1 or number in numbers:
                    raise ValueError('Invalid/duplicate question number')
                numbers.add(number)
                if not q['question_text'] or q['correct_option'] not in ['A', 'B', 'C', 'D']:
                    raise ValueError('Missing question or invalid answer key')
                if any(not q.get('option_' + letter) for letter in 'abcd'):
                    raise ValueError('Missing option text')
                if q.get('image_url') and (urlparse(q['image_url']).scheme != 'https' or not urlparse(q['image_url']).hostname):
                    raise ValueError('Question image requires a valid HTTPS URL')
                if Decimal(str(q['marks'])).as_tuple().exponent < -2:
                    raise ValueError('Marks cannot have more than two decimal places')
                if Decimal(str(q['marks'])) <= 0:
                    raise ValueError('Marks must be positive')
            duration = int(row['TimeLimitMinutes']) * 60
            if duration <= 0 or not 0 <= Decimal(row['PassPercentage']) <= 100:
                raise ValueError('Invalid duration/pass percentage')
            if row['Status'] not in ['draft', 'published', 'archived']:
                raise ValueError('Unknown publication status')
            row['_questions'] = sorted(questions, key=lambda q: q['question_number'])
            row['_batches'] = set(batches)
            row['_duration'] = duration
            mocks[key] = row
        except (KeyError, ValueError, TypeError, ArithmeticError) as error:
            fail('Mocks', index, str(error))
    for index, row in enumerate(tables['Results'], 2):
        try:
            key = (row['MockID'], row['AccaId'])
            if key in results or key[0] not in mocks or key[1] not in students:
                raise ValueError('Duplicate result or orphaned mock/student reference')
            mock = mocks[key[0]]
            responses = json.loads(row['ResponsesJSON'] or '{}')
            if not isinstance(responses, dict):
                raise ValueError('Responses must be an object')
            allowed = {str(q['question_number']) for q in mock['_questions']}
            if not set(responses) <= allowed:
                raise ValueError('Response references an unknown question; review historical question versions')
            total = sum(Decimal(str(q['marks'])) for q in mock['_questions'])
            earned = sum(Decimal(str(q['marks'])) for q in mock['_questions'] if responses.get(str(q['question_number'])) == q['correct_option'])
            percentage = (earned / total * 100).quantize(Decimal('.01'), rounding=ROUND_HALF_UP)
            if total != Decimal(row['TotalMarks']) or earned != Decimal(row['MarksObtained']) or percentage != Decimal(row['Percentage']):
                raise ValueError('Historical score differs from current question key; preserve export and resolve version mismatch')
            submitted = timestamp(row['SubmissionTime'])
            seconds = int(row['TimeTakenSeconds'])
            if seconds < 0 or not row['Batch'] or len(row['Batch']) > 160:
                raise ValueError('Invalid duration or batch')
            row['_responses'] = responses
            row['_submitted'] = submitted
            row['_started'] = submitted - timedelta(seconds=max(seconds, 1))
            results[key] = row
            mock['_batches'].add(row['Batch'])
        except (KeyError, ValueError, TypeError, ArithmeticError) as error:
            fail('Results', index, str(error))
    for index, row in enumerate(tables['Sessions'], 2):
        if row.get('Submitted', '').lower() not in ['true', '1']:
            fail('Sessions', index, 'Unsubmitted attempt blocks cutover; complete or reconcile it before migration')
        elif (row.get('MockID'), row.get('AccaId')) not in results:
            fail('Sessions', index, 'Submitted session has no validated result')
    report = {'sourceChecksum': checksum.hexdigest(), 'counts': {name: len(rows) for name, rows in tables.items()}, 'errors': errors,
              'passwordPolicy': 'All imported students require a password reset. Legacy hashes/tokens are not imported.'}
    if errors:
        return report, None
    sql = ['BEGIN;', 'SET LOCAL standard_conforming_strings = on;', "SELECT pg_advisory_xact_lock(hashtext('examledger-legacy-import'));"]
    sql.append("DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM teacher_profiles WHERE user_id=" + literal(teacher_id) + "::uuid AND verification_status='APPROVED') THEN RAISE EXCEPTION 'Provide an approved destination teacher'; END IF; END $$;")
    run_id = ident('run', checksum.hexdigest())

    def insert(table, values, conflict=''):
        sql.append('INSERT INTO ' + table + ' (' + ','.join(values) + ') VALUES (' + ','.join(literal(v) for v in values.values()) + ')' + conflict + ';')

    def mapping(kind, source_id, target):
        insert('legacy_id_mappings', {'source_type': kind, 'source_id': source_id, 'target_id': target, 'migration_run_id': run_id})

    insert('migration_runs', {'id': run_id, 'source_checksum': checksum.hexdigest(), 'status': 'IMPORTED', 'report': json.dumps(report)})
    qualification = ident('qualification', 'ACCA')
    insert('qualifications', {'id': qualification, 'name': 'ACCA (legacy import)'}, ' ON CONFLICT(id) DO NOTHING')
    for key, row in students.items():
        user = ident('student', key)
        insert('users', {'id': user, 'email': row['Email'].strip().lower(), 'full_name': row['FullName'], 'status': 'RESET_REQUIRED'})
        insert('user_roles', {'user_id': user, 'role': 'STUDENT'})
        insert('student_profiles', {'user_id': user, 'legacy_student_id': key, 'legacy_batch': row['Batch']})
        mapping('student', key, user)
    subjects = set()
    classrooms = {}
    versions = {}
    question_ids = {}
    memberships = set()
    for key, row in mocks.items():
        subject = ident('subject', row['Subject'])
        if subject not in subjects:
            insert('subjects', {'id': subject, 'qualification_id': qualification, 'code': row['Subject'], 'name': row['Subject']}, ' ON CONFLICT(id) DO NOTHING')
            insert('teacher_subjects', {'teacher_id': teacher_id, 'subject_id': subject}, ' ON CONFLICT DO NOTHING')
            subjects.add(subject)
        bank = ident('bank', key)
        insert('question_banks', {'id': bank, 'teacher_id': teacher_id, 'name': row['MockName'][:160]})
        for q in row['_questions']:
            question = ident('question', key + ':' + str(q['question_number']))
            qv = ident('question-version', key + ':' + str(q['question_number']))
            question_ids[(key, q['question_number'])] = qv
            insert('questions', {'id': question, 'teacher_id': teacher_id, 'bank_id': bank})
            insert('question_versions', {'id': qv, 'question_id': question, 'teacher_id': teacher_id, 'version': 1, 'kind': 'SINGLE_CHOICE', 'prompt': q['question_text'], 'image_url': q.get('image_url'), 'marks': q['marks']})
            for position, letter in enumerate('ABCD', 1):
                insert('question_options', {'question_version_id': qv, 'option_key': letter, 'text': q['option_' + letter.lower()], 'position': position})
            insert('answer_keys', {'question_version_id': qv, 'answer': json.dumps(q['correct_option']), 'explanation': q.get('explanation', '')})
            mapping('question', key + ':' + str(q['question_number']), qv)
        # Drafts with no assigned batch still retain their questions and examination.
        for batch in sorted(row['_batches'] or {'Unassigned legacy drafts'}):
            class_key = (subject, batch)
            classroom = ident('classroom', teacher_id + ':' + subject + ':' + batch)
            if class_key not in classrooms:
                insert('classrooms', {'id': classroom, 'teacher_id': teacher_id, 'subject_id': subject, 'name': (row['Subject'] + ' — ' + batch)[:160], 'batch': batch})
                classrooms[class_key] = classroom
            exam = ident('exam', key + ':' + batch)
            version = ident('exam-version', key + ':' + batch)
            versions[(key, batch)] = version
            insert('examinations', {'id': exam, 'teacher_id': teacher_id, 'classroom_id': classroom, 'title': row['MockName'], 'status': row['Status'].upper()})
            insert('examination_versions', {'id': version, 'examination_id': exam, 'teacher_id': teacher_id, 'title': row['MockName'], 'version': 1, 'duration_seconds': row['_duration'], 'pass_percentage': row['PassPercentage'], 'published_at': datetime.now(timezone.utc).isoformat() if row['Status'] != 'draft' else None})
            for position, q in enumerate(row['_questions'], 1):
                insert('examination_version_questions', {'examination_version_id': version, 'question_version_id': question_ids[(key, q['question_number'])], 'teacher_id': teacher_id, 'position': position})
            mapping('examination', key + ':' + batch, exam)
            for student_id, student in students.items():
                if student['Batch'] == batch:
                    memberships.add((classroom, ident('student', student_id)))
    for (mock_id, student_id), row in results.items():
        mock = mocks[mock_id]
        classroom = classrooms[(ident('subject', mock['Subject']), row['Batch'])]
        student = ident('student', student_id)
        memberships.add((classroom, student))
        attempt = ident('attempt', mock_id + ':' + student_id)
        version = versions[(mock_id, row['Batch'])]
        insert('attempts', {'id': attempt, 'student_id': student, 'examination_version_id': version, 'attempt_number': 1, 'started_at': row['_started'].isoformat(), 'deadline_at': (row['_started'] + timedelta(seconds=mock['_duration'])).isoformat(), 'submitted_at': row['_submitted'].isoformat(), 'status': 'SUBMITTED'})
        for q in mock['_questions']:
            answer = row['_responses'].get(str(q['question_number']))
            insert('responses', {'attempt_id': attempt, 'examination_version_id': version, 'question_version_id': question_ids[(mock_id, q['question_number'])], 'answer': json.dumps(answer) if answer is not None else None})
        insert('results', {'attempt_id': attempt, 'marks_obtained': row['MarksObtained'], 'total_marks': row['TotalMarks'], 'percentage': row['Percentage'], 'passed': Decimal(row['Percentage']) >= Decimal(mock['PassPercentage']), 'graded_at': row['_submitted'].isoformat()})
        for q in mock['_questions']:
            correct = row['_responses'].get(str(q['question_number'])) == q['correct_option']
            insert('result_items', {'attempt_id': attempt, 'question_version_id': question_ids[(mock_id, q['question_number'])], 'awarded_marks': q['marks'] if correct else 0, 'correct': correct})
        mapping('result', mock_id + ':' + student_id, attempt)
    for classroom, student in memberships:
        insert('enrollments', {'classroom_id': classroom, 'student_id': student, 'status': 'APPROVED'})
    sql.append('COMMIT;')
    return report, '\n'.join(sql) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('--teacher-id', required=True)
    parser.add_argument('--output', type=Path, default=Path('migration-output'))
    args = parser.parse_args()
    os.umask(0o077)
    report, sql = prepare(args.source, args.teacher_id)
    if args.output.exists() and any(args.output.iterdir()):
        parser.error('Use an empty output directory; previous artifacts will not be overwritten.')
    args.output.mkdir(parents=True, exist_ok=True)
    (args.output / 'validation.json').write_text(json.dumps(report, indent=2))
    if sql is None:
        print('Validation failed. Review validation.json; no import SQL was produced.')
        return 1
    (args.output / 'import.sql').write_text(sql)
    print('Validated import.sql prepared. Review and rehearse it before applying; no database was changed.')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
