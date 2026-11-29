import Link from "next/link";
import { BookOpenCheck } from "lucide-react";
import type { ReactNode } from "react";

export function Shell({ children }: { children: ReactNode }) {
  return (
    <>
      <header className="border-b border-border bg-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-5 px-6 py-5">
          <Link href="/" className="flex items-center gap-3 text-brand">
            <BookOpenCheck aria-hidden="true" size={30} />
            <span className="text-xl font-bold tracking-tight">ExamLedger</span>
          </Link>
          <nav
            aria-label="Main navigation"
            className="flex flex-wrap items-center gap-6 text-sm font-medium"
          >
            <Link href="/teachers">Find a teacher</Link>
            <Link href="/dashboard">My workspace</Link>
            <Link href="/examinations">Examinations</Link>
            <Link href="/resources">Resources</Link>
            <Link href="/assignments">Assignments</Link>
            <Link href="/analytics">Analytics</Link>
            <Link href="/notifications">Notifications</Link>
            <Link
              href="/login"
              className="rounded-lg border border-border px-4 py-2"
            >
              Sign in
            </Link>
          </nav>
        </div>
      </header>
      <main className="mx-auto w-full max-w-7xl flex-1 px-6 py-10">
        {children}
      </main>
      <footer className="border-t border-border px-6 py-6 text-center text-sm text-muted-foreground">
        ExamLedger · Learn. Practice. Achieve.
      </footer>
    </>
  );
}
