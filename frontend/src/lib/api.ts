export interface Account {
  id: string;
  email: string;
  fullName: string;
  roles: string[];
}

export async function api<T>(path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined) {
    const csrfResponse = await fetch("/api/auth/csrf", {
      credentials: "same-origin",
      cache: "no-store",
    });
    if (!csrfResponse.ok)
      throw new Error("The service is unavailable. Please try again.");
    const csrf = (await csrfResponse.json()) as {
      token: string;
      headerName: string;
    };
    headers[csrf.headerName] = csrf.token;
    if (!(body instanceof FormData))
      headers["Content-Type"] = "application/json";
  }
  const response = await fetch(`/api${path}`, {
    method: body === undefined ? "GET" : "POST",
    headers,
    body:
      body === undefined
        ? undefined
        : body instanceof FormData
          ? body
          : JSON.stringify(body),
    credentials: "same-origin",
    cache: "no-store",
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as {
      detail?: string;
    };
    throw new Error(
      problem.detail ||
        ({
          401: "Please sign in to continue.",
          403: "You do not have access to this action.",
          429: "Too many requests. Please try again later.",
        }[response.status] ??
          "The request could not be completed."),
    );
  }
  const text = await response.text();
  return text ? (JSON.parse(text) as T) : (undefined as T);
}
