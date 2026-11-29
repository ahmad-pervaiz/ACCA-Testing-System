"use client";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";
interface Notification {
  id: string;
  title: string;
  body: string;
  read_at: string | null;
  created_at: string;
}
export function Notifications() {
  const [rows, setRows] = useState<Notification[]>([]);
  const [error, setError] = useState("");
  useEffect(() => {
    api<Notification[]>("/notifications")
      .then(setRows)
      .catch((e) => setError(e.message));
  }, []);
  return (
    <div className="mx-auto max-w-3xl">
      <h1 className="mb-7 text-3xl font-semibold">Notifications</h1>
      {error && (
        <p role="alert" className="mb-5 text-danger">
          {error}
        </p>
      )}
      {rows.length === 0 ? (
        <p className="rounded-xl border border-border bg-white p-8 text-muted-foreground">
          No notifications to show.
        </p>
      ) : (
        rows.map((row) => (
          <article
            className="mb-4 rounded-xl border border-border bg-white p-6"
            key={row.id}
          >
            <p className="text-sm text-muted-foreground">
              {new Date(row.created_at).toLocaleString()}
            </p>
            <h2 className="mt-2 text-lg font-semibold">{row.title}</h2>
            <p className="mt-3 text-muted-foreground">{row.body}</p>
            {!row.read_at && (
              <button
                className="mt-4 text-sm font-semibold text-brand"
                onClick={async () => {
                  try {
                    await api(`/notifications/${row.id}/read`, {});
                    setRows(await api("/notifications"));
                  } catch (e) {
                    setError(
                      e instanceof Error
                        ? e.message
                        : "Could not mark notification.",
                    );
                  }
                }}
              >
                Mark as read
              </button>
            )}
          </article>
        ))
      )}
    </div>
  );
}
