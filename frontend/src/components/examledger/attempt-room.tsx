"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { api } from "@/lib/api";
import { useAttemptStore, type Attempt } from "@/store/attemptStore";

interface Result {
  title: string;
  marks_obtained: number;
  total_marks: number;
  percentage: number;
  passed: boolean;
  explanationsReleased: boolean;
  review?: {
    prompt: string;
    explanation: string;
    answer: unknown;
    awarded_marks: number;
  }[];
}
export function AttemptRoom({ id }: { id: string }) {
  const store = useAttemptStore();
  const [attempt, setAttempt] = useState<Attempt>();
  const [result, setResult] = useState<Result>();
  const [error, setError] = useState("");
  const [remaining, setRemaining] = useState(0);
  const [saveStatus, setSaveStatus] = useState("Loading saved answers…");
  const [busy, setBusy] = useState(false);
  const [scratch, setScratch] = useState("");
  const revision = useRef(0);
  const serverOffset = useRef(0);
  const deadline = useRef(0);
  const closed = useRef(false);
  const submission = useRef(false);
  const queue = useRef<Promise<unknown>>(Promise.resolve());
  const save = useCallback(() => {
    const operation = queue.current
      .catch(() => undefined)
      .then(async () => {
        if (
          closed.current ||
          Date.now() + serverOffset.current >= deadline.current
        )
          return;
        const state = useAttemptStore.getState();
        if (state.attemptId !== id) return;
        const response = await api<{ revision: number }>(
          `/attempts/${id}/responses`,
          {
            revision: revision.current,
            currentPosition: state.currentPosition,
            answers: state.answers,
            flagged: state.flagged,
          },
        );
        revision.current = response.revision;
        setSaveStatus(`Saved at ${new Date().toLocaleTimeString()}`);
      });
    queue.current = operation;
    return operation;
  }, [id]);
  const submit = useCallback(async () => {
    if (submission.current || closed.current) return;
    submission.current = true;
    setBusy(true);
    setError("");
    try {
      await save();
      const response = await api<Result>(`/attempts/${id}/submit`, {});
      closed.current = true;
      setResult(response);
    } catch (e) {
      setError(
        e instanceof Error ? e.message : "Submission failed. Please retry.",
      );
      submission.current = false;
    } finally {
      setBusy(false);
    }
  }, [id, save]);
  useEffect(() => {
    let active = true;
    api<Attempt>(`/attempts/${id}`)
      .then(async (value) => {
        if (!active) return;
        revision.current = value.revision;
        serverOffset.current = Date.parse(value.serverTime) - Date.now();
        deadline.current = Date.parse(value.deadlineAt);
        closed.current = value.status === "SUBMITTED";
        useAttemptStore.getState().hydrate(value);
        setAttempt(value);
        setRemaining(
          Math.max(
            0,
            Math.ceil(
              (deadline.current - Date.now() - serverOffset.current) / 1000,
            ),
          ),
        );
        setSaveStatus("Saved answers restored");
        try {
          setScratch(localStorage.getItem(`examledger-scratch-${id}`) || "");
        } catch {
          /* Scratchpad storage may be disabled. */
        }
        if (closed.current) {
          const response = await api<Result>(`/attempts/${id}/result`);
          if (active) setResult(response);
        }
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [id]);
  useEffect(() => {
    if (!attempt || attempt.status === "SUBMITTED") return;
    const timer = setInterval(() => {
      const seconds = Math.max(
        0,
        Math.ceil(
          (deadline.current - Date.now() - serverOffset.current) / 1000,
        ),
      );
      setRemaining(seconds);
      if (seconds === 0 && !submission.current && !closed.current)
        void submit();
    }, 1000);
    const autosave = setInterval(() => {
      save().catch((e) => {
        setError(e.message);
        setSaveStatus("Not saved — check your connection");
      });
    }, 10000);
    return () => {
      clearInterval(timer);
      clearInterval(autosave);
    };
  }, [attempt, save, submit]);
  useEffect(() => {
    if (!attempt || closed.current || store.attemptId !== id) return;
    const timer = setTimeout(() => {
      save().catch((e) => {
        setError(e.message);
        setSaveStatus("Not saved — check your connection");
      });
    }, 800);
    return () => clearTimeout(timer);
  }, [
    store.answers,
    store.flagged,
    store.currentPosition,
    store.attemptId,
    attempt,
    id,
    save,
  ]);
  function scratchChanged(value: string) {
    setScratch(value);
    try {
      localStorage.setItem(`examledger-scratch-${id}`, value);
    } catch {
      setError("Scratchpad cannot be saved on this browser.");
    }
  }
  if (result)
    return (
      <section className="mx-auto max-w-3xl space-y-6">
        <div className="rounded-2xl border border-border bg-white p-8">
          <p className="text-sm font-semibold text-brand">EXAMINATION RESULT</p>
          <h1 className="mt-3 text-3xl font-semibold">{result.title}</h1>
          <p className="mt-8 text-5xl font-semibold text-brand">
            {result.percentage}%
          </p>
          <p className="mt-3 text-lg">
            {result.marks_obtained} / {result.total_marks} marks ·{" "}
            {result.passed ? "Passed" : "Keep practising"}
          </p>
          <p className="mt-5 text-muted-foreground">
            {result.explanationsReleased
              ? "Your teacher has released the answer review."
              : "Answer explanations have not been released by your teacher."}
          </p>
          <Link href="/examinations" className="mt-7 inline-block el-button">
            Back to examinations
          </Link>
        </div>
        {result.review?.map((q, i) => (
          <article
            key={i}
            className="rounded-xl border border-border bg-white p-6"
          >
            <h2 className="font-semibold">{q.prompt}</h2>
            <p className="mt-3">Answer: {JSON.stringify(q.answer)}</p>
            <p className="mt-3 text-muted-foreground">{q.explanation}</p>
            <p className="mt-3 text-sm">Awarded: {q.awarded_marks}</p>
          </article>
        ))}
      </section>
    );
  const question = attempt?.questions.find(
    (q) => q.position === store.currentPosition,
  );
  if (!attempt || !question)
    return (
      <div>
        <p role={error ? "alert" : "status"}>
          {error || "Restoring your examination…"}
        </p>
        <Link
          href="/examinations"
          className="mt-5 inline-block text-brand underline"
        >
          Back to examinations
        </Link>
      </div>
    );
  const answer = store.answers[question.id];
  return (
    <div className="space-y-5">
      <header className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-border bg-white p-5">
        <div>
          <h1 className="text-xl font-semibold">{attempt.title}</h1>
          <p className="mt-1 text-sm text-muted-foreground" role="status">
            {saveStatus}
          </p>
        </div>
        <div
          className={`rounded-lg px-4 py-3 font-mono text-xl font-semibold ${remaining < 300 ? "bg-danger-bg text-danger" : "bg-brand-light text-brand"}`}
          aria-label="Time remaining"
        >
          {Math.floor(remaining / 60)}:{String(remaining % 60).padStart(2, "0")}
        </div>
      </header>
      {error && (
        <p role="alert" className="rounded-lg bg-danger-bg p-4 text-danger">
          {error}{" "}
          <button
            className="underline"
            onClick={() => window.location.reload()}
          >
            Reload saved attempt
          </button>
        </p>
      )}
      <div className="grid gap-5 lg:grid-cols-[1fr_280px]">
        <section className="rounded-xl border border-border bg-white p-6 sm:p-8">
          <div className="flex justify-between gap-3 text-sm text-muted-foreground">
            <span>
              Question {question.position} of {attempt.questions.length}
            </span>
            <span>{question.marks} marks</span>
          </div>
          <h2 className="my-7 whitespace-pre-wrap text-xl font-medium leading-relaxed">
            {question.prompt}
          </h2>
          {question.imageUrl && (
            <Image
              src={question.imageUrl}
              alt="Question illustration"
              width={900}
              height={600}
              unoptimized
              className="mb-6 h-auto max-h-96 w-auto max-w-full rounded-lg object-contain"
            />
          )}
          {question.kind.endsWith("CHOICE") ? (
            <fieldset className="space-y-3">
              <legend className="mb-3 text-sm text-muted-foreground">
                {question.kind === "MULTIPLE_CHOICE"
                  ? "Select all correct answers."
                  : "Select one answer."}
              </legend>
              {question.options.map((option) => (
                <label
                  key={option.option_key}
                  className="flex cursor-pointer items-start gap-3 rounded-lg border border-border p-4"
                >
                  <input
                    disabled={busy || remaining === 0}
                    className="mt-1"
                    type={
                      question.kind === "MULTIPLE_CHOICE" ? "checkbox" : "radio"
                    }
                    name={question.id}
                    checked={
                      Array.isArray(answer)
                        ? answer.includes(option.option_key)
                        : answer === option.option_key
                    }
                    onChange={() => {
                      if (question.kind === "MULTIPLE_CHOICE") {
                        const selected = Array.isArray(answer) ? answer : [];
                        store.answer(
                          question.id,
                          selected.includes(option.option_key)
                            ? selected.filter((v) => v !== option.option_key)
                            : [...selected, option.option_key],
                        );
                      } else store.answer(question.id, option.option_key);
                    }}
                  />
                  <span>
                    <strong className="mr-2">{option.option_key}.</strong>
                    {option.text}
                  </span>
                </label>
              ))}
            </fieldset>
          ) : (
            <label className="block text-sm font-medium">
              Your answer
              <input
                disabled={busy || remaining === 0}
                inputMode={question.kind === "NUMERIC" ? "decimal" : "text"}
                maxLength={2000}
                className="el-input"
                value={
                  typeof answer === "string" || typeof answer === "number"
                    ? answer
                    : ""
                }
                onChange={(e) => store.answer(question.id, e.target.value)}
              />
            </label>
          )}
          <div className="mt-6 flex flex-wrap gap-3">
            <button
              className="rounded-lg border border-border px-4 py-2"
              disabled={busy}
              onClick={() => store.answer(question.id, null)}
            >
              Clear answer
            </button>
            <button
              className="rounded-lg border border-border px-4 py-2"
              onClick={() => store.flag(question.id)}
            >
              {store.flagged.includes(question.id)
                ? "Remove review flag"
                : "Flag for review"}
            </button>
          </div>
          <div className="mt-8 flex justify-between gap-3 border-t border-border pt-6">
            <button
              className="rounded-lg border border-border px-4 py-2 disabled:opacity-40"
              disabled={question.position === 1}
              onClick={() => store.go(question.position - 1)}
            >
              Previous
            </button>
            <button
              className="el-button disabled:opacity-40"
              disabled={question.position === attempt.questions.length}
              onClick={() => store.go(question.position + 1)}
            >
              Next
            </button>
          </div>
        </section>
        <aside className="space-y-5">
          <section className="rounded-xl border border-border bg-white p-5">
            <h2 className="font-semibold">Question navigator</h2>
            <div className="mt-4 grid grid-cols-5 gap-2">
              {attempt.questions.map((q) => (
                <button
                  key={q.id}
                  aria-label={`Question ${q.position}${store.flagged.includes(q.id) ? ", flagged for review" : ""}`}
                  aria-current={
                    q.position === question.position ? "step" : undefined
                  }
                  onClick={() => store.go(q.position)}
                  className={`rounded-md border p-2 ${q.position === question.position ? "border-brand ring-2 ring-brand" : store.answers[q.id] ? "border-border bg-brand-light" : "border-border"} ${store.flagged.includes(q.id) ? "underline decoration-2 underline-offset-4" : ""}`}
                >
                  {q.position}
                </button>
              ))}
            </div>
            <p className="mt-4 text-sm text-muted-foreground">
              Green: answered · Underlined: flagged
            </p>
            <button
              disabled={busy}
              className="el-button mt-5 w-full"
              onClick={() => {
                if (
                  window.confirm(
                    "Submit your saved answers? You cannot change them afterwards.",
                  )
                )
                  void submit();
              }}
            >
              {busy ? "Submitting…" : "Submit examination"}
            </button>
          </section>
          <Calculator />
          <section className="rounded-xl border border-border bg-white p-5">
            <label className="font-semibold">
              Scratchpad
              <textarea
                className="el-input text-sm"
                rows={6}
                maxLength={20000}
                value={scratch}
                onChange={(e) => scratchChanged(e.target.value)}
              />
            </label>
            <p className="mt-2 text-sm text-muted-foreground">
              Stored on this browser. Not submitted for marking.
            </p>
          </section>
        </aside>
      </div>
    </div>
  );
}
function Calculator() {
  const [left, setLeft] = useState("");
  const [right, setRight] = useState("");
  const [operator, setOperator] = useState("+");
  const a = Number(left),
    b = Number(right);
  const value =
    operator === "+"
      ? a + b
      : operator === "-"
        ? a - b
        : operator === "×"
          ? a * b
          : b === 0
            ? NaN
            : a / b;
  return (
    <details className="rounded-xl border border-border bg-white p-5">
      <summary className="cursor-pointer font-semibold">Calculator</summary>
      <label className="mt-4 block text-sm">
        First number
        <input
          className="el-input"
          type="number"
          value={left}
          onChange={(e) => setLeft(e.target.value)}
        />
      </label>
      <label className="mt-3 block text-sm">
        Operation
        <select
          className="el-input"
          value={operator}
          onChange={(e) => setOperator(e.target.value)}
        >
          {["+", "-", "×", "÷"].map((op) => (
            <option key={op}>{op}</option>
          ))}
        </select>
      </label>
      <label className="mt-3 block text-sm">
        Second number
        <input
          className="el-input"
          type="number"
          value={right}
          onChange={(e) => setRight(e.target.value)}
        />
      </label>
      <output className="mt-4 block break-all font-mono text-lg">
        {left !== "" && right !== ""
          ? Number.isFinite(value)
            ? value
            : "Undefined"
          : "Enter two numbers"}
      </output>
    </details>
  );
}
