import type { Metadata } from "next";
import Link from "next/link";
import { PublicShell } from "@/components/public/PublicShell";
import { BANK_ROUNDS, BANK_SUBJECTS } from "@/lib/questionBank";
import s from "./bank.module.css";

const TITLE = "Interview Questions for Freshers, by Subject and Round";
const DESC =
  "Interview questions freshers are really asked: DBMS, Operating Systems, Computer Networks, OOP, DSA, SQL, Java, System Design, HR, behavioral and project rounds, with what a good answer covers.";

export const metadata: Metadata = {
  title: TITLE,
  description: DESC,
  alternates: { canonical: "/interview-questions" },
  openGraph: { type: "website", url: "https://acely.in/interview-questions", siteName: "Acely", title: TITLE, description: DESC },
  twitter: { card: "summary_large_image", title: TITLE, description: DESC },
};

export default function InterviewQuestionsIndex() {
  return (
    <PublicShell>
      <main className={`wrap ${s.wrap}`}>
        <span className="lp-kick">Interview questions</span>
        <h1 className={s.h1}>Interview questions for freshers, by subject and round</h1>
        <p className={s.intro}>
          The questions students and freshers are actually asked in campus placements and first-job
          interviews. Each page lists the questions topic by topic and says what a good answer
          covers. When you want to try them out loud, Acely asks you the questions and tells you how
          your answer landed. It is free.
        </p>

        <h2 className={s.h2}>Core subjects</h2>
        <div className={s.more}>
          {BANK_SUBJECTS.map((b) => (
            <Link key={b.slug} href={`/interview-questions/${b.slug}`}>
              {b.name} interview questions
              <span>{b.topics.map((t) => t.topic).slice(0, 3).join(" · ")}</span>
            </Link>
          ))}
        </div>

        <h2 className={s.h2}>Interview rounds</h2>
        <div className={s.more}>
          {BANK_ROUNDS.map((b) => (
            <Link key={b.slug} href={`/interview-questions/${b.slug}`}>
              {b.name} round questions
              <span>{b.topics.map((t) => t.topic).slice(0, 3).join(" · ")}</span>
            </Link>
          ))}
          <Link href="/interview-tips">
            How to answer them
            <span>Structures and examples for every round</span>
          </Link>
        </div>

        <section className="lp-close" style={{ paddingBottom: 10 }}>
          <h2>Reading questions helps. Answering them out loud is what changes the interview.</h2>
          <div className="cta" style={{ justifyContent: "center" }}>
            <Link href="/signup" className="btn">Practise free →</Link>
            <Link href="/demo" className="btn o">Explore the demo</Link>
          </div>
        </section>
      </main>
    </PublicShell>
  );
}
