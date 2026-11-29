"use client";
import { useEffect, useState } from "react";
import { api, type Account } from "@/lib/api";
interface Assignment {
  id: string;
  title: string;
  instructions: string;
  due_at: string;
  closed?: boolean;
  submitted_at?: string | null;
  feedback?: string | null;
}
interface Submission {
  id: string;
  full_name: string;
  text: string;
  submitted_at: string;
  feedback: string | null;
}
export function Assignments() {
  const [teacher, setTeacher] = useState(false);
  const [rows, setRows] = useState<Assignment[]>([]);
  const [classes, setClasses] = useState<{ id: string; name: string }[]>([]);
  const [submissions, setSubmissions] = useState<Submission[]>([]);
  const [selected, setSelected] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    api<Account>("/auth/me")
      .then(async (me) => {
        const isTeacher = me.roles.includes("TEACHER");
        setTeacher(isTeacher);
        const assignments = await api<Assignment[]>(
          `/assignments/${isTeacher ? "teacher" : "student"}`,
        );
        setRows(assignments);
        if (isTeacher) {
          const classrooms = await api<typeof classes>("/teacher/classrooms");
          setClasses(classrooms);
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
      setError(e instanceof Error ? e.message : "Request failed.");
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="space-y-7">
      <h1 className="text-3xl font-semibold">Assignments</h1>
      {error && (
        <p role="alert" className="rounded-lg bg-danger-bg p-4 text-danger">
          {error}
        </p>
      )}
      {teacher && (
        <details className="rounded-xl border border-border bg-white p-6">
          <summary className="cursor-pointer text-xl font-semibold">
            Create an assignment
          </summary>
          <form
            className="mt-5 grid gap-4 md:grid-cols-2"
            onSubmit={(e) => {
              e.preventDefault();
              const input = Object.fromEntries(new FormData(e.currentTarget));
              run(async () => {
                await api("/assignments", {
                  ...input,
                  dueAt: new Date(String(input.dueAt)).toISOString(),
                });
                setRows(await api("/assignments/teacher"));
              });
            }}
          >
            <label className="text-sm font-medium">
              Title
              <input
                name="title"
                required
                maxLength={200}
                className="el-input"
              />
            </label>
            <label className="text-sm font-medium">
              Classroom
              <select required name="classroomId" className="el-input">
                <option value="">Choose classroom</option>
                {classes.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-sm font-medium">
              Due at
              <input
                required
                type="datetime-local"
                name="dueAt"
                className="el-input"
              />
            </label>
            <label className="text-sm font-medium md:col-span-2">
              Instructions
              <textarea
                name="instructions"
                required
                maxLength={50000}
                rows={5}
                className="el-input"
              />
            </label>
            <button disabled={busy} className="el-button">
              Create assignment
            </button>
          </form>
        </details>
      )}
      {rows.length === 0 && (
        <p className="rounded-xl border border-border bg-white p-8 text-muted-foreground">
          No assignments are available.
        </p>
      )}
      {rows.map((row) => (
        <article
          key={row.id}
          className="rounded-xl border border-border bg-white p-6"
        >
          <h2 className="text-xl font-semibold">{row.title}</h2>
          <p className="mt-2 text-sm text-brand">
            Due {new Date(row.due_at).toLocaleString()}
          </p>
          <p className="mt-4 whitespace-pre-wrap text-muted-foreground">
            {row.instructions}
          </p>
          {teacher ? (
            <button
              className="el-button mt-5"
              disabled={busy}
              onClick={() =>
                run(async () => {
                  setSubmissions(
                    await api(`/assignments/${row.id}/submissions`),
                  );
                  setSelected(row.id);
                })
              }
            >
              View submissions
            </button>
          ) : row.submitted_at ? (
            <div className="mt-5 rounded-lg bg-brand-light p-4">
              <p>Submitted {new Date(row.submitted_at).toLocaleString()}</p>
              {row.feedback && (
                <p className="mt-3 whitespace-pre-wrap">
                  Teacher feedback: {row.feedback}
                </p>
              )}
            </div>
          ) : (
            <form
              className="mt-5"
              onSubmit={(e) => {
                e.preventDefault();
                const text = new FormData(e.currentTarget).get("text");
                run(async () => {
                  await api(`/assignments/${row.id}/submit`, { text });
                  setRows(await api("/assignments/student"));
                });
              }}
            >
              <label className="text-sm font-medium">
                Your submission
                <textarea
                  name="text"
                  required
                  maxLength={100000}
                  rows={6}
                  className="el-input"
                />
              </label>
              <button disabled={busy || row.closed} className="el-button mt-4">
                Submit assignment
              </button>
            </form>
          )}
        </article>
      ))}
      {selected && (
        <section className="rounded-xl border border-border bg-white p-6">
          <h2 className="text-xl font-semibold">Student submissions</h2>
          {submissions.length === 0 && (
            <p className="mt-4 text-muted-foreground">No submissions yet.</p>
          )}
          {submissions.map((s) => (
            <form
              key={s.id}
              className="mt-5 space-y-4 border-t border-border pt-5"
              onSubmit={(e) => {
                e.preventDefault();
                const feedback = new FormData(e.currentTarget).get("feedback");
                run(async () => {
                  await api(
                    `/assignments/${selected}/submissions/${s.id}/feedback`,
                    { feedback },
                  );
                  setSubmissions(
                    await api(`/assignments/${selected}/submissions`),
                  );
                });
              }}
            >
              <h3 className="font-semibold">{s.full_name}</h3>
              <p className="whitespace-pre-wrap text-muted-foreground">
                {s.text}
              </p>
              <label className="block text-sm font-medium">
                Feedback
                <textarea
                  name="feedback"
                  required
                  maxLength={20000}
                  defaultValue={s.feedback || ""}
                  className="el-input"
                />
              </label>
              <button disabled={busy} className="el-button">
                Save feedback
              </button>
            </form>
          ))}
        </section>
      )}
    </div>
  );
}
