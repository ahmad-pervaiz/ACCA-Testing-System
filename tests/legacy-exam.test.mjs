import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';

// Exercise the actual legacy grading code without touching Google Sheets.
function fixture() {
  const context = vm.createContext({ console });
  vm.runInContext(fs.readFileSync('google-apps-script/Code.gs', 'utf8'), context);
  const rows = [];
  const questions = [
    { question_number: 1, marks: 2, correct_option: 'B', explanation: 'Private' },
    { question_number: 2, marks: 3, correct_option: 'D', explanation: 'Private' },
  ];
  context.sheet_ = () => ({ appendRow: row => rows.push(row), getRange: () => ({ setValue() {} }) });
  context.findRow_ = () => null;
  context.findSessionRow_ = () => ({ StartedAt: new Date().toISOString(), _row: 2 });
  context.getMockRow_ = () => ({ MockID: 'mock-1', MockName: 'Fixture', Status: 'published', QuestionsJSON: JSON.stringify(questions), TimeLimitMinutes: 10 });
  return { context, rows };
}

for (const [name, responses, score, correct, incorrect, blank] of [
  ['all correct', { 1: 'B', 2: 'D' }, 5, 2, 0, 0],
  ['all wrong', { 1: 'A', 2: 'A' }, 0, 0, 2, 0],
  ['all blank', {}, 0, 0, 0, 2],
  ['partial weighted score', { 2: 'D' }, 3, 1, 0, 1],
  ['mixed responses', { 1: 'B', 2: 'A' }, 2, 1, 1, 0],
  ['unknown question ignored', { 999: 'B' }, 0, 0, 0, 2],
  ['invalid option earns no marks', { 1: 'Z' }, 0, 0, 1, 1],
]) {
  test(`grading: ${name}`, () => {
    const { context, rows } = fixture();
    const result = context.submitExam_({ mockId: 'mock-1', accaId: 'student-1', responses, marks_obtained: 999 });
    assert.equal(result.marks_obtained, score);
    assert.equal(result.total_marks, 5);
    assert.equal(result.percentage, score / 5 * 100);
    assert.equal(result.correct_count, correct);
    assert.equal(result.incorrect_count, incorrect);
    assert.equal(result.unattempted_count, blank);
    assert.equal(rows.length, 1);
  });
}

test('student examination payload excludes keys and explanations', () => {
  const { context } = fixture();
  const result = context.getMockForExam_('mock-1');
  assert.equal(result.questions.length, 2);
  for (const question of result.questions) {
    assert.equal(Object.hasOwn(question, 'correct_option'), false);
    assert.equal(Object.hasOwn(question, 'explanation'), false);
  }
});

test('repeat submission returns existing result without writing', () => {
  const { context, rows } = fixture();
  context.findRow_ = () => ({ MockID: 'mock-1', MarksObtained: 4 });
  assert.equal(context.submitExam_({ mockId: 'mock-1', accaId: 'student-1' }).marks_obtained, 4);
  assert.equal(rows.length, 0);
});

test('save refuses missing and submitted sessions', () => {
  const { context } = fixture();
  for (const session of [null, { Submitted: true }, { Submitted: 'TRUE' }]) {
    context.findSessionRow_ = () => session;
    assert.equal(context.saveProgress_({}).ok, false);
  }
});

test('begin refuses an already completed examination', () => {
  const { context } = fixture();
  context.findRow_ = () => ({ MockID: 'mock-1' });
  assert.throws(() => context.beginExam_({}), /already completed/);
});

// Explicitly pending security acceptance tests: these are known gaps, not passes.
test.todo('reject direct student API requests without authenticated identity');
test.todo('reject response changes after the authoritative deadline');
test.todo('reject submission when no attempt was started');
