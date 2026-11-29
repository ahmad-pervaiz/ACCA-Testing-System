"use client";
import { useEffect, useState } from "react";
import { api, type Account } from "@/lib/api";
interface Resource {
  id: string;
  title: string;
  description: string;
  kind: string;
  visibility: string;
  external_url: string | null;
  original_filename: string | null;
  teacher: string;
  subject: string;
  chapter: string|null;
  topic: string|null;
  bookmarked: boolean;
  completed: boolean;
}
export function Resources() {
  const [rows, setRows] = useState<Resource[]>([]);
  const [account, setAccount] = useState<Account>();
  const [subjects, setSubjects] = useState<{ id: string; name: string }[]>([]);
  const [classes, setClasses] = useState<{ id: string; name: string }[]>([]);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const [search, setSearch] = useState("");
  useEffect(() => {
    api<Resource[]>("/resources")
      .then(setRows)
      .catch((e) => setError(e.message));
    api<typeof subjects>("/catalog/subjects")
      .then(setSubjects)
      .catch((e) => setError(e.message));
    api<Account>("/auth/me")
      .then(async (me) => {
        setAccount(me);
        if (me.roles.includes("TEACHER")) {
          const values = await api<typeof classes>("/teacher/classrooms");
          setClasses(values);
        }
      })
      .catch(() => {});
  }, []);
  async function run(work: () => Promise<void>) {
    setError("");
    setMessage("");
    setBusy(true);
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
      <div>
        <p className="text-sm font-semibold text-brand">YOUR STUDY LIBRARY</p>
        <h1 className="mt-3 text-3xl font-semibold">Learning resources</h1>
        <p className="mt-3 text-muted-foreground">
          Browse authorized notes, documents and learning links.
        </p>
      </div>
      {error && (
        <p role="alert" className="rounded-lg bg-danger-bg p-4 text-danger">
          {error}
        </p>
      )}
      {message && (
        <p role="status" className="rounded-lg bg-brand-light p-4 text-brand">
          {message}
        </p>
      )}
      {account?.roles.includes("TEACHER") && (
        <details className="rounded-xl border border-border bg-white p-6">
          <summary className="cursor-pointer text-xl font-semibold">
            Share a resource
          </summary>
          <form
            className="mt-5 grid gap-4 md:grid-cols-2"
            onSubmit={(e) => {
              e.preventDefault();
              const form = new FormData(e.currentTarget);
              run(async () => {
                const metadata = {
                  subjectId: form.get("subjectId"),
                chapter: form.get("chapter")||null, topic: form.get("topic")||null,
                  classroomId: form.get("classroomId") || null,
                  title: form.get("title"),
                  description: form.get("description"),
                  visibility: form.get("visibility"),
                  kind: form.get("kind"),
                  externalUrl: form.get("externalUrl") || null,
                };
                const file = form.get("file") as File;
                if (file?.size) {
                  const upload = new FormData();
                  upload.set(
                    "metadata",
                    new Blob([JSON.stringify(metadata)], {
                      type: "application/json",
                    }),
                  );
                  upload.set("file", file);
                  await api("/resources/upload", upload);
                } else await api("/resources", metadata);
                setRows(await api("/resources"));
                setMessage("Resource shared.");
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
              Subject
              <select name="subjectId" required className="el-input">
                <option value="">Choose subject</option>
                {subjects.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-sm font-medium">
              Visibility
              <select name="visibility" className="el-input">
                <option value="CLASSROOM">Classroom members</option>
                <option value="PRIVATE">Only me</option>
                <option value="PUBLIC">Public</option>
              </select>
            </label>
            <label className="text-sm font-medium">
              Classroom
              <select name="classroomId" className="el-input">
                <option value="">Choose classroom</option>
                {classes.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-sm font-medium">
              Type
              <select name="kind" className="el-input">
                {[
                  "DOCUMENT",
                  "IMAGE",
                  "REVISION_NOTE",
                  "PRACTICE",
                  "PAST_PAPER",
                  "STUDY_GUIDE",
                  "LECTURE",
                  "LINK",
                  "ANNOUNCEMENT",
                ].map((type) => (
                  <option key={type}>{type}</option>
                ))}
              </select>
            </label>
            <label className="text-sm font-medium">
              External or recorded lecture link
              <input
                name="externalUrl"
                type="url"
                className="el-input"
                maxLength={2000}
              />
            </label>
            <label className="text-sm font-medium">Chapter<input name="chapter" maxLength={160} className="el-input"/></label><label className="text-sm font-medium">Topic<input name="topic" maxLength={160} className="el-input"/></label>
<label className="text-sm font-medium md:col-span-2">
              Description / notes
              <textarea
                name="description"
                maxLength={20000}
                rows={5}
                className="el-input"
              />
            </label>
            <label className="text-sm font-medium md:col-span-2">
              File (optional; up to 20 MB)
              <input
                name="file"
                type="file"
                accept=".pdf,.docx,.pptx,.xlsx,.png,.jpg,.jpeg"
                className="el-input"
              />
              <span className="mt-2 block font-normal text-muted-foreground">
                Upload only materials you have permission to share. Choose a
                file or an external link.
              </span>
            </label>
            <button disabled={busy} className="el-button">
              Share resource
            </button>
          </form>
        </details>
      )}
      <form
        className="flex flex-wrap gap-3"
        onSubmit={(e) => {
          e.preventDefault();
          run(async () => {
            setRows(
              await api(`/resources?search=${encodeURIComponent(search)}`),
            );
          });
        }}
      >
        <label className="flex-1 text-sm font-medium">
          Search resources
          <input
            className="el-input"
            maxLength={200}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </label>
        <button disabled={busy} className="el-button self-end">
          Search
        </button>
      </form>
      {rows.length === 0 ? (
        <p className="rounded-xl border border-border bg-white p-8 text-muted-foreground">
          No resources match your search or classroom access.
        </p>
      ) : (
        <div className="grid gap-5 md:grid-cols-2">
          {rows.map((row) => (
            <article
              key={row.id}
              className="rounded-xl border border-border bg-white p-6"
            >
              <p className="text-sm font-medium text-brand">
                {row.subject}{row.chapter?` · ${row.chapter}`:""}{row.topic?` · ${row.topic}`:""} · {row.kind.replaceAll("_", " ")}
              </p>
              <h2 className="mt-3 text-xl font-semibold">{row.title}</h2>
              <p className="mt-2 text-sm text-muted-foreground">
                Shared by {row.teacher} · {row.visibility}
              </p>
              <p className="mt-4 whitespace-pre-wrap text-muted-foreground">
                {row.description}
              </p>
              <div className="mt-5 flex flex-wrap gap-3">
                {row.original_filename && (
                  <a
                    className="el-button"
                    href={`/api/resources/${row.id}/file`}
                  >
                    Download document
                  </a>
                )}
                {row.external_url && (
                  <a
                    className="el-button"
                    href={row.external_url}
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    Open learning link
                  </a>
                )}
                {account?.roles.includes("STUDENT") && (
                  <>
                    {["bookmark", "complete"].map((action) => (
                      <button
                        key={action}
                        disabled={
                          busy ||
                          (action === "bookmark"
                            ? row.bookmarked
                            : row.completed)
                        }
                        className="rounded-lg border border-border px-3 py-2 text-sm disabled:opacity-50"
                        onClick={() =>
                          run(async () => {
                            await api(`/resources/${row.id}/${action}`, {});
                            setRows(await api("/resources"));
                          })
                        }
                      >
                        {action === "bookmark"
                          ? row.bookmarked
                            ? "Bookmarked"
                            : "Bookmark"
                          : row.completed
                            ? "Completed"
                            : "Mark complete"}
                      </button>
                    ))}
                  </>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
