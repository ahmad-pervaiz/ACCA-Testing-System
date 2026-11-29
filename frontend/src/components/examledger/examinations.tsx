"use client";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { api, type Account } from "@/lib/api";
import type { Attempt } from "@/store/attemptStore";
import { QuestionComposer } from "@/components/examledger/question-composer";
interface Exam {
  id: string;
  title: string;
  status: string;
  classroom: string;
  version_id: string;
  duration_seconds: number;
  mode: string;
  opens_at: string | null;
  closes_at: string | null;
}
const example = JSON.stringify(
  {
    mock_name: "Accounting practice",
    time_limit_minutes: 30,
    pass_percentage: 50,
    questions: [
      {
        question_number: 1,
        question_text: "Which item is a current asset?",
        option_a: "Land",
        option_b: "Inventory",
        option_c: "Goodwill",
        option_d: "Machinery",
        correct_option: "B",
        explanation:
          "Inventory is held for sale in the normal operating cycle.",
        marks: 2,
      },
    ],
  },
  null,
  2,
);
export function Examinations() {
  const router = useRouter();
  const [account, setAccount] = useState<Account>();
  const [exams, setExams] = useState<Exam[]>([]);
  const [classes, setClasses] = useState<{ id: string; name: string }[]>([]);
  const [history, setHistory] = useState<
    { id: string; title: string; status: string; percentage: number | null }[]
  >([]);
  const [bank, setBank] = useState<Record<string, unknown>[]>([]);
  const [questions, setQuestions] = useState(example);
  const [answers, setAnswers] = useState("");
  const [preview, setPreview] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    api<Account>("/auth/me")
      .then(async (me) => {
        setAccount(me);
        if (me.roles.includes("TEACHER")) {
          const rows = await api<Exam[]>("/teacher/examinations");
          setExams(rows);
          const classrooms = await api<typeof classes>("/teacher/classrooms");
          setClasses(classrooms);
          const stored = await api<Record<string, unknown>[]>(
            "/teacher/question-bank",
          );
          setBank(stored);
        } else if (me.roles.includes("STUDENT")) {
          const rows = await api<Exam[]>("/student/examinations");
          setExams(rows);
          const attempts = await api<typeof history>("/student/attempts");
          setHistory(attempts);
        }
      })
      .catch((e) => setError(e.message));
  }, []);
  async function run(work: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await work();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Unable to complete request.");
    } finally {
      setBusy(false);
    }
  }
  function payload(form: HTMLFormElement) {
    const values = Object.fromEntries(new FormData(form));
    return {
      ...values,
      examinationId: values.examinationId || null,
      questions: JSON.parse(questions),
      answers: answers.trim() ? JSON.parse(answers) : null,
      attemptLimit: Number(values.attemptLimit || 1),
      opensAt: values.opensAt
        ? new Date(String(values.opensAt)).toISOString()
        : null,
      closesAt: values.closesAt
        ? new Date(String(values.closesAt)).toISOString()
        : null,
      explanationsReleaseAt: values.explanationsReleaseAt
        ? new Date(String(values.explanationsReleaseAt)).toISOString()
        : null,
    };
  }
  function addQuestion(question: Record<string, unknown>) {
    try {
      const document = JSON.parse(questions);
      if (!Array.isArray(document.questions))
        throw new Error("The examination JSON needs a questions array.");
      const number =
        Math.max(
          0,
          ...document.questions.map(
            (q: { question_number: number }) => q.question_number,
          ),
        ) + 1;
      document.questions.push({ ...question, question_number: number });
      setQuestions(JSON.stringify(document, null, 2));
      setPreview("Question added. Validate the complete examination.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Invalid examination JSON.");
    }
  }
  return (
    <div className="space-y-8">
      <div>
        <p className="text-sm font-semibold text-brand">
          PRACTICE WITH PURPOSE
        </p>
        <h1 className="mt-2 text-3xl font-semibold">Examinations</h1>
        <p className="mt-3 text-muted-foreground">
          Classroom examinations, practice and your attempt history.
        </p>
      </div>
      {error && (
        <p role="alert" className="rounded-lg bg-danger-bg p-4 text-danger">
          {error}
        </p>
      )}
      {account?.roles.includes("TEACHER") && (
        <details className="rounded-xl border border-border bg-white p-6">
          <summary className="cursor-pointer text-xl font-semibold">
            Create an examination from JSON
          </summary>
          <form
            className="mt-6 space-y-5"
            onSubmit={(e) => {
              e.preventDefault();
              const form = e.currentTarget;
              run(async () => {
                await api("/teacher/examinations", payload(form));
                setExams(await api("/teacher/examinations"));
                setPreview("Draft created. Publish it below when ready.");
              });
            }}
          >
            <QuestionComposer onAdd={addQuestion} />
            <label className="block text-sm font-medium">
              Reuse a question from your bank
              <select
                className="el-input"
                defaultValue=""
                onChange={(e) => {
                  const selected = bank.find(
                    (q) => q.versionId === e.target.value,
                  );
                  if (selected) addQuestion(selected);
                  e.target.value = "";
                }}
              >
                <option value="">Choose a stored question</option>
                {bank.map((q) => (
                  <option key={String(q.versionId)} value={String(q.versionId)}>
                    {String(q.bank)} · {String(q.question_text).slice(0, 100)}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm font-medium">
              Create a new examination or revise an existing one
              <select name="examinationId" className="el-input">
                <option value="">New examination</option>
                {exams.map((exam) => (
                  <option key={exam.id} value={exam.id}>
                    {exam.title} — new version
                  </option>
                ))}
              </select>
            </label>
            <div className="grid gap-4 md:grid-cols-2">
              <label className="text-sm font-medium">
                Classroom
                <select name="classroomId" required className="el-input">
                  <option value="">Choose classroom</option>
                  {classes.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm font-medium">
                Mode
                <select name="mode" className="el-input">
                  <option value="EXAMINATION">
                    Examination (answers restricted)
                  </option>
                  <option value="PRACTICE">
                    Practice (review after submission)
                  </option>
                </select>
              </label>
              <label className="text-sm font-medium">
                Attempt limit
                <input
                  className="el-input"
                  type="number"
                  name="attemptLimit"
                  min={1}
                  max={100}
                  defaultValue={1}
                />
              </label>
              {["opensAt", "closesAt", "explanationsReleaseAt"].map(
                (field, i) => (
                  <label key={field} className="text-sm font-medium">
                    {
                      [
                        "Opens at (optional)",
                        "Closes at (optional)",
                        "Release explanations at (optional)",
                      ][i]
                    }
                    <input
                      type="datetime-local"
                      name={field}
                      className="el-input"
                    />
                  </label>
                ),
              )}
            </div>
            <label className="block text-sm font-medium">
              Questions or combined JSON
              <input
                type="file"
                accept=".json,application/json"
                className="el-input"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file)
                    run(async () => {
                      if (file.size > 5_000_000)
                        throw new Error("Maximum JSON file size is 5 MB.");
                      setQuestions(await file.text());
                      setPreview("");
                    });
                }}
              />
              <textarea
                className="el-input font-mono text-sm"
                rows={12}
                value={questions}
                onChange={(e) => {
                  setQuestions(e.target.value);
                  setPreview("");
                }}
              />
            </label>
            <label className="block text-sm font-medium">
              Separate answers.json (optional for combined files)
              <input
                type="file"
                accept=".json,application/json"
                className="el-input"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file)
                    run(async () => {
                      if (file.size > 5_000_000)
                        throw new Error("Maximum JSON file size is 5 MB.");
                      setAnswers(await file.text());
                      setPreview("");
                    });
                }}
              />
              <textarea
                className="el-input font-mono text-sm"
                rows={4}
                value={answers}
                onChange={(e) => {
                  setAnswers(e.target.value);
                  setPreview("");
                }}
                placeholder={'[{"question_number":1,"correct_option":"B"}]'}
              />
            </label>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                disabled={busy}
                className="rounded-lg border border-border px-4 py-3"
                onClick={(e) => {
                  const form = e.currentTarget.form!;
                  run(async () => {
                    const result = await api<{
                      title: string;
                      questions: unknown[];
                      durationSeconds: number;
                    }>("/teacher/examinations/preview", payload(form));
                    setPreview(
                      `${result.title}: ${result.questions.length} questions, ${result.durationSeconds / 60} minutes. Validated by the server.`,
                    );
                  });
                }}
              >
                Validate import
              </button>
              <button disabled={busy} className="el-button">
                Create draft
              </button>
            </div>
            {preview && (
              <p
                role="status"
                className="rounded-lg bg-brand-light p-4 text-brand"
              >
                {preview}
              </p>
            )}
          </form>
        </details>
      )}
      <section>
        <h2 className="mb-4 text-xl font-semibold">Available examinations</h2>
        {exams.length === 0 ? (
          <p className="rounded-xl border border-border bg-white p-6 text-muted-foreground">
            No examinations are available yet.
          </p>
        ) : (
          <div className="grid gap-4 md:grid-cols-2">
            {exams.map((exam) => (
              <article
                key={exam.version_id}
                className="rounded-xl border border-border bg-white p-6"
              >
                <p className="text-sm text-brand">
                  {exam.classroom} · {exam.mode}
                </p>
                <h3 className="mt-3 text-xl font-semibold">{exam.title}</h3>
                <p className="mt-3 text-muted-foreground">
                  {exam.duration_seconds / 60} minutes · {exam.status}
                </p>
                {exam.opens_at && (
                  <p className="mt-2 text-sm">
                    Opens: {new Date(exam.opens_at).toLocaleString()}
                  </p>
                )}
                {exam.closes_at && (
                  <p className="mt-2 text-sm">
                    Closes: {new Date(exam.closes_at).toLocaleString()}
                  </p>
                )}
                <div className="mt-5">
                  {account?.roles.includes("TEACHER") ? (
                    exam.status === "DRAFT" && (
                      <button
                        disabled={busy}
                        className="el-button"
                        onClick={() =>
                          run(async () => {
                            await api(
                              `/teacher/examinations/${exam.id}/publish`,
                              {},
                            );
                            setExams(await api("/teacher/examinations"));
                          })
                        }
                      >
                        Publish examination
                      </button>
                    )
                  ) : (
                    <button
                      disabled={busy}
                      className="el-button"
                      onClick={() =>
                        run(async () => {
                          const attempt = await api<Attempt>(
                            `/examinations/${exam.version_id}/attempts`,
                            {},
                          );
                          router.push(`/attempts/${attempt.id}`);
                        })
                      }
                    >
                      Start or resume
                    </button>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
      {account?.roles.includes("STUDENT") && (
        <section>
          <h2 className="mb-4 text-xl font-semibold">Your attempt history</h2>
          {history.length === 0 ? (
            <p className="text-muted-foreground">
              Your attempts will appear here.
            </p>
          ) : (
            history.map((attempt) => (
              <Link
                key={attempt.id}
                href={`/attempts/${attempt.id}`}
                className="mb-3 flex justify-between gap-3 rounded-lg border border-border bg-white p-5"
              >
                <span>{attempt.title}</span>
                <span className="font-medium text-brand">
                  {attempt.percentage === null
                    ? attempt.status
                    : `${attempt.percentage}%`}
                </span>
              </Link>
            ))
          )}
        </section>
      )}
    </div>
  );
}
