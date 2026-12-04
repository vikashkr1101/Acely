import Link from "next/link";
import type { Metadata } from "next";
import { FiPlayCircle } from "react-icons/fi";
import { ThemeToggle } from "@/components/ui/ThemeToggle";
import styles from "./publicPages.module.css";
import { BANK } from "@/lib/questionBank";
import up from "./landingUpcoming.module.css";

const TITLE = "Acely – AI Mock Interviews, Resume & Subject Practice for Students & Freshers";
const DESCRIPTION =
  "Free AI mock interviews for students and freshers. Practise questions on your resume, DBMS, OS and CN, or your own notes, and track your interview readiness.";

export const metadata: Metadata = {
  title: { absolute: TITLE },
  description: DESCRIPTION,
  openGraph: { type: "website", url: "/", siteName: "Acely", title: TITLE, description: DESCRIPTION },
  twitter: { card: "summary_large_image", title: TITLE, description: DESCRIPTION },
};

// The questions people ask before signing up. Shown on the page and given to search engines as
// structured data, so the two can never say different things.
const FAQ: { q: string; a: string }[] = [
  {
    q: "Is Acely really free?",
    a: "Yes. A free account needs no card and comes with a monthly allowance of sessions, shared across Study, Resume rounds, Practice, Mock Interview, Readiness Checks, and Upcoming Interview plans.",
  },
  {
    q: "I have an interview coming up. What do I need to prepare?",
    a: "Open Upcoming Interview, paste the job description, and say when the interview is. Acely reads it with your resume and gives you a plan: the topics that job is most likely to ask about, the questions to expect, where your resume already matches, an introduction for that job, and short practice rounds on those questions.",
  },
  {
    q: "Which subjects can I practise?",
    a: "DBMS, Operating Systems, Computer Networks, OOP, DSA, SQL, Java and System Design basics are built in, each with its own topics. You can also type any other subject, or upload your own notes as a PDF, Word file or text and be asked from them.",
  },
  {
    q: "What is exam style?",
    a: "Build a practice paper of up to eight questions worth 2, 5, or 10 marks each. Get feedback as you go and see your total at the end.",
  },
  {
    q: "What happens to my resume?",
    a: "Acely extracts the text and redacts common contact details before sending it to an AI service to identify highlights. Your account stores the extracted text and highlights. You can replace or remove your resume.",
  },
  {
    q: "Can I speak my answers?",
    a: "Yes. You can type or speak every answer. Speaking uses your browser's speech recognition, which works best in Chrome and Edge.",
  },
  {
    q: "How is the readiness score different from a practice score?",
    a: "Practice gives you feedback and lets you retry. A Readiness Check uses a standard format with one attempt per answer. Acely calculates readiness from recent scored Readiness Checks and Mock Interviews.",
  },
];

const FAQ_LD = {
  "@context": "https://schema.org",
  "@type": "FAQPage",
  mainEntity: FAQ.map((f) => ({
    "@type": "Question",
    name: f.q,
    acceptedAnswer: { "@type": "Answer", text: f.a },
  })),
};

export default function Home() {
  return (
    <div className="lp">
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(FAQ_LD) }} />

      {/* NAV */}
      <header className="nav">
        <div className="nav-inner">
          <Link href="/" className="logo">
            <span className="mk">A</span>
            <span>
              Ace<span className="grad-text">ly</span>
            </span>
          </Link>
          <nav className="nav-links" aria-label="Main navigation">
            <a href="#prepare">Features</a>
            <Link href="/interview-tips">Interview tips</Link>
            <Link href="/about">About</Link>
            <Link href="/login" className="nav-login">Log in</Link>
            <ThemeToggle className="nav-theme" />
          </nav>
          <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
            <Link href="/demo" className="btn o sm" aria-label="Demo: explore Acely without signing up">
              <FiPlayCircle aria-hidden="true" /> Demo
            </Link>
            <Link href="/signup" className="btn sm">
              Sign up free
            </Link>
          </div>
        </div>
      </header>

      <main className="wrap">
        {/* HERO */}
        <section className={`hero ${styles.hero}`}>
          <div>
            <span className="ey">Free for students and freshers</span>
            <h1>
              Prepare for your interview.{" "}
              <span className="grad-text">See where you stand.</span>
            </h1>
            <p className="lede">
              Practise questions about your resume, revise a subject or your own notes, and run a
              full mock interview. Use a Readiness Check to see what to work on next.
            </p>
            <p style={{ margin: "0 0 12px", fontSize: 15.5, fontWeight: 800 }}>
              Practice trains. <span className="grad-text">Readiness measures.</span>
            </p>
            <div className={`cta ${styles.actions}`}>
              <Link href="/signup" className="btn">
                Create a free account
              </Link>
              <Link href="/demo" className="btn o">
                <FiPlayCircle aria-hidden="true" /> Explore the demo
              </Link>
            </div>
            <div className="trust">
              <span>
                <b>Type or speak</b> your answers
              </span>
              <span>No card needed</span>
            </div>
          </div>

          <aside className="mockcard" aria-label="Example resume question and feedback">
            <div className="q" style={{ color: "var(--ink)" }}>
              <small style={{ color: "var(--muted)" }}>Resume question · Library Management System</small>
              “You built the fine calculator. How did it handle holidays?”
            </div>
            <div className="q" style={{ color: "var(--ink)" }}>
              <small style={{ color: "var(--muted)" }}>Sample answer</small>
              “I skipped dates on the closure calendar and tested a return after a long weekend.”
            </div>
            <div className="lp-fbrow">
              <em className="g">Feedback</em> Clear rule and test case. What happens if a holiday is missing from the calendar?
            </div>
          </aside>
        </section>

        {/* UPCOMING INTERVIEW */}
        <section className={up.up} id="upcoming">
          <div>
            <span className={up.new}>New</span>
            <h2 className="lp-h2">Interview coming up? Paste the job description.</h2>
            <p>
              Acely reads the job description with your resume and builds a plan for that one
              interview, so you know exactly what to prepare and what to do first.
            </p>
            <ul>
              <li><b>What they will probably ask</b>, from that job description and your own resume.</li>
              <li><b>Where you already match</b>, and an honest way to answer where you don&apos;t.</li>
              <li><b>An introduction written for that job</b>, from what your resume says.</li>
              <li><b>Short practice rounds</b> on those exact questions, each scored with feedback.</li>
            </ul>
            <div className={up.acts}>
              <Link href="/signup" className="btn">Build my plan free</Link>
              <Link href="/demo/upcoming" className="btn o"><FiPlayCircle aria-hidden="true" /> See a sample plan</Link>
            </div>
          </div>
          <div className={up.plan} aria-hidden="true">
            <div className={up.planHead}>
              <div><b>Junior Backend Engineer</b><span>Interview tomorrow · sample plan</span></div>
              <div className={up.ready}><strong>85</strong><span>ready for this job</span></div>
            </div>
            <div className={`${up.row} ${up.done}`}><i>✓</i><span>Your introduction</span><em>91</em></div>
            <div className={`${up.row} ${up.done}`}><i>✓</i><span>Your resume, for this job</span><em>83</em></div>
            <div className={`${up.row} ${up.next}`}><i>3</i><span>What this job asks for</span><em>Start</em></div>
            <div className={up.row}><i>4</i><span>HR and fit</span><em>about 6 min</em></div>
            <div className={up.fit}>
              <div><b>You match:</b> the job wants Redis caching, and your library project cut search time from 420 ms to 90 ms with it.</div>
              <div className={up.gap}><b>Gap:</b> the job uses Kafka and you haven&apos;t yet. Say so, then explain what carries over.</div>
            </div>
          </div>
        </section>

        {/* PREPARE */}
        <section id="prepare" className={`lp-sec ${styles.section}`} style={{ scrollMarginTop: 76 }}>
          <h2 className="lp-h2">Four ways to prepare</h2>

          <div className={`lp-grid ${styles.previews}`}>
            {/* Study */}
            <article className="lp-card">
              <div className="lp-shot" aria-hidden="true">
                <div className="lp-chips">
                  <span className="on">DBMS</span><span>OS</span><span>CN</span><span>OOP</span><span>SQL</span><span>My notes</span>
                </div>
                <div className="lp-paper">
                  <div className="lp-qrow"><span>Define a functional dependency.</span><em>2 marks</em></div>
                  <div className="lp-qrow"><span>Explain lossless-join decomposition with an example.</span><em>5 marks</em></div>
                  <div className="lp-qrow"><span>Discuss normalization versus denormalization.</span><em>10 marks</em></div>
                </div>
              </div>
              <span className="lp-tag">📚 Study</span>
              <h3>Revise a subject or your notes</h3>
              <p>
                Pick a topic in DBMS, Operating Systems, Computer Networks, OOP, DSA or SQL, type any
                other subject, or upload your own notes. Answer interview-style questions or build a
                paper with questions worth 2, 5, and 10 marks.
              </p>
            </article>

            {/* Resume */}
            <article className="lp-card">
              <div className="lp-shot" aria-hidden="true">
                <div className="lp-bar"><i style={{ width: "38%" }} className="g" /><i style={{ width: "24%" }} className="a" /><i style={{ width: "13%" }} className="r" /></div>
                <div className="lp-line"><span>Library Management System · Java, MySQL</span><em className="g">Strong</em></div>
                <div className="lp-line"><span>Cut API response time from 420 ms to 180 ms</span><em className="a">Need work</em></div>
                <div className="lp-line"><span>REST APIs with Spring Boot</span><em>Not asked yet</em></div>
              </div>
              <span className="lp-tag">📄 Resume</span>
              <h3>Get ready to explain your work</h3>
              <p>
                Upload your resume to practise questions about your projects, skills, and experience.
                See which highlights you’ve explained well and which need another round.
              </p>
            </article>

            {/* Practice */}
            <article className="lp-card">
              <div className="lp-shot" aria-hidden="true">
                <div className="lp-fb">
                  <div className="lp-score"><b>74</b><small>/100</small></div>
                  <div>
                    <div className="lp-fbrow"><em className="g">Strongest</em> A clear, specific example</div>
                    <div className="lp-fbrow"><em className="a">Fix next</em> No trade-off mentioned</div>
                  </div>
                </div>
                <div className="lp-retry">Retry this answer → <b>74 to 88</b></div>
              </div>
              <span className="lp-tag">🎤 Practice</span>
              <h3>Work on one interview section</h3>
              <p>
                Practise for your role, stack, or a job description. Get feedback and retry after
                each answer. Use your resume in Technical or Project Practice.
              </p>
            </article>

            {/* Mock Interview */}
            <article className="lp-card">
              <div className="lp-shot" aria-hidden="true">
                <div className="lp-meter"><span>Technical</span><i><b style={{ width: "72%" }} /></i><em>72</em></div>
                <div className="lp-meter"><span>Behavioral</span><i><b style={{ width: "64%" }} /></i><em>64</em></div>
                <div className="lp-meter"><span>HR</span><i><b style={{ width: "81%" }} /></i><em>81</em></div>
              </div>
              <span className="lp-tag">🎧 Mock Interview</span>
              <h3>Run a full mock interview</h3>
              <p>
                Answer technical, behavioral, project, and HR questions in one sitting. Add resume
                questions if you like, then review the full report at the end.
              </p>
            </article>
          </div>
        </section>

        {/* MEASURE */}
        <section className="lp-measure">
          <div>
            <h2 className="lp-h2">Measure your interview readiness</h2>
            <p>
              In practice you retry with feedback and compare your attempts. A{" "}
              <b>Readiness Check</b> is different: a standard interview format and scoring rubric,
              one attempt per answer, then feedback on each section.
            </p>
            <p>
              Your <b>Journey</b> shows how your scores change across completed Readiness Checks
              and Mock Interviews.
            </p>
            <Link href="/demo/journey" className="btn o sm">See a sample Journey →</Link>
          </div>
          <div className="lp-journey" aria-hidden="true">
            <div className="lp-jhead"><span>Sample readiness trend</span><b>70</b></div>
            <div className="lp-jbars">
              {[52, 58, 61, 66, 70].map((v, i) => (
                <div key={i}><i style={{ height: `${v}%` }} /><small>{v}</small></div>
              ))}
            </div>
            <div className="lp-jfoot">Five checks · Technical went from 48 to 71</div>
          </div>
        </section>

        {/* INTERVIEW QUESTIONS (public pages) */}
        <section className={`lp-sec ${styles.section}`}>
          <h2 className="lp-h2">Interview questions by subject</h2>
          <p className="lp-sub">The questions freshers are really asked, topic by topic, with what a good answer covers.</p>
          <div className="lp-topics">
            {BANK.map((b) => (
              <Link key={b.slug} href={`/interview-questions/${b.slug}`}>{b.name} interview questions</Link>
            ))}
            <Link href="/interview-questions">All interview questions →</Link>
          </div>
        </section>

        {/* FAQ */}
        <section className={`lp-sec ${styles.section}`} id="faq">
          <h2 className="lp-h2">Common questions</h2>
          <div className="lp-faq">
            {FAQ.map((f) => (
              <details key={f.q}>
                <summary>{f.q}</summary>
                <p>{f.a}</p>
              </details>
            ))}
          </div>
          <p className="lp-sub"><Link href="/about#uploads" className="grad-text">Read how Acely handles uploads →</Link></p>
        </section>

        {/* CLOSING CTA */}
        <section className="lp-close">
          <h2>Get ready for your next interview</h2>
          <div className={`cta ${styles.actions}`} style={{ justifyContent: "center" }}>
            <Link href="/signup" className="btn">Create a free account</Link>
            <Link href="/demo" className="btn o"><FiPlayCircle aria-hidden="true" /> Explore the demo</Link>
          </div>
        </section>
      </main>

      <footer className={`footer ${styles.footer}`}>
        <span style={{ display: "block", maxWidth: "58ch", margin: "0 auto 10px", lineHeight: 1.6 }}>
          Acely is built by one developer and free to use.
        </span>
        <nav className="lp-foot" aria-label="Footer navigation">
          <Link href="/demo">Demo</Link>
          <Link href="/interview-questions">Interview questions</Link>
          <Link href="/interview-tips">Interview tips</Link>
          <Link href="/about">About</Link>
          <Link href="/login">Log in</Link>
        </nav>
        Acely © 2026
      </footer>
    </div>
  );
}
