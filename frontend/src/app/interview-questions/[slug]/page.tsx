import type { Metadata } from "next";
import Link from "next/link";
import { authHref } from "@/lib/authNext";
import { notFound } from "next/navigation";
import { PublicShell } from "@/components/public/PublicShell";
import { BANK, bankPage, type BankPage } from "@/lib/questionBank";
import s from "../bank.module.css";

// One public page per subject and per round, built ahead of time so search engines get plain HTML.
export function generateStaticParams() {
  return BANK.map((b) => ({ slug: b.slug }));
}
export const dynamicParams = false;

const heading = (b: BankPage) =>
  b.kind === "subject" ? `${b.name} interview questions for freshers` : `${b.name} round interview questions for freshers`;

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const b = bankPage((await params).slug);
  if (!b) return {};
  const title = b.kind === "subject"
    ? `${b.name} Interview Questions for Freshers, with Answer Tips`
    : `${b.name} Round Interview Questions for Freshers, with Answer Tips`;
  const description = `${b.topics.length * 2} ${b.name} interview questions freshers are asked, on ${b.topics.slice(0, 3).map((t) => t.topic.toLowerCase()).join(", ")} and more, each with what a good answer covers. Practise them free on Acely.`;
  const url = `/interview-questions/${b.slug}`;
  return {
    title,
    description,
    alternates: { canonical: url },
    openGraph: { type: "article", url: `https://acely.in${url}`, siteName: "Acely", title, description },
    twitter: { card: "summary_large_image", title, description },
  };
}

const anchor = (topic: string) => topic.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

export default async function InterviewQuestionsPage({ params }: { params: Promise<{ slug: string }> }) {
  const b = bankPage((await params).slug);
  if (!b) notFound();
  const target = encodeURIComponent(b.appTarget);
  const signup = authHref("/signup", b.kind === "subject" ? `/study?subject=${target}` : `/mock/new?type=${target}`);

  const crumbs = {
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: [
      { "@type": "ListItem", position: 1, name: "Acely", item: "https://acely.in/" },
      { "@type": "ListItem", position: 2, name: "Interview questions", item: "https://acely.in/interview-questions" },
      { "@type": "ListItem", position: 3, name: `${b.name} interview questions`, item: `https://acely.in/interview-questions/${b.slug}` },
    ],
  };
  const practise = b.kind === "subject" ? `Practise ${b.name} questions free →` : `Practise the ${b.name} round free →`;

  return (
    <PublicShell>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(crumbs) }} />
      <main className={`wrap ${s.wrap}`}>
        <nav className={s.crumbs} aria-label="Breadcrumb">
          <Link href="/interview-questions">Interview questions</Link> / {b.name}
        </nav>
        <h1 className={s.h1}>{heading(b)}</h1>
        <p className={s.intro}>{b.intro}</p>
        <div className={s.cta}>
          <Link href={signup} className="btn">{practise}</Link>
          <span>Answer by typing or speaking, and get a score and feedback on your answers.</span>
        </div>

        <div className={s.jump}>
          {b.topics.map((t) => <a key={t.topic} href={`#${anchor(t.topic)}`}>{t.topic}</a>)}
        </div>

        {b.topics.map((t) => (
          <section key={t.topic} className={s.topic} id={anchor(t.topic)}>
            <h2>{t.topic}</h2>
            <div className={s.q}><em>{b.kind === "subject" ? "Short answer" : "Often asked"}</em><p>{t.brief}</p></div>
            <div className={s.q}><em>{b.kind === "subject" ? "Explain" : "Goes deeper"}</em><p>{t.full}</p></div>
            <p className={s.covers}><b>A good answer covers:</b> {t.covers}</p>
          </section>
        ))}

        <h2 className={s.h2}>How to prepare {b.kind === "subject" ? b.name : `for the ${b.name} round`}</h2>
        <ul className={s.advice}>
          {b.advice.map((a) => <li key={a}>{a}</li>)}
        </ul>

        <section className="lp-close" style={{ paddingBottom: 6 }}>
          <h2>Knowing the answer and saying it well are different skills.</h2>
          <div className="cta" style={{ justifyContent: "center" }}>
            <Link href={signup} className="btn">{practise}</Link>
            <Link href="/demo" className="btn o">See a scored answer</Link>
          </div>
        </section>

        <h2 className={s.h2}>More interview questions</h2>
        <div className={s.more}>
          {BANK.map((x) => (
            <Link key={x.slug} href={`/interview-questions/${x.slug}`} aria-current={x.slug === b.slug ? "page" : undefined}>
              {x.name}
              <span>{x.kind === "subject" ? "Subject" : "Interview round"}</span>
            </Link>
          ))}
          <Link href="/interview-tips">Interview tips<span>How to answer each round</span></Link>
        </div>
      </main>
    </PublicShell>
  );
}
