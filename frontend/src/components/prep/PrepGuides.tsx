import Link from "next/link";
import { authHref } from "@/lib/authNext";
import s from "./prep.module.css";

/**
 * The interview guides. Shown twice: inside the app (Prep tips) where each guide links straight to
 * the matching round, and publicly at /interview-tips where those links go to sign-up instead.
 */
export type PrepMode = "app" | "public";

export const PREP_TOC = [
  { id: "tmay", label: "Tell me about yourself" },
  { id: "hr", label: "HR round" },
  { id: "logistics", label: "Pay & logistics" },
  { id: "technical", label: "Technical" },
  { id: "fundamentals", label: "CS fundamentals" },
  { id: "concept", label: "One concept, two ways" },
  { id: "resume", label: "Resume questions" },
  { id: "exam", label: "2, 5, 10 mark answers" },
  { id: "coding", label: "Coding round" },
  { id: "behavioral", label: "Behavioral · STAR" },
  { id: "failure", label: "Failure & conflict" },
  { id: "project", label: "Project" },
  { id: "questions", label: "Questions to ask" },
  { id: "day", label: "Interview day" },
  { id: "nerves", label: "Calm the nerves" },
];

function Step({ n, children }: { n: number; children: React.ReactNode }) {
  return (
    <div className={s.step}>
      <span className={s.n}>{n}</span>
      <span className={s.t}>{children}</span>
    </div>
  );
}

/** "Practise this now": the matching round in the app, or sign-up on the public page. */
function Go({ mode, href, label }: { mode: PrepMode; href: string; label: string }) {
  return (
    <div className={s.go}>
      <Link href={mode === "app" ? href : authHref("/signup", href)} className="btn sm">
        {mode === "public" ? "Sign up free to practise this" : label} →
      </Link>
    </div>
  );
}

/** The public question page for each subject named in the fundamentals guide. */
const SUBJECT_PAGE: Record<string, string> = {
  "OOP": "oop", "DBMS": "dbms", "Operating Systems": "operating-systems",
  "Data Structures & Algorithms": "data-structures-algorithms", "Computer Networks": "computer-networks",
};

/** A small link from one subject: its study round in the app, its question page on the public site. */
function Sub({ mode, subject }: { mode: PrepMode; subject: string }) {
  return mode === "app" ? (
    <Link className={s.sub} href={`/study?subject=${encodeURIComponent(subject)}`}>Practise {subject} questions →</Link>
  ) : (
    <Link className={s.sub} href={`/interview-questions/${SUBJECT_PAGE[subject] ?? ""}`}>See {subject} interview questions →</Link>
  );
}

export function PrepGuides({ mode }: { mode: PrepMode }) {
  return (
    <>
      <div className={s.plan}>
        <b>Interview this week?</b>
        <ol>
          <li><a href="#tmay">Fix your “tell me about yourself”</a> first. It is the most common opener.</li>
          <li><a href="#resume">Go through your resume line by line</a>, then <a href="#fundamentals">revise one core subject a day</a>.</li>
          <li>The day before, read <a href="#day">the interview-day checklist</a>.</li>
        </ol>
      </div>
      <div className={s.toc}>
        {PREP_TOC.map((t) => (
          <a key={t.id} href={`#${t.id}`}>{t.label}</a>
        ))}
      </div>

      {/* TMAY */}
      <section className={s.guide} id="tmay">
        <div className={s.q}><span className={s.ic}>👋</span><h3>“Tell me about yourself”</h3><span className={s.sec}>Every interview</span></div>
        <p className={s.why}>Aim for 60 to 90 seconds. Give the interviewer enough context to ask a follow-up.</p>
        <div className={s.steps}>
          <Step n={1}><b>Present.</b> <em>What you do now (course, recent role, or focus).</em></Step>
          <Step n={2}><b>Past.</b> <em>One or two things that led here, such as a project, internship or skill.</em></Step>
          <Step n={3}><b>Future.</b> <em>Why this role is the natural next step for you.</em></Step>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Example · fresher</div>
          <i>“I&apos;m a final-year CS student who fell for frontend work while building a food-delivery clone
          in React. I liked turning designs into something people could click. Since then I&apos;ve shipped
          three side projects and a college-fest site used by 2,000 students. I&apos;m after a frontend role
          where I can keep learning from a strong team, which is exactly why this one caught my eye.”</i>
        </div>
        <div className={s.dd}>
          <div className={`${s.dcard} ${s.do}`}><div className={s.h}>✓ Do</div><ul><li>Keep it tight and relevant</li><li>End on why you&apos;re here</li><li>Sound like a person, not a resume</li></ul></div>
          <div className={`${s.dcard} ${s.dont}`}><div className={s.h}>✕ Avoid</div><ul><li>Your whole life story</li><li>Reading your CV out loud</li><li>“Hardworking &amp; passionate” with no proof</li></ul></div>
        </div>
        <Go mode={mode} href="/mock/new?type=HR" label="Practise an HR round" />
      </section>

      {/* HR */}
      <section className={s.guide} id="hr">
        <div className={s.q}><span className={s.ic}>💼</span><h3>The HR round</h3><span className={s.sec}>HR</span></div>
        <p className={s.why}>Explain what interests you about this job and how it fits what you want to learn next.</p>
        <div className={s.qlist}>
          <div className={s.qi}><b>“Why do you want to work here?”</b><span>Mention a product, technology or part of the role that genuinely interests you. Say why.</span></div>
          <div className={s.qi}><b>“Where do you see yourself in 5 years?”</b><span>Describe a skill or responsibility you&apos;d like to grow into in this role.</span></div>
          <div className={s.qi}><b>“Why should we hire you?”</b><span>Match 2–3 of their needs to your strengths, briefly. Confidence, not arrogance.</span></div>
          <div className={s.qi}><b>“What&apos;s your biggest weakness?”</b><span>Name a real, fixable gap + what you&apos;re doing about it. Never “I&apos;m a perfectionist.”</span></div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Example · weakness</div>
          <i>“I used to jump into coding before fully planning. On my last project it caused a rewrite, so
          now I sketch the data flow first. It&apos;s already saved me time on the two projects since.”</i>
        </div>
        <Go mode={mode} href="/mock/new?type=HR" label="Practise an HR round" />
      </section>

      {/* Pay & logistics */}
      <section className={s.guide} id="logistics">
        <div className={s.q}><span className={s.ic}>🧾</span><h3>Pay &amp; logistics</h3><span className={s.sec}>HR</span></div>
        <p className={s.why}>Be clear about pay, notice period, location and shifts.</p>
        <div className={s.qlist}>
          <div className={s.qi}><b>“What&apos;s your expected salary?”</b><span>As a fresher: “I&apos;d like to be aligned with the market standard for this role. I&apos;m open to discussing.” Don&apos;t demand a number or lowball yourself.</span></div>
          <div className={s.qi}><b>“Are you okay to relocate / work in shifts?”</b><span>Say what you can commit to. Ask about the location or shift timings if you need more detail.</span></div>
          <div className={s.qi}><b>“What&apos;s your notice period / when can you join?”</b><span>Freshers: “I can join immediately” (or your real date). Simple and confident.</span></div>
          <div className={s.qi}><b>“Are you interviewing elsewhere?”</b><span>If you have other interviews, “I&apos;m in a couple of hiring processes” is enough.</span></div>
        </div>
        <Go mode={mode} href="/mock/new?type=HR" label="Practise an HR round" />
      </section>

      {/* Technical */}
      <section className={s.guide} id="technical">
        <div className={s.q}><span className={s.ic}>⚙️</span><h3>Answering technical questions</h3><span className={s.sec}>Technical</span></div>
        <p className={s.why}>They care <i>how you think</i> as much as the final answer. Make your reasoning visible.</p>
        <div className={s.steps}>
          <Step n={1}><b>Restate the question.</b> <em>Confirm you understood it.</em></Step>
          <Step n={2}><b>Think aloud.</b> <em>Say your assumptions and options out loud.</em></Step>
          <Step n={3}><b>Weigh trade-offs.</b> <em>“I&apos;d pick X over Y because…”. This is what separates good answers.</em></Step>
          <Step n={4}><b>Give an example.</b> <em>A tiny concrete case beats an abstract definition.</em></Step>
        </div>
        <Go mode={mode} href="/mock/new?type=TECHNICAL" label="Practise a technical round" />
      </section>

      {/* CS fundamentals */}
      <section className={s.guide} id="fundamentals">
        <div className={s.q}><span className={s.ic}>📖</span><h3>CS fundamentals to revise</h3><span className={s.sec}>Technical</span></div>
        <p className={s.why}>Be ready to explain the basics and apply them to a small example.</p>
        <div className={s.qlist}>
          <div className={s.qi}><b>OOP</b><span>Encapsulation, inheritance, polymorphism, and abstraction. Have an example of each.</span><Sub mode={mode} subject="OOP" /></div>
          <div className={s.qi}><b>DBMS &amp; SQL</b><span>Joins, normalization, indexes and keys. Practise writing a query without notes.</span><Sub mode={mode} subject="DBMS" /></div>
          <div className={s.qi}><b>Operating Systems</b><span>Process vs thread, deadlock, scheduling, memory basics.</span><Sub mode={mode} subject="Operating Systems" /></div>
          <div className={s.qi}><b>DSA</b><span>Arrays, strings, hashing, recursion and sorting.</span><Sub mode={mode} subject="Data Structures & Algorithms" /></div>
          <div className={s.qi}><b>Networks</b><span>OSI layers, TCP vs UDP, and “what happens when you type a URL and hit enter.”</span><Sub mode={mode} subject="Computer Networks" /></div>
          <div className={s.qi}><b>Everything on your resume</b><span>If you wrote “React,” expect hooks &amp; rendering questions. Be ready to explain where you used them and what you built.</span></div>
        </div>
      </section>

      {/* One concept, asked two ways */}
      <section className={s.guide} id="concept">
        <div className={s.q}><span className={s.ic}>🔁</span><h3>One concept, asked two ways</h3><span className={s.sec}>Technical · Study</span></div>
        <p className={s.why}>The same topic needs a different answer in an interview and in a written exam. Take database indexes.</p>
        <div className={s.dd}>
          <div className={s.dcard} style={{ background: "var(--bg)" }}>
            <div className={s.h} style={{ color: "var(--brandink)" }}>In an interview</div>
            <ul style={{ listStyle: "none", paddingLeft: 0 }}>
              <li><b>“A query on our orders table is slow. What would you check?”</b></li>
              <li>Talk it through: look at the query plan, see if the WHERE column is indexed, add an index, and mention the trade-off: an index can slow down writes.</li>
            </ul>
          </div>
          <div className={s.dcard} style={{ background: "var(--bg)" }}>
            <div className={s.h} style={{ color: "var(--brandink)" }}>In an exam · 5 marks</div>
            <ul style={{ listStyle: "none", paddingLeft: 0 }}>
              <li><b>“What is an index? Explain how it speeds up a search.”</b></li>
              <li>Write it out: definition, how a B+ tree avoids scanning every row, one example, one advantage and one drawback.</li>
            </ul>
          </div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Check yourself</div>
          Can you answer both without notes? If only one, practise the other style.
        </div>
        <Go mode={mode} href="/study?subject=DBMS&topic=Indexing" label="Practise DBMS indexing" />
      </section>

      {/* Resume questions */}
      <section className={s.guide} id="resume">
        <div className={s.q}><span className={s.ic}>📄</span><h3>Questions from your resume</h3><span className={s.sec}>Technical · Project</span></div>
        <p className={s.why}>Anything on your resume is fair game, and interviewers pick the line you are least ready for. Treat every line as a promise that you can talk about it for two minutes.</p>
        <div className={s.steps}>
          <Step n={1}><b>Go line by line.</b> <em>For each one, can you say what it is, why you chose it, and one thing that went wrong?</em></Step>
          <Step n={2}><b>Know your numbers.</b> <em>If you wrote “improved speed by 40%”, know how you measured it.</em></Step>
          <Step n={3}><b>Be honest about depth.</b> <em>“I used it in one project” is a fine answer. Pretending is not.</em></Step>
          <Step n={4}><b>Cut what you can&apos;t defend.</b> <em>A skill you can&apos;t answer one question on hurts more than it helps.</em></Step>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Worksheet · fill this in for each project</div>
          <b>The problem</b> it solved, in one line. <b>My part</b>, not the team&apos;s. <b>One technical choice</b> and
          why I made it. <b>The outcome</b>, with a number if I have one and how I measured it.
        </div>
        <div className={s.qlist} style={{ marginTop: 14 }}>
          <div className={s.qi}><b>“Walk me through your resume.”</b><span>Two minutes, in order, ending on why you are here. Focus on the three details that matter most for this role.</span></div>
          <div className={s.qi}><b>“Why did you choose this technology?”</b><span>Name what you compared it with and the reason you picked it, even if the reason was “it was what my team knew.”</span></div>
          <div className={s.qi}><b>“What was the hardest part?”</b><span>One specific problem, what you tried first, and what finally worked.</span></div>
        </div>
        <Go mode={mode} href="/resume" label="Get asked about your resume" />
      </section>

      {/* Exam-style answers */}
      <section className={s.guide} id="exam">
        <div className={s.q}><span className={s.ic}>📝</span><h3>Writing 2, 5 and 10 mark answers</h3><span className={s.sec}>Study · Exams</span></div>
        <p className={s.why}>The marks tell you how much to write. Most marks are lost by writing a 2 mark answer for a 10 mark question, or the other way round.</p>
        <div className={s.qlist}>
          <div className={s.qi}><b>2 marks</b><span>Two or three sentences. The definition, then one distinguishing point or a tiny example. Stop there.</span></div>
          <div className={s.qi}><b>5 marks</b><span>A paragraph with four or five points. Define it, explain how it works, give one example, and name one advantage or limit.</span></div>
          <div className={s.qi}><b>10 marks</b><span>A structured answer: a short introduction, the main points under clear headings, a worked example, advantages and disadvantages, and a one-line conclusion.</span></div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Example · 2 marks</div>
          <i>“A functional dependency X → Y holds when two rows that agree on X must also agree on Y. For
          example, roll number determines student name.”</i>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Tip</div>
          For “differentiate” questions, compare point by point on the same things (purpose, speed,
          example) instead of describing one and then the other.
        </div>
        <Go mode={mode} href="/study?style=exam" label="Try an exam-style paper" />
      </section>

      {/* Coding round */}
      <section className={s.guide} id="coding">
        <div className={s.q}><span className={s.ic}>💻</span><h3>The coding round</h3><span className={s.sec}>Technical</span></div>
        <p className={s.why}>They watch <i>how you approach it</i>, not just the final code. Narrate as you go.</p>
        <div className={s.steps}>
          <Step n={1}><b>Clarify.</b> <em>Restate the problem, ask about inputs and edge cases.</em></Step>
          <Step n={2}><b>Example.</b> <em>Walk one small case through by hand.</em></Step>
          <Step n={3}><b>Brute force first.</b> <em>A working solution beats a stuck “optimal” one.</em></Step>
          <Step n={4}><b>Optimise.</b> <em>Then improve time/space and explain the trade-off.</em></Step>
          <Step n={5}><b>Test.</b> <em>Dry-run edge cases: empty, one item, duplicates.</em></Step>
          <Step n={6}><b>State complexity.</b> <em>Time &amp; space, at the end.</em></Step>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Stuck?</div>
          Say it out loud: “Let me think. I could try X or Y.” Reasoning aloud scores far more than silence.
          <b> Never bluff a wrong answer confidently.</b> Explain how you would find the answer.
        </div>
      </section>

      {/* Behavioral / STAR */}
      <section className={s.guide} id="behavioral">
        <div className={s.q}><span className={s.ic}>💬</span><h3>The STAR method for behavioural questions</h3><span className={s.sec}>Behavioral</span></div>
        <p className={s.why}>Use STAR when asked for an example of teamwork, conflict, a mistake or taking initiative.</p>
        <div className={s.starrow}>
          <div className={s.starc}><span className={s.l}>S</span><b>Situation</b><span>Set the scene in a sentence.</span></div>
          <div className={s.starc}><span className={s.l}>T</span><b>Task</b><span>What was your goal or problem?</span></div>
          <div className={s.starc}><span className={s.l}>A</span><b>Action</b><span>What <i>you</i> did. Spend most of your answer here.</span></div>
          <div className={s.starc}><span className={s.l}>R</span><b>Result</b><span>How it turned out. Include a number if you measured one.</span></div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Example · teamwork</div>
          <i>“Our group project was stalling because two of us disagreed on the framework <b>(S/T)</b>. I set
          up a quick call, listed the trade-offs on a shared doc, and we voted <b>(A)</b>. We shipped on
          time and reused that habit on the next project <b>(R)</b>.”</i>
        </div>
        <div className={s.dd}>
          <div className={`${s.dcard} ${s.dont}`}><div className={s.h}>✕ Vague</div><ul style={{ listStyle: "none", paddingLeft: 0 }}><li>“We had some issues in the team but we worked together, communicated well and finished the project successfully.”</li></ul></div>
          <div className={`${s.dcard} ${s.do}`}><div className={s.h}>✓ Specific</div><ul style={{ listStyle: "none", paddingLeft: 0 }}><li>“Two of us wanted different frameworks. I wrote both options with their trade-offs in a shared doc, we voted that evening, and we shipped two days early.”</li></ul></div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Tip</div>
          Give enough context to explain the situation, then spend most of your time on <b>Action</b> and <b>Result</b>.
        </div>
        <Go mode={mode} href="/mock/new?type=BEHAVIORAL" label="Practise a behavioral round" />
      </section>

      {/* Failure & conflict */}
      <section className={s.guide} id="failure">
        <div className={s.q}><span className={s.ic}>🔧</span><h3>“A time you failed / disagreed”</h3><span className={s.sec}>Behavioral</span></div>
        <p className={s.why}>They want honesty + growth, not a humblebrag. “I work too hard” is a non-answer.</p>
        <div className={s.steps}>
          <Step n={1}><b>Pick a real, small one.</b> <em>Genuine, not catastrophic, not fake.</em></Step>
          <Step n={2}><b>Own your part.</b> <em>Don&apos;t blame teammates or circumstances.</em></Step>
          <Step n={3}><b>What you changed.</b> <em>The lesson is the whole point of the question.</em></Step>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Example</div>
          <i>“In a group project I under-tested my module and it broke during the demo. I owned it, fixed it
          that night, and now I write test cases before I call something done.”</i>
        </div>
        <Go mode={mode} href="/mock/new?type=BEHAVIORAL" label="Practise a behavioral round" />
      </section>

      {/* Project */}
      <section className={s.guide} id="project">
        <div className={s.q}><span className={s.ic}>📂</span><h3>Talking about your project</h3><span className={s.sec}>Project</span></div>
        <p className={s.why}>Expect follow-up questions about the parts you built and the decisions you made.</p>
        <div className={s.steps}>
          <Step n={1}><b>What it does.</b> <em>One clear line on the problem it solves.</em></Step>
          <Step n={2}><b>Your role.</b> <em>The parts you personally built, not the team&apos;s.</em></Step>
          <Step n={3}><b>A challenge.</b> <em>One real problem you hit and how you solved it.</em></Step>
          <Step n={4}><b>What you&apos;d change.</b> <em>Shows you reflect and keep learning.</em></Step>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Watch out</div>
          Be ready to separate <b>“I built X”</b> from <b>“we built X.”</b> In a group project they&apos;ll
          push to find your actual contribution. Be ready to point to the parts you wrote.
        </div>
        <Go mode={mode} href="/resume" label="Get asked about your own project" />
      </section>

      {/* Questions to ask them */}
      <section className={s.guide} id="questions">
        <div className={s.q}><span className={s.ic}>🙋</span><h3>“Do you have any questions for us?”</h3><span className={s.sec}>Closing</span></div>
        <p className={s.why}>Bring two or three questions about the work, team or expectations for the role.</p>
        <div className={s.qlist}>
          <div className={s.qi}><b>Good to ask</b><span>“What does a typical first three months look like for someone in this role?”</span></div>
          <div className={s.qi}><b>Good to ask</b><span>“What skills would help me contribute the fastest here?”</span></div>
          <div className={s.qi}><b>Good to ask</b><span>“How does the team learn and grow together?”</span></div>
        </div>
        <div className={s.example}>
          <div className={s.lab}>Pay, location and work hours</div>
          Fine to ask when it decides whether you can take the job, such as the work location or shift
          timings. Ask HR or the recruiter, not the technical panel, and don&apos;t make it your first question.
        </div>
        <Go mode={mode} href="/mock/interview" label="Run a full mock interview" />
      </section>

      {/* Interview day */}
      <section className={s.guide} id="day">
        <div className={s.q}><span className={s.ic}>🗓️</span><h3>The day before, and the day itself</h3><span className={s.sec}>Every interview</span></div>
        <p className={s.why}>Small things that cost people offers, and are easy to get right.</p>
        <div className={s.dd}>
          <div className={`${s.dcard} ${s.do}`}><div className={s.h}>The day before</div><ul><li>Read the job description once more and pick three things you match</li><li>Re-read your own resume, line by line</li><li>Look up what the company makes and one recent thing about it</li><li>Prepare two questions to ask them</li><li>For a video call: test your camera, microphone and internet</li></ul></div>
          <div className={`${s.dcard} ${s.do}`}><div className={s.h}>On the day</div><ul><li>Be ready ten minutes early</li><li>Keep your resume, a pen and water within reach</li><li>Listen to the whole question before you answer</li><li>If you don&apos;t know, say so and explain how you would find out</li><li>Thank them, and ask what the next step is</li></ul></div>
        </div>
      </section>

      {/* Nerves */}
      <section className={s.guide} id="nerves">
        <div className={s.q}><span className={s.ic}>🌱</span><h3>Calming the nerves</h3><span className={s.sec}>Every interview</span></div>
        <p className={s.why}>If you&apos;re nervous, slow down and give yourself a moment before answering.</p>
        <div className={s.steps}>
          <Step n={1}><b>Ask for clarification.</b> <em>Repeat a key detail if you&apos;re unsure what they want.</em></Step>
          <Step n={2}><b>A pause is fine.</b> <em>“let me think for a second” beats rushing.</em></Step>
          <Step n={3}><b>Review one example.</b> <em>Pick a project or achievement you can explain in a minute.</em></Step>
        </div>
        <Go mode={mode} href="/mock/checkpoint" label="Take a Readiness Check" />
      </section>
    </>
  );
}
