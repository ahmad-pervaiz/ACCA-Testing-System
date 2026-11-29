import Link from "next/link";
import { BookOpen, Users, ClipboardCheck } from "lucide-react";
import { Shell } from "@/components/examledger/shell";

export default function Home() {
  return (
    <Shell>
      <section className="grid items-center gap-12 py-10 lg:grid-cols-[1.25fr_1fr] lg:py-20">
        <div>
          <p className="mb-5 text-sm font-semibold uppercase tracking-[0.16em] text-brand">
            Learn. Practice. Achieve.
          </p>
          <h1 className="max-w-3xl text-4xl font-semibold leading-tight tracking-tight text-[#103D36] sm:text-6xl">
            Prepare with purpose.
            <br />
            Perform with confidence.
          </h1>
          <p className="mt-6 max-w-xl text-lg leading-relaxed text-muted-foreground">
            A focused home for your academic journey. Connect with teachers,
            join your classrooms and take your next step with confidence.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link
              href="/register"
              className="rounded-lg bg-brand px-6 py-3 font-semibold text-white"
            >
              Create your account
            </Link>
            <Link
              href="/teachers"
              className="rounded-lg border border-border bg-white px-6 py-3 font-semibold"
            >
              Explore teachers
            </Link>
          </div>
        </div>
        <aside className="rounded-2xl border border-border bg-white p-7 shadow-sm sm:p-9">
          <p className="text-sm font-semibold text-brand">
            YOUR LEARNING JOURNEY
          </p>
          <h2 className="mt-3 text-2xl font-semibold">A clear path forward</h2>
          <ol className="mt-8 space-y-7">
            {[
              ["Create your account", "One account for all your classrooms."],
              ["Find your teacher", "Explore subjects and verified educators."],
              [
                "Join your classroom",
                "Use an invitation and receive teacher approval.",
              ],
            ].map(([title, description], i) => (
              <li key={title} className="flex gap-4">
                <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-light font-semibold text-brand">
                  {i + 1}
                </span>
                <div>
                  <h3 className="font-semibold">{title}</h3>
                  <p className="mt-1 text-sm leading-relaxed text-muted-foreground">
                    {description}
                  </p>
                </div>
              </li>
            ))}
          </ol>
        </aside>
      </section>
      <section className="grid gap-5 border-t border-border py-10 md:grid-cols-3">
        {[
          {
            Icon: Users,
            title: "Connected classrooms",
            text: "Learn with your teachers in dedicated subject and batch workspaces.",
          },
          {
            Icon: BookOpen,
            title: "Purposeful learning",
            text: "Keep your subjects and classroom memberships together.",
          },
          {
            Icon: ClipboardCheck,
            title: "Built around your progress",
            text: "A growing academic platform, built on the existing ACCA examination system.",
          },
        ].map(({ Icon, title, text }) => (
          <article
            key={title}
            className="rounded-xl border border-border bg-white p-6"
          >
            <Icon className="mb-5 text-brand" aria-hidden="true" />
            <h2 className="text-lg font-semibold">{title}</h2>
            <p className="mt-2 leading-relaxed text-muted-foreground">{text}</p>
          </article>
        ))}
      </section>
      <p className="pb-4 text-sm text-muted-foreground">
        Already using the original examination portal?{" "}
        <Link href="/legacy" className="font-medium text-brand underline">
          Open the existing ACCA portal
        </Link>
        .
      </p>
    </Shell>
  );
}
