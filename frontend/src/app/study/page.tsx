"use client";

import { use, useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { FiFileText, FiTrash2, FiUploadCloud, FiMinus, FiPlus } from "react-icons/fi";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/layout/PageHeader";
import { MockGenLoader } from "@/components/mock/MockGenLoader";
import { api, getToken, isAiBusy, type NotesDetail, type NotesSummary, type SectionStatus, type StudyHow } from "@/lib/api";
import { scoreColor } from "@/lib/score";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { AiBusyDialog } from "@/components/ui/AiBusyDialog";
import s from "./study.module.css";

// The concept subjects freshers are asked in technical rounds. Any other subject can be typed.
const SUBJECTS: { name: string; short?: string; icon: string; topics: string[] }[] = [
  { name: "DBMS", icon: "🗄️", topics: ["Normalization", "Transactions & ACID", "Indexing", "Joins", "Concurrency control", "Keys & constraints"] },
  { name: "Operating Systems", short: "OS", icon: "🖥️", topics: ["Processes & threads", "CPU scheduling", "Deadlocks", "Memory management", "Paging & virtual memory", "Synchronization"] },
  { name: "Computer Networks", short: "CN", icon: "🌐", topics: ["OSI & TCP/IP layers", "TCP vs UDP", "HTTP & HTTPS", "DNS", "IP addressing & subnetting", "What happens when you open a URL"] },
  { name: "OOP", icon: "🧩", topics: ["Encapsulation", "Inheritance", "Polymorphism", "Abstraction", "Interface vs abstract class", "SOLID principles"] },
  { name: "Data Structures & Algorithms", short: "DSA", icon: "🧮", topics: ["Arrays & strings", "Hashing", "Linked lists", "Stacks & queues", "Trees & BST", "Sorting", "Time & space complexity"] },
  { name: "SQL", icon: "🔎", topics: ["Joins", "GROUP BY & HAVING", "Subqueries", "Indexes", "Window functions", "Keys & constraints"] },
  { name: "Java", icon: "☕", topics: ["Collections", "Exception handling", "Multithreading", "JVM & memory", "String handling", "Java 8 features"] },
  { name: "System Design basics", short: "System Design", icon: "🏗️", topics: ["Scalability", "Caching", "Load balancing", "SQL vs NoSQL", "REST API design", "Message queues"] },
];

const STATUS: Record<SectionStatus, { label: string; cls: string }> = {
  UNTESTED: { label: "Not asked yet", cls: s.untested },
  SOLID: { label: "Solid", cls: s.solid },
  SHAKY: { label: "Shaky", cls: s.shaky },
  WEAK: { label: "Weak", cls: s.weak },
};

const MAX_QUESTIONS = 8;
const MARKS = [
  { key: "two", marks: 2, label: "2 marks", hint: "Short answer · two or three sentences" },
  { key: "five", marks: 5, label: "5 marks", hint: "A paragraph · four or five points with an example" },
  { key: "ten", marks: 10, label: "10 marks", hint: "Long answer · explained in detail" },
] as const;
type MarkKey = (typeof MARKS)[number]["key"];

/** A Study round's setup, remembered in this browser so the same routine can be repeated in one tap. */
type SavedSetup = {
  source: "subject" | "notes";
  subject: string;
  topic: string;
  notesId?: string;
  notesTitle?: string;
  section?: { id: string; label: string };
  focus?: "WEAK" | "NEW";
  style: "INTERVIEW" | "EXAM";
  count: number;
  paper: Record<MarkKey, number>;
};
const LAST_KEY = "acely_study_last";

function describe(x: SavedSetup): string {
  const what = x.source === "subject" ? x.subject : x.notesTitle ?? "Your notes";
  const where = x.section ? x.section.label : x.topic ? x.topic
    : x.focus === "WEAK" ? "weak sections" : x.focus === "NEW" ? "new sections" : "";
  const how = x.style === "EXAM"
    ? `Exam paper: ${[x.paper.two && `${x.paper.two} × 2 marks`, x.paper.five && `${x.paper.five} × 5 marks`, x.paper.ten && `${x.paper.ten} × 10 marks`].filter(Boolean).join(", ")}`
    : `Interview style, ${x.count} questions`;
  return [what, where, how].filter(Boolean).join(" · ");
}

export default function StudyPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const router = useRouter();
  // ?subject=DBMS and ?style=exam (from a Prep tips guide) open the page with that already chosen.
  const sp = use(searchParams);
  const askedSubject = typeof sp.subject === "string" ? sp.subject.replace(/\s+/g, " ").trim().slice(0, 80) : "";
  const builtIn = SUBJECTS.find((x) => x.name === askedSubject)?.name;
  // A built-in subject selects its tile; any other name (for example a topic from an interview plan) is typed in for them.
  const wantedSubject = builtIn ?? (askedSubject.length >= 2 ? askedSubject : undefined);
  const wantedTopic = builtIn && typeof sp.topic === "string" ? sp.topic.slice(0, 80) : "";
  const fileRef = useRef<HTMLInputElement>(null);
  const startingRef = useRef(false);
  // The notes the user asked for most recently. A slower, older request must never overwrite a newer one.
  const wantedNotes = useRef<string | null>(null);

  // 1 — what to be asked about
  const [source, setSource] = useState<"subject" | "notes">("subject");
  const [subject, setSubject] = useState(wantedSubject ?? "DBMS");
  const [custom, setCustom] = useState(!!wantedSubject && !builtIn);
  const [topic, setTopic] = useState(wantedTopic);
  // Notes: a section tapped on the map (asked from exactly that section) — typing a topic clears it.
  const [section, setSection] = useState<{ id: string; label: string } | null>(null);
  const [notesFailed, setNotesFailed] = useState(false);
  const [notes, setNotes] = useState<NotesSummary[] | null>(null);
  const [detail, setDetail] = useState<NotesDetail | null>(null);
  const [uploading, setUploading] = useState(false);
  const [pasteOpen, setPasteOpen] = useState(false);
  const [pasteTitle, setPasteTitle] = useState("");
  const [pasteText, setPasteText] = useState("");
  const [dragOver, setDragOver] = useState(false);
  // 2 — how to be asked
  const [style, setStyle] = useState<"INTERVIEW" | "EXAM">(sp.style === "exam" ? "EXAM" : "INTERVIEW");
  const [count, setCount] = useState(5);
  const [paper, setPaper] = useState<Record<MarkKey, number>>({ two: 2, five: 2, ten: 1 });

  const [lastScore, setLastScore] = useState<Record<string, number>>({});
  const [error, setError] = useState("");
  const [creating, setCreating] = useState(false);
  const [deleting, setDeleting] = useState<{ id: string; title: string } | null>(null);

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    api.notes().then(setNotes).catch(() => { setNotes([]); setNotesFailed(true); });
    queueMicrotask(() => {
      try {
        const raw = window.localStorage.getItem(LAST_KEY);
        const saved = raw ? (JSON.parse(raw) as SavedSetup) : null;
        if (saved && (saved.source === "subject" || saved.source === "notes") && saved.paper && typeof saved.count === "number") setLast(saved);
      } catch { /* nothing saved, or storage blocked */ }
    });
    // The latest score per subject, for the little badge on each subject tile (list is newest-first).
    api.reports().then((rs) => {
      const latest: Record<string, number> = {};
      for (const r of rs) {
        const key = r.role.toLowerCase();
        if (r.origin === "SUBJECT" && r.status === "COMPLETED" && r.overallScore != null && !(key in latest)) {
          latest[key] = r.overallScore;
        }
      }
      setLastScore(latest);
    }).catch(() => {});
  }, [router]);

  const known = SUBJECTS.find((x) => x.name === subject);
  const totalQuestions = style === "EXAM" ? paper.two + paper.five + paper.ten : count;
  const totalMarks = paper.two * 2 + paper.five * 5 + paper.ten * 10;
  const subjectReady = subject.trim().length >= 2;
  const canStart = totalQuestions > 0 && (source === "subject" ? subjectReady : !!detail);

  const summaryWhat = source === "subject" ? (subjectReady ? subject.trim() : "Pick a subject") : (detail?.title ?? "Pick your notes");

  function pickSubject(name: string) {
    setSubject(name);
    setCustom(false);
    setTopic("");
    setError("");
  }
  function switchSource(next: "subject" | "notes") {
    setSource(next);
    setTopic("");
    setSection(null);
    setError("");
    // Open the most recent notes straight away, so their map is on screen without another tap.
    if (next === "notes" && !detail && notes && notes.length > 0) openNotes(notes[0].id);
  }
  async function openNotes(id: string) {
    setError("");
    setTopic("");
    setSection(null);
    setDetail(null);   // never leave the previous notes startable while these load
    wantedNotes.current = id;
    try {
      const d = await api.notesDetail(id);
      if (wantedNotes.current === id) setDetail(d);   // ignore an answer for notes they've since left
    } catch (e) {
      if (wantedNotes.current === id) setError(e instanceof Error ? e.message : "Couldn't open those notes.");
    }
  }
  async function upload(input: { file?: File; text?: string; title?: string }) {
    setError("");
    setUploading(true);
    try {
      const d = await api.uploadNotes(input);
      wantedNotes.current = d.id;
      setDetail(d);
      setNotes((previous) => [d, ...(previous ?? []).filter((note) => note.id !== d.id)]);
      setPasteOpen(false);
      setPasteText("");
      setPasteTitle("");
      setTopic("");
      setSection(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn't read that file.");
    } finally {
      setUploading(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  }
  async function removeNotes(id: string) {
    setDeleting(null);
    try {
      await api.deleteNotes(id);
      setNotes((ns) => (ns ? ns.filter((n) => n.id !== id) : ns));
      if (detail?.id === id) setDetail(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn't delete those notes.");
    }
  }
  function bump(key: MarkKey, by: number) {
    setPaper((p) => {
      const next = Math.max(0, p[key] + by);
      const others = p.two + p.five + p.ten - p[key];
      return { ...p, [key]: Math.min(next, MAX_QUESTIONS - others) };
    });
  }

  const [aiBusy, setAiBusy] = useState(false);
  // Notes with no section or topic chosen: the recommended mix, only weak sections, or only untried ones.
  const [focus, setFocus] = useState<"" | "WEAK" | "NEW">("");
  // The last round they started, so the same routine can be repeated in one tap.
  const [last, setLast] = useState<SavedSetup | null>(null);
  const presetRef = useRef<SavedSetup | null>(null);

  /** What is on screen right now, as a setup that can be saved and repeated. */
  function currentSetup(): SavedSetup {
    const free = source === "notes" && !section && !topic.trim();
    return {
      source, subject: subject.trim(), topic: source === "notes" && section ? "" : topic.trim(),
      notesId: source === "notes" ? detail?.id : undefined,
      notesTitle: source === "notes" ? detail?.title : undefined,
      section: source === "notes" && section ? section : undefined,
      focus: free && focus ? focus : undefined,
      style, count, paper,
    };
  }

  /** Start a round from what's on screen, or (preset) repeat a saved setup exactly. */
  async function start(allowStandard = false, preset: SavedSetup | null = null) {
    const setup = preset ?? currentSetup();
    if ((!preset && !canStart) || startingRef.current) return;
    presetRef.current = preset;   // so "Try again" in the AI-busy popup repeats the same thing
    setAiBusy(false);
    startingRef.current = true;   // locked at once — see MockSetup for why a state flag is not enough
    setError("");
    setCreating(true);
    const where = setup.section ? { sectionId: setup.section.id, topic: "" } : { topic: setup.topic };
    const extra = { ...(allowStandard ? { allowStandard } : {}), ...(setup.focus ? { focus: setup.focus } : {}) };
    const how: StudyHow = setup.style === "EXAM"
      ? { ...where, ...extra, style: "EXAM", twoMark: setup.paper.two, fiveMark: setup.paper.five, tenMark: setup.paper.ten }
      : { ...where, ...extra, style: "INTERVIEW", count: setup.count };
    try {
      const session = setup.source === "subject"
        ? await api.studySubject(setup.subject, how)
        : await api.studyNotes(setup.notesId!, how);
      try { window.localStorage.setItem(LAST_KEY, JSON.stringify(setup)); } catch { /* storage blocked: nothing to repeat next time */ }
      router.push(`/mock/${session.id}`);
    } catch (e) {
      startingRef.current = false;
      setCreating(false);
      if (isAiBusy(e)) { setAiBusy(true); return; }
      setError(e instanceof Error ? e.message : "Couldn’t start the round. Try again.");
    }
  }

  // Which sections a notes round will use when none is chosen, and why. This mirrors the server's
  // pick (StudyService.start), so what is promised here is what gets asked.
  const notesPlan = useMemo(() => {
    if (source !== "notes" || !detail || section || topic.trim()) return null;
    const map = detail.map;
    const n = Math.max(1, Math.min(totalQuestions, MAX_QUESTIONS, map.length));
    const untried = map.filter((m) => m.score == null);
    const byWeakest = map.filter((m) => m.score != null).sort((a, b) => (a.score! - b.score!) || (a.ordinal - b.ordinal));
    const spread = (k: number) => Array.from({ length: k }, (_, i) => untried[Math.floor((i * untried.length) / k)]);
    let picked: typeof map;
    if (focus === "NEW") picked = spread(Math.min(n, untried.length));
    else if (focus === "WEAK") picked = byWeakest.filter((m) => m.score! < 70).slice(0, n);
    else picked = untried.length >= n ? spread(n) : [...untried, ...byWeakest.slice(0, n - untried.length)];
    const fresh = picked.filter((m) => m.score == null).length;
    const hard = picked.filter((m) => m.score != null && m.score < 70).length;
    const solid = picked.length - fresh - hard;
    const parts = [
      fresh ? `${fresh} you haven't tried` : "",
      hard ? `${hard} you found difficult` : "",
      solid ? `${solid} to keep fresh` : "",
    ].filter(Boolean);
    return {
      weak: byWeakest.filter((m) => m.score! < 70).length,
      untried: untried.length,
      why: parts.length ? `${picked.length === 1 ? "1 section" : `${picked.length} sections`}: ${parts.join(", ")}` : "",
      labels: [...picked].sort((a, b) => a.ordinal - b.ordinal).map((m) => m.label.replace(" (cont.)", "")),
    };
  }, [source, detail, section, topic, totalQuestions, focus]);

  const repeatable = last && !wantedSubject && sp.style !== "exam"
    && (last.source === "subject" ? last.subject.length >= 2 : !!notes?.some((n) => n.id === last.notesId))
    ? last : null;

  const sectionStats = useMemo(() => {
    if (!detail) return null;
    const c = { SOLID: 0, SHAKY: 0, WEAK: 0, UNTESTED: 0 };
    for (const m of detail.map) c[m.status]++;
    return c;
  }, [detail]);

  if (creating) {
    return (
      <MockGenLoader
        title={style === "EXAM" ? "Setting your paper…" : "Writing your questions…"}
        steps={source === "notes"
          ? ["Finding the right part of your notes", "Writing questions from it", "Getting ready to check your answers"]
          : ["Picking the concepts that get asked", "Writing your questions", "Calibrating to your level"]}
      />
    );
  }

  return (
    <AppShell>
      <div className={s.page}>
        <PageHeader
          eyebrow="Study"
          title="Get asked. Find out what you really know."
          subtitle="Practise DBMS, operating systems, networks or a subject of your choice. You can also get questions based on your notes."
        />
        {repeatable && (
          <div className={s.repeat} data-repeat>
            <div><b>Repeat your last round</b><span>{describe(repeatable)}</span></div>
            <div className={s.repeatActs}>
              <button className="btn sm" onClick={() => void start(false, repeatable)}>Start again →</button>
              <button className={s.repeatX} aria-label="Dismiss" onClick={() => { setLast(null); try { window.localStorage.removeItem(LAST_KEY); } catch { /* ignore */ } }}>×</button>
            </div>
          </div>
        )}

        <div className={s.grid}>
          <div className={s.main}>
            {/* ── 1 · What ── */}
            <section className={s.card}>
              <div className={s.step}><span>1</span> What should we ask you about?</div>

              <div className={s.seg} role="tablist">
                <button role="tab" aria-selected={source === "subject"} className={`${s.segBtn}${source === "subject" ? " " + s.on : ""}`} onClick={() => switchSource("subject")}>
                  📚 <b>A subject</b><em>No upload needed</em>
                </button>
                <button role="tab" aria-selected={source === "notes"} className={`${s.segBtn}${source === "notes" ? " " + s.on : ""}`} onClick={() => switchSource("notes")}>
                  📄 <b>My notes</b><em>Asked from what you upload</em>
                </button>
              </div>

              {source === "subject" ? (
                <>
                  <div className={s.subjects} data-tour="study-subjects">
                    {SUBJECTS.map((x) => {
                      const last = lastScore[x.name.toLowerCase()];
                      return (
                        <button key={x.name} className={`${s.subject}${!custom && subject === x.name ? " " + s.on : ""}`} onClick={() => pickSubject(x.name)}>
                          <span className={s.sIcon}>{x.icon}</span>
                          <span className={s.sName}>{x.short ?? x.name}</span>
                          {last != null && <span className={s.sScore} style={{ color: scoreColor(last) }} title={`Your last round on this subject: ${last} out of 100`}>last {last}</span>}
                        </button>
                      );
                    })}
                    <button className={`${s.subject}${custom ? " " + s.on : ""}`} onClick={() => { setCustom(true); setSubject(""); setTopic(""); }}>
                      <span className={s.sIcon}>✏️</span>
                      <span className={s.sName}>Any other subject</span>
                    </button>
                  </div>

                  {custom && (
                    <label className="field" style={{ marginTop: 14, marginBottom: 0 }}>
                      <span>Your subject</span>
                      <input autoFocus value={subject} maxLength={80} onChange={(e) => setSubject(e.target.value)} placeholder="e.g. Python, Machine Learning, Thermodynamics, Economics" />
                    </label>
                  )}

                  <div className={s.topic}>
                    <div className={s.label}>Topic <em>(optional)</em></div>
                    {known && !custom && (
                      <div className={s.chips}>
                        {known.topics.map((t) => (
                          <button key={t} className={`${s.chip}${topic === t ? " " + s.on : ""}`} onClick={() => setTopic(topic === t ? "" : t)}>{t}</button>
                        ))}
                      </div>
                    )}
                    <input className={s.input} value={topic} maxLength={200} onChange={(e) => setTopic(e.target.value)} placeholder="…or type any topic or portion. Leave empty for a mix of the whole subject." />
                  </div>
                </>
              ) : (
                <>
                  <input ref={fileRef} type="file" accept=".pdf,.docx,.txt,.md" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) upload({ file: f }); }} />

                  {uploading ? (
                    <div className={s.reading}><span className="loader-spin" /> Reading your notes and splitting them into sections…</div>
                  ) : (
                    <>
                      {(notes ?? []).length > 0 && (
                        <div className={s.notesList}>
                          {notes!.map((n) => {
                            const pct = n.sections ? Math.round((n.covered / n.sections) * 100) : 0;
                            return (
                              <div key={n.id} className={`${s.note}${detail?.id === n.id ? " " + s.on : ""}`}>
                                <button className={s.noteMain} onClick={() => openNotes(n.id)}>
                                  <FiFileText className={s.noteIc} />
                                  <span className={s.noteText}>
                                    <b>{n.title}</b>
                                    <em>{n.sections} section{n.sections === 1 ? "" : "s"} · {n.covered} asked · {n.solid} solid</em>
                                    <span className={s.noteBar}><i style={{ width: `${pct}%` }} /></span>
                                  </span>
                                </button>
                                <button className={s.noteDel} aria-label={`Delete ${n.title}`} title="Delete these notes" onClick={() => setDeleting({ id: n.id, title: n.title })}><FiTrash2 /></button>
                              </div>
                            );
                          })}
                        </div>
                      )}

                      <div
                        className={`${s.drop}${dragOver ? " " + s.over : ""}${(notes ?? []).length > 0 ? " " + s.compact : ""}`}
                        onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
                        onDragLeave={() => setDragOver(false)}
                        onDrop={(e) => { e.preventDefault(); setDragOver(false); const f = e.dataTransfer.files?.[0]; if (f) upload({ file: f }); }}
                      >
                        <FiUploadCloud className={s.dropIc} />
                        <div>
                          <b>{(notes ?? []).length > 0 ? "Add more notes" : "Upload your notes"}</b>
                          <p>Upload a PDF, Word document or text file up to about 35 pages.</p>
                        </div>
                        <div className={s.dropActions}>
                          <button className="btn sm" onClick={() => fileRef.current?.click()}>Choose a file</button>
                          <button className="btn o sm" onClick={() => setPasteOpen((o) => !o)}>{pasteOpen ? "Close" : "Paste text"}</button>
                        </div>
                      </div>

                      {pasteOpen && (
                        <div className={s.paste}>
                          <input className={s.input} value={pasteTitle} maxLength={120} onChange={(e) => setPasteTitle(e.target.value)} placeholder="e.g. DBMS Unit 3" />
                          <textarea className={s.input} rows={7} value={pasteText} onChange={(e) => setPasteText(e.target.value)} placeholder="Paste the chapter or notes here…" />
                          <button className="btn sm" disabled={pasteText.trim().length < 50} onClick={() => upload({ text: pasteText, title: pasteTitle.trim() || undefined })}>Save these notes</button>
                        </div>
                      )}
                      {error && <p className="auth-error" style={{ marginTop: 12 }}>{error}</p>}
                      {notesFailed && <p className="auth-error" style={{ marginTop: 12 }}>We couldn&apos;t load your saved notes just now. <button className={s.linkBtn} onClick={() => window.location.reload()}>Try again</button></p>}
                      <p className={s.fine}>Acely stores the extracted text. For scans or photos, paste the text instead.</p>
                    </>
                  )}

                  {detail && !uploading && (
                    <div className={s.map}>
                      <div className={s.mapHead}>
                        <div className={s.label} style={{ margin: 0 }}>{detail.title} · Progress by section</div>
                        {sectionStats && (
                          <div className={s.legend}>
                            <span className={s.solid}>{sectionStats.SOLID} solid</span>
                            <span className={s.shaky}>{sectionStats.SHAKY} shaky</span>
                            <span className={s.weak}>{sectionStats.WEAK} weak</span>
                            <span className={s.untested}>{sectionStats.UNTESTED} not asked</span>
                          </div>
                        )}
                      </div>
                      <div className={s.tiles}>
                        {detail.map.map((m) => {
                          const label = m.label.replace(" (cont.)", "");
                          return (
                            <button key={m.id} className={`${s.tile} ${STATUS[m.status].cls}${section?.id === m.id ? " " + s.on : ""}`} title={m.preview} aria-pressed={section?.id === m.id}
                              onClick={() => { setTopic(""); setSection(section?.id === m.id ? null : { id: m.id, label }); }}>
                              <b>{m.label}</b>
                              <em>{m.score != null ? `${STATUS[m.status].label} · ${m.score}` : STATUS[m.status].label}</em>
                            </button>
                          );
                        })}
                      </div>
                      {notesPlan && (
                        <div className={s.focus} data-notes-plan>
                          <div className={s.label}>How should sections be picked?</div>
                          <div className={s.chips}>
                            <button className={`${s.chip}${focus === "" ? " " + s.on : ""}`} aria-pressed={focus === ""} onClick={() => setFocus("")}>Recommended mix</button>
                            <button className={`${s.chip}${focus === "WEAK" ? " " + s.on : ""}`} aria-pressed={focus === "WEAK"} disabled={notesPlan.weak === 0} onClick={() => setFocus("WEAK")}>Revise weak sections ({notesPlan.weak})</button>
                            <button className={`${s.chip}${focus === "NEW" ? " " + s.on : ""}`} aria-pressed={focus === "NEW"} disabled={notesPlan.untried === 0} onClick={() => setFocus("NEW")}>Cover new sections ({notesPlan.untried})</button>
                          </div>
                          {notesPlan.why && <p className={s.why}><b>This round asks from {notesPlan.why}.</b> {notesPlan.labels.join(" · ")}</p>}
                        </div>
                      )}
                      <div className={s.topic}>
                        <div className={s.label}>Topic <em>(optional)</em></div>
                        <input className={s.input} value={section ? section.label : topic} maxLength={200} onChange={(e) => { setSection(null); setTopic(e.target.value); }} placeholder="Tap a section above, or describe a topic in your own words. Leave empty and we'll cover what you haven't been asked yet." />
                        {!detail.semanticSearch && <p className={s.fine}>Search by meaning is unavailable for these notes right now, so use words that appear in them.</p>}
                      </div>
                    </div>
                  )}
                </>
              )}
            </section>

            {/* ── 2 · How ── */}
            <section className={s.card}>
              <div className={s.step}><span>2</span> How should we ask?</div>
              <div className="mode-toggle">
                <button style={{ textAlign: "left" }} className={`mode-opt${style === "INTERVIEW" ? " active" : ""}`} onClick={() => setStyle("INTERVIEW")}>
                  🎤 Interview style<em>Asked the way an interviewer would, scored out of 100</em>
                </button>
                <button style={{ textAlign: "left" }} className={`mode-opt${style === "EXAM" ? " active" : ""}`} onClick={() => setStyle("EXAM")}>
                  📝 Exam style<em>Short and long answers that carry marks</em>
                </button>
              </div>

              {style === "INTERVIEW" ? (
                <div className={s.how}>
                  <div className={s.label}>How many questions?</div>
                  <div className="level-row">
                    {[3, 4, 5, 6, 8].map((n) => (
                      <button key={n} className={`level-pill${count === n ? " active" : ""}`} onClick={() => setCount(n)}>{n}</button>
                    ))}
                  </div>
                </div>
              ) : (
                <div className={s.how}>
                  <div className={s.label}>Build your paper <em>(up to {MAX_QUESTIONS} questions)</em></div>
                  {MARKS.map((m) => (
                    <div className={s.counter} key={m.key}>
                      <div className={s.cText}><b>{m.label}</b><em>{m.hint}</em></div>
                      <div className={s.cCtl}>
                        <button aria-label={`Fewer ${m.label} questions`} disabled={paper[m.key] === 0} onClick={() => bump(m.key, -1)}><FiMinus /></button>
                        <span aria-live="polite">{paper[m.key]}</span>
                        <button aria-label={`More ${m.label} questions`} disabled={totalQuestions >= MAX_QUESTIONS} onClick={() => bump(m.key, 1)}><FiPlus /></button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          </div>

          {/* ── Summary + start ── */}
          <aside className={s.aside}>
            <div className={s.asideK}>{style === "EXAM" ? "Your paper" : "Your round"}</div>
            <h3 className={s.asideH}>{summaryWhat}</h3>
            <dl className={s.facts}>
              <div><dt>Topic</dt><dd>{(source === "notes" && section ? section.label : topic.trim()) || (source === "notes" ? "What you haven't been asked yet" : "A mix of the subject")}</dd></div>
              <div><dt>Style</dt><dd>{style === "EXAM" ? "Exam (marked answers)" : "Interview"}</dd></div>
              <div><dt>Questions</dt><dd>{totalQuestions}{style === "EXAM" && totalQuestions > 0 ? ` · ${totalMarks} marks in total` : ""}</dd></div>
            </dl>
            <button className="btn" style={{ width: "100%", justifyContent: "center" }} disabled={!canStart} onClick={() => void start()}>
              {style === "EXAM" ? "Start the paper →" : "Start →"}
            </button>
            {error && <p className="auth-error" style={{ marginTop: 12 }}>{error}</p>}
            <div className={s.note2}>
              {source === "notes"
                ? <>✅ Every answer is checked against <b>your own notes</b>, and you&apos;ll see the exact part it came from.</>
                : <>ℹ️ With no notes, answers are checked against <b>standard knowledge</b> of the subject. Upload your notes to be marked against your own material.</>}
            </div>
            <div className={s.note2}>🎙️ Speak or type each answer. You get feedback and an example answer after every one, and can retry.</div>
          </aside>
        </div>
      </div>
      <AiBusyDialog
        open={aiBusy}
        readyMade={source === "notes"
          ? "on the sections of your notes"
          : `on ${known ? known.short ?? known.name : subject.trim()}${topic.trim() ? `, ${topic.trim()}` : ""}`}
        onRetry={() => void start(false, presetRef.current)}
        onReadyMade={() => void start(true, presetRef.current)}
        onClose={() => setAiBusy(false)}
      />
      <ConfirmDialog
        open={!!deleting}
        title={`Delete “${deleting?.title ?? ""}”?`}
        body="These notes and your progress on them will be deleted. Your past reports stay, but they will no longer show the passages your answers were checked against, and any unfinished round on these notes will be checked against general knowledge instead."
        confirmLabel="Delete notes"
        onConfirm={() => deleting && removeNotes(deleting.id)}
        onCancel={() => setDeleting(null)}
      />
    </AppShell>
  );
}
