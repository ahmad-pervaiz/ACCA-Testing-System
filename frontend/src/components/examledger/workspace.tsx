"use client";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { api, type Account } from "@/lib/api";

type Row = Record<string, string | boolean>;
async function loadWorkspace() {
  const account = await api<Account>("/auth/me");
  const subjects = await api<Row[]>("/catalog/subjects");
  let classes: Row[] = [],
    teachers: Row[] = [],
    error = "";
  try {
    if (account.roles.includes("ADMIN"))
      teachers = await api<Row[]>("/admin/teachers");
    if (account.roles.includes("TEACHER"))
      classes = await api<Row[]>("/teacher/classrooms");
    if (account.roles.includes("STUDENT"))
      classes = await api<Row[]>("/student/classrooms");
  } catch (e) {
    error = e instanceof Error ? e.message : "Unable to load your classrooms.";
  }
  return { account, subjects, classes, teachers, error };
}
export function Workspace() {
  const router = useRouter();
  const [account, setAccount] = useState<Account>();
  const [classes, setClasses] = useState<Row[]>([]);
  const [subjects, setSubjects] = useState<Row[]>([]);
  const [teachers, setTeachers] = useState<Row[]>([]);
  const [enrollments, setEnrollments] = useState<Row[]>([]);
  const [selected, setSelected] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const applySnapshot = useCallback(
    (snapshot: Awaited<ReturnType<typeof loadWorkspace>>) => {
      setAccount(snapshot.account);
      setSubjects(snapshot.subjects);
      setClasses(snapshot.classes);
      setTeachers(snapshot.teachers);
      if (snapshot.error) setError(snapshot.error);
    },
    [],
  );
  const refresh = useCallback(
    () => loadWorkspace().then(applySnapshot),
    [applySnapshot],
  );
  useEffect(() => {
    let active = true;
    loadWorkspace()
      .then((snapshot) => {
        if (active) applySnapshot(snapshot);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [applySnapshot]);
  async function action(work: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError("");
    setMessage("");
    try {
      await work();
      setMessage(success);
      await refresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Unable to complete action.");
    } finally {
      setBusy(false);
    }
  }
  async function showEnrollments(id: string) {
    setSelected(id);
    try {
      setEnrollments(await api<Row[]>(`/classrooms/${id}/enrollments`));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Unable to load students.");
    }
  }
  function values(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    return Object.fromEntries(new FormData(event.currentTarget));
  }
  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-sm font-medium text-brand">YOUR WORKSPACE</p>
          <h1 className="mt-2 text-3xl font-semibold">
            {account
              ? `Welcome, ${account.fullName}`
              : "Your learning starts here"}
          </h1>
          <p className="mt-2 text-muted-foreground">
            Manage your classrooms and connections.
          </p>
          <a
            href="/settings"
            className="mt-2 inline-block text-sm font-medium text-brand underline"
          >
            Account settings
          </a>
        </div>
        {account && (
          <button
            className="rounded-lg border border-border bg-white px-4 py-2"
            onClick={() =>
              action(async () => {
                await api("/auth/logout", {});
                router.push("/login");
              }, "Signed out.")
            }
          >
            Sign out
          </button>
        )}
      </div>
      {error && (
        <p
          role="alert"
          className="rounded-lg border border-danger/20 bg-danger-bg p-4 text-danger"
        >
          {error}
        </p>
      )}
      {message && (
        <p role="status" className="rounded-lg bg-brand-light p-4 text-brand">
          {message}
        </p>
      )}
      {!account && (
        <a href="/login" className="inline-block el-button">
          Sign in
        </a>
      )}
      {account?.roles.includes("STUDENT") && (
        <section className="rounded-xl border border-border bg-white p-6">
          <h2 className="text-xl font-semibold">Join a classroom</h2>
          <p className="mt-2 text-muted-foreground">
            Enter the invitation code shared by your teacher. Most classrooms
            require approval.
          </p>
          <form
            className="mt-4 flex flex-wrap items-end gap-3"
            onSubmit={(e) => {
              const input = values(e);
              action(
                () => api("/enrollments", input),
                "Enrollment request received. Check your classroom status below.",
              );
            }}
          >
            <label className="flex-1 text-sm font-medium">
              Invitation code
              <input
                name="code"
                required
                maxLength={128}
                className="el-input"
              />
            </label>
            <button disabled={busy} className="el-button">
              Request enrollment
            </button>
          </form>
        </section>
      )}
      {account?.roles.includes("TEACHER") && (
        <section className="rounded-xl border border-border bg-white p-6">
          <h2 className="text-xl font-semibold">Create a classroom</h2><a href="/profile" className="mt-2 inline-block text-sm font-medium text-brand underline">Edit your teacher profile</a>
          <p className="mt-2 text-muted-foreground">
            Verified teachers can create subject and batch workspaces.
          </p>
          <form
            className="mt-5 grid items-end gap-4 md:grid-cols-2"
            onSubmit={(e) => {
              const input = values(e);
              action(
                () =>
                  api("/classrooms", {
                    ...input,
                    autoEnroll: input.autoEnroll === "on",
                  }),
                "Classroom created.",
              );
            }}
          >
            <label className="text-sm font-medium">
              Classroom name
              <input
                className="el-input"
                name="name"
                maxLength={160}
                required
              />
            </label>
            <label className="text-sm font-medium">
              Batch
              <input
                className="el-input"
                name="batch"
                maxLength={160}
                required
              />
            </label>
            <label className="text-sm font-medium">
              Subject
              <select className="el-input" name="subjectId" required>
                <option value="">Select a subject</option>
                {subjects.map((s) => (
                  <option key={String(s.id)} value={String(s.id)}>
                    {s.qualification} · {s.code} — {s.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="flex items-center gap-3 py-3">
              <input type="checkbox" name="autoEnroll" />
              Automatically approve valid invitation codes
            </label>
            <button disabled={busy} className="el-button">
              Create classroom
            </button>
          </form>
        </section>
      )}
      {account && !account.roles.includes("ADMIN") && (
        <section>
          <h2 className="mb-4 text-xl font-semibold">Your classrooms</h2>
          {classes.length === 0 ? (
            <p className="rounded-xl border border-border bg-white p-8 text-muted-foreground">
              No classrooms yet. Your classrooms will appear here.
            </p>
          ) : (
            <div className="grid gap-4 md:grid-cols-2">
              {classes.map((c) => (
                <article
                  key={String(c.id)}
                  className="rounded-xl border border-border bg-white p-6"
                >
                  <p className="text-sm font-medium text-brand">{c.subject}</p>
                  <h3 className="mt-2 text-xl font-semibold">{c.name}</h3>
                  <p className="mt-2 text-muted-foreground">
                    {c.batch}
                    {c.teacher ? ` · ${c.teacher}` : ""}
                  </p>
                  {c.status && (
                    <p className="mt-4 text-sm font-semibold text-brand">
                      Enrollment: {c.status}
                    </p>
                  )}
                  {account.roles.includes("TEACHER") && (
                    <div className="mt-5 flex flex-wrap gap-3">
                      <button
                        disabled={busy}
                        className="el-button"
                        onClick={() =>
                          action(async () => {
                            const result = await api<{ code: string }>(
                              `/classrooms/${c.id}/invitation`,
                              {},
                            );
                            window.prompt(
                              "Share this code. Previous codes have been revoked. Valid for 7 days.",
                              result.code,
                            );
                          }, "New invitation generated.")
                        }
                      >
                        Generate invitation
                      </button>
                      <button
                        className="rounded-lg border border-border px-4 py-2"
                        onClick={() => showEnrollments(String(c.id))}
                      >
                        Manage students
                      </button>
                    </div>
                  )}
                </article>
              ))}
            </div>
          )}
        </section>
      )}
      {selected && (
        <section className="rounded-xl border border-border bg-white p-6">
          <h2 className="text-xl font-semibold">Enrollment requests</h2>
          {enrollments.length === 0 ? (
            <p className="mt-4 text-muted-foreground">No requests yet.</p>
          ) : (
            enrollments.map((e) => (
              <div
                key={String(e.student_id)}
                className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4"
              >
                <div>
                  <p className="font-medium">{e.full_name}</p>
                  <p className="text-sm text-muted-foreground">
                    {e.email} · {e.status}
                  </p>
                </div>
                {e.status === "PENDING" && (
                  <div className="flex gap-3">
                    {["APPROVED", "REJECTED"].map((status) => (
                      <button
                        key={status}
                        disabled={busy}
                        className="rounded-lg border border-border px-3 py-2 text-sm"
                        onClick={() =>
                          action(async () => {
                            await api(
                              `/classrooms/${selected}/enrollments/${e.student_id}`,
                              { status },
                            );
                            await showEnrollments(selected);
                          }, "Enrollment updated.")
                        }
                      >
                        {status === "APPROVED" ? "Approve" : "Reject"}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            ))
          )}
        </section>
      )}
      {account?.roles.includes("ADMIN") && (
        <>
          <section className="rounded-xl border border-border bg-white p-6">
            <h2 className="text-xl font-semibold">Subject catalog</h2>
            <form
              className="mt-4 grid gap-4 md:grid-cols-3"
              onSubmit={(e) => {
                const input = values(e);
                action(() => api("/catalog/subjects", input), "Subject added.");
              }}
            >
              {["qualification", "code", "name"].map((name) => (
                <label key={name} className="text-sm font-medium capitalize">
                  {name}
                  <input
                    name={name}
                    required
                    maxLength={name === "code" ? 32 : 160}
                    className="el-input"
                  />
                </label>
              ))}
              <button disabled={busy} className="el-button">
                Add subject
              </button>
            </form>
          </section>
          <section className="rounded-xl border border-border bg-white p-6">
            <h2 className="text-xl font-semibold">Teacher verification</h2>
            {teachers.length === 0 && (
              <p className="mt-4 text-muted-foreground">
                No verified-email teacher accounts to review.
              </p>
            )}
            {teachers.map((t) => (
              <form
                key={String(t.id)}
                className="mt-5 grid items-end gap-3 border-t border-border pt-5 md:grid-cols-3"
                onSubmit={(e) => {
                  const input = values(e);
                  action(
                    () => api(`/admin/teachers/${t.id}/verification`, input),
                    "Teacher verification updated.",
                  );
                }}
              >
                <div>
                  <p className="font-semibold">{t.full_name}</p>
                  <p className="text-sm text-muted-foreground">
                    {t.email} · {t.verification_status}
                  </p>
                </div>
                <label className="text-sm font-medium">
                  Decision
                  <select name="status" className="el-input">
                    <option value="APPROVED">Approve</option>
                    <option value="REJECTED">Reject</option>
                  </select>
                </label>
                <label className="text-sm font-medium">
                  Reason
                  <input
                    name="reason"
                    required
                    maxLength={2000}
                    className="el-input"
                  />
                </label>
                <button disabled={busy} className="el-button">
                  Save decision
                </button>
              </form>
            ))}
          </section>
        </>
      )}
    </div>
  );
}
