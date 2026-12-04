import type { Metadata } from "next";
import Link from "next/link";
import { ThemeToggle } from "@/components/ui/ThemeToggle";
import styles from "../publicPages.module.css";

export const metadata: Metadata = {
  title: "About",
  description:
    "Why Acely helps students and early-career candidates prepare with resume questions, Study, and mock interviews, then track their interview readiness.",
  alternates: { canonical: "/about" },
};

const PREPARATION = [
  {
    title: "Resume",
    description:
      "Practise explaining your projects, skills, experience, and achievements. Focus on one highlight or include questions about your resume in Technical or Project Practice and in Mock Interviews.",
  },
  {
    title: "Study",
    description:
      "Pick a subject such as DBMS, operating systems, or computer networks, or upload your own notes. Answer in interview style or build a practice paper with questions worth 2, 5, and 10 marks.",
  },
  {
    title: "Practice",
    description:
      "Work on one interview section at a time. Get feedback after each answer and retry while the feedback is fresh.",
  },
  {
    title: "Mock Interview",
    description:
      "Answer technical, behavioral, project, and HR questions in one sitting, then review the scores and feedback in your report.",
  },
];

export default function About() {
  return (
    <div className="lp">
      <header className="nav">
        <div className="nav-inner">
          <Link href="/" className="logo">
            <span className="mk">A</span>
            <span>Ace<span className="grad-text">ly</span></span>
          </Link>
          <nav className="nav-links" aria-label="Main navigation">
            <Link href="/">Home</Link>
            <Link href="/interview-tips">Interview tips</Link>
            <Link href="/login" className="nav-login">Log in</Link>
            <ThemeToggle className="nav-theme" />
          </nav>
          <Link href="/demo" className="btn o sm">Explore the demo</Link>
        </div>
      </header>

      <main className="wrap" style={{ maxWidth: 820 }}>
        <section className={`lp-sec ${styles.section}`}>
          <h1 className="lp-h2" style={{ fontSize: "clamp(30px, 6vw, 44px)" }}>Why I built Acely</h1>
          <p className="lp-sub">
            I built Acely for students and early-career candidates who need interview practice
            they can afford. A report should help you decide what to work on before the next
            interview, whether that means explaining a project, revising a concept, or giving a clearer answer.
          </p>
        </section>

        <section className={`lp-sec ${styles.section}`} aria-labelledby="about-prepare">
          <h2 id="about-prepare" className="lp-h2">Choose what to practise</h2>
          <div className="lp-grid">
            {PREPARATION.map(({ title, description }) => (
              <article key={title} className="lp-card">
                <h3>{title}</h3>
                <p>{description}</p>
              </article>
            ))}
          </div>
        </section>

        <section className={`lp-sec ${styles.section}`} id="readiness">
          <h2 className="lp-h2">How Acely measures readiness</h2>
          <p className="lp-sub">
            When you practise, you hold the controls. You pick the topic and you can retry an answer
            as many times as you like. That is how practice should work, but it cannot tell you how
            you will do when you get one chance and someone else is running the room.
          </p>
          <p style={{ borderLeft: "3px solid var(--brand)", padding: "4px 0 4px 16px", margin: "16px 0 0", fontSize: 19, fontWeight: 800, letterSpacing: "-0.01em", lineHeight: 1.35 }}>
            A score you can control isn&apos;t a measurement.
          </p>
          <p className="lp-sub">
            So readiness only counts rounds where you get one attempt per answer and the score comes
            at the end. A <b>Readiness Check</b> is the fixed version: the same length, difficulty and
            sections every time, so two checks can be compared. A <b>Mock Interview</b> lets you choose
            the role and length, but each answer still gets one attempt and is scored at the end.
          </p>
          <p className="lp-sub">
            Your readiness score is the average of up to five of your most recent, fully scored
            Readiness Checks and Mock Interviews. Study, Resume, and Practice rounds never change it;
            they give you their own feedback and progress.
          </p>
          <p className="lp-sub"><Link href="/demo/journey" className="btn o sm">See a sample Journey</Link></p>
        </section>

        <section className={`lp-sec ${styles.section}`} id="uploads">
          <h2 className="lp-h2">How Acely uses your uploads</h2>
          <p className="lp-sub">
            Acely extracts text from your file and stores the extracted text in your account.
            For resumes, it redacts common contact details such as email addresses, phone numbers,
            and links before sending the text for AI analysis.
          </p>
          <p className="lp-sub">
            Acely sends notes text to AI services to support search, generate questions, and check
            answers. You can replace or remove your resume and remove uploaded notes through your account.
          </p>
        </section>

        <section className="lp-close">
          <h2>Get ready for your next interview</h2>
          <div className={`cta ${styles.actions}`} style={{ justifyContent: "center" }}>
            <Link href="/signup" className="btn">Create a free account</Link>
            <Link href="/demo" className="btn o">Explore the demo</Link>
          </div>
        </section>
      </main>

      <footer className={`footer ${styles.footer}`}>
        <nav className="lp-foot" aria-label="Footer navigation">
          <Link href="/">Home</Link>
          <Link href="/demo">Demo</Link>
          <Link href="/interview-tips">Interview tips</Link>
          <Link href="/login">Log in</Link>
        </nav>
        Acely © 2026
      </footer>
    </div>
  );
}
