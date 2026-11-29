"use client";
import { useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { api } from "@/lib/api";

type Mode =
  | "login"
  | "register"
  | "forgot-password"
  | "reset-password"
  | "verify-email";
export function AuthForm({ mode, token = "" }: { mode: Mode; token?: string }) {
  const router = useRouter();
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const title = {
    login: "Welcome back",
    register: "Create your account",
    "forgot-password": "Reset your password",
    "reset-password": "Choose a new password",
    "verify-email": "Verify your email",
  }[mode];
  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setMessage("");
    setBusy(true);
    const data = Object.fromEntries(new FormData(event.currentTarget));
    try {
      if (mode === "login") {
        await api("/auth/login", data);
        router.push("/dashboard");
      } else {
        const result = await api<{ message: string }>(
          `/auth/${mode}`,
          mode === "verify-email"
            ? { token }
            : mode === "reset-password"
              ? { token, password: data.password }
              : data,
        );
        setMessage(result.message);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Please try again.");
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="mx-auto max-w-lg rounded-2xl border border-border bg-white p-7 sm:p-10">
      <p className="text-sm font-semibold text-brand">EXAMLEDGER</p>
      <h1 className="mt-3 text-3xl font-semibold">{title}</h1>
      <p className="mt-3 text-muted-foreground">
        {mode === "register"
          ? "Start with one account. Verify your email before signing in."
          : "Learn. Practice. Achieve."}
      </p>
      <form onSubmit={submit} className="mt-7 space-y-5">
        {mode === "register" && (
          <label className="block text-sm font-medium">
            Full name
            <input
              name="fullName"
              required
              maxLength={160}
              autoComplete="name"
              className="el-input"
            />
          </label>
        )}
        {["register", "login", "forgot-password"].includes(mode) && (
          <label className="block text-sm font-medium">
            Email address
            <input
              name="email"
              type="email"
              required
              maxLength={254}
              autoComplete="email"
              className="el-input"
            />
          </label>
        )}
        {["register", "login", "reset-password"].includes(mode) && (
          <label className="block text-sm font-medium">
            Password
            <input
              name="password"
              type="password"
              required
              minLength={mode === "login" ? 1 : 12}
              maxLength={72}
              autoComplete={
                mode === "login" ? "current-password" : "new-password"
              }
              className="el-input"
            />
            {mode !== "login" && (
              <span className="mt-2 block font-normal text-muted-foreground">
                Use at least 12 characters (at most 72 UTF-8 bytes).
              </span>
            )}
          </label>
        )}
        {mode === "register" && (
          <label className="block text-sm font-medium">
            I am a
            <select name="role" className="el-input">
              <option value="STUDENT">Student</option>
              <option value="TEACHER">Teacher</option>
            </select>
            <span className="mt-2 block font-normal text-muted-foreground">
              Teachers need administrator verification before creating
              classrooms.
            </span>
          </label>
        )}
        {error && (
          <p
            role="alert"
            className="rounded-lg bg-danger-bg p-3 text-sm text-danger"
          >
            {error}
          </p>
        )}
        {message && (
          <p
            role="status"
            className="rounded-lg bg-brand-light p-3 text-sm text-brand"
          >
            {message}
          </p>
        )}
        <button
          disabled={
            busy ||
            (["verify-email", "reset-password"].includes(mode) && !token)
          }
          className="el-button w-full"
        >
          {busy
            ? "Please wait…"
            : mode === "login"
              ? "Sign in"
              : mode === "register"
                ? "Create account"
                : mode === "verify-email"
                  ? "Verify email"
                  : mode === "forgot-password"
                    ? "Send reset email"
                    : "Update password"}
        </button>
      </form>
      <div className="mt-6 flex flex-wrap gap-5 text-sm text-brand">
        <Link href="/login">Sign in</Link>
        <Link href="/register">Register</Link>
        <Link href="/forgot-password">Forgot password?</Link>
      </div>
    </section>
  );
}
