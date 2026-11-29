"use client";
import { useEffect, useState } from "react";
import Link from "next/link";
import { api } from "@/lib/api";
export function TeacherDirectory() {
  const [teachers, setTeachers] = useState<
    { id: string; full_name: string; biography: string }[]
  >([]);
  const [subjects, setSubjects] = useState<
    { id: string; name: string; code: string }[]
  >([]);
  const [subject, setSubject] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    api<typeof subjects>("/catalog/subjects")
      .then(setSubjects)
      .catch((e) => setError(e.message));
  }, []);
  useEffect(() => {
    let current = true;
    api<typeof teachers>(
      `/teachers${subject ? "?subjectId=" + encodeURIComponent(subject) : ""}`,
    )
      .then((data) => {
        if (current) {
          setTeachers(data);
          setError("");
        }
      })
      .catch((e) => {
        if (current) setError(e.message);
      })
      .finally(() => {
        if (current) setLoading(false);
      });
    return () => {
      current = false;
    };
  }, [subject]);
  return (
    <>
      <p className="text-sm font-semibold text-brand">LEARN WITH CONFIDENCE</p>
      <h1 className="mt-3 text-4xl font-semibold">Find your teacher</h1>
      <p className="mt-4 text-muted-foreground">
        Discover verified teachers by subject. Ask your teacher for a classroom
        invitation.
      </p>
      <label className="my-8 block max-w-sm text-sm font-medium">
        Subject
        <select
          className="el-input"
          value={subject}
          onChange={(e) => {
            setLoading(true);
            setSubject(e.target.value);
          }}
        >
          <option value="">All subjects</option>
          {subjects.map((s) => (
            <option key={s.id} value={s.id}>
              {s.code} — {s.name}
            </option>
          ))}
        </select>
      </label>
      {error && (
        <p role="alert" className="text-danger">
          {error}
        </p>
      )}
      {loading ? (
        <p role="status">Loading teachers…</p>
      ) : teachers.length === 0 ? (
        <p className="rounded-xl border border-border bg-white p-8 text-muted-foreground">
          No verified teachers are listed for this subject yet.
        </p>
      ) : (
        <div className="grid gap-5 md:grid-cols-3">
          {teachers.map((t) => (
            <article
              key={t.id}
              className="rounded-xl border border-border bg-white p-6"
            >
              <p className="text-sm font-medium text-brand">Verified teacher</p>
              <h2 className="mt-3 text-xl font-semibold"><Link href={`/teachers/${t.id}`} className="hover:underline">{t.full_name}</Link></h2>
              <p className="mt-3 text-muted-foreground">
                {t.biography ||
                  "Ask this teacher about available subjects and classrooms."}
              </p>
            </article>
          ))}
        </div>
      )}
    </>
  );
}
