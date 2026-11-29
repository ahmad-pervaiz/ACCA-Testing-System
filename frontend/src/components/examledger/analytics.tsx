"use client";
import { useEffect, useState } from "react";
import { api, type Account } from "@/lib/api";
type Cell = string | number | boolean | null;
export function Analytics() {
  const [data, setData] =
    useState<Record<string, Record<string, Cell>[] | string[]>>();
  const [teacher, setTeacher] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    api<Account>("/auth/me")
      .then(async (account) => {
        const isTeacher = account.roles.includes("TEACHER");
        setTeacher(isTeacher);
        const result = await api<
          Record<string, Record<string, Cell>[] | string[]>
        >(`/analytics/${isTeacher ? "teacher" : "student"}`);
        setData(result);
      })
      .catch((e) => setError(e.message));
  }, []);
  return (
    <div className="space-y-7">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-sm font-semibold text-brand">
            TURN PRACTICE INTO PROGRESS
          </p>
          <h1 className="mt-3 text-3xl font-semibold">Performance analytics</h1>
        </div>
        {teacher && (
          <div className="flex flex-wrap gap-3">
            {["csv", "xlsx", "pdf"].map((format) => (
              <a
                key={format}
                className="el-button"
                href={`/api/analytics/teacher/results.${format}`}
              >
                Export {format.toUpperCase()}
              </a>
            ))}
          </div>
        )}
      </div>
      {error && (
        <p role="alert" className="text-danger">
          {error}
        </p>
      )}
      {!data && !error && <p role="status">Loading performance…</p>}
      {data &&
        Object.entries(data).map(([section, rows]) => (
          <section
            key={section}
            className="overflow-hidden rounded-xl border border-border bg-white p-6"
          >
            <h2 className="mb-5 text-xl font-semibold capitalize">{section}</h2>
            {rows.length === 0 ? (
              <p className="text-muted-foreground">
                No data yet. Completed examinations will build your performance
                history.
              </p>
            ) : typeof rows[0] === "string" ? (
              <ul className="list-disc space-y-2 pl-5">
                {(rows as string[]).map((text) => (
                  <li key={text}>{text}</li>
                ))}
              </ul>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead>
                    <tr>
                      {Object.keys(rows[0])
                        .filter((key) => key !== "id")
                        .map((key) => (
                          <th
                            className="border-b border-border px-3 py-3 capitalize"
                            key={key}
                          >
                            {key.replaceAll("_", " ")}
                          </th>
                        ))}
                    </tr>
                  </thead>
                  <tbody>
                    {(rows as Record<string, Cell>[]).map((row, i) => (
                      <tr key={i}>
                        {Object.entries(row)
                          .filter(([key]) => key !== "id")
                          .map(([key, value]) => (
                            <td
                              key={key}
                              className="border-b border-border px-3 py-3"
                            >
                              {value === null ? "—" : String(value)}
                            </td>
                          ))}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        ))}
    </div>
  );
}
