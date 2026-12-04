import type { Metadata } from "next";
import { Plus_Jakarta_Sans } from "next/font/google";
import "./globals.css";
import { ServerWakeNotice } from "@/components/ui/ServerWakeNotice";

const jakarta = Plus_Jakarta_Sans({
  variable: "--font-jakarta",
  subsets: ["latin"],
  display: "swap",
});

const DESC =
  "Free AI mock interviews for students and freshers. Practise questions on your resume, DBMS, OS and CN, or your own notes, and track your interview readiness.";

export const metadata: Metadata = {
  metadataBase: new URL("https://acely.in"),
  title: {
    default: "Acely – AI Mock Interviews, Resume & Subject Practice for Students & Freshers",
    template: "%s · Acely",
  },
  description: DESC,
  applicationName: "Acely",
  keywords: [
    "AI mock interview",
    "mock interview for freshers",
    "interview practice for students",
    "resume based interview questions",
    "DBMS interview questions practice",
    "operating system interview questions",
    "computer networks interview questions",
    "OOP interview questions",
    "technical interview practice",
    "HR interview questions",
    "behavioral interview practice",
    "free interview preparation",
  ],
  alternates: { canonical: "/" },
  openGraph: {
    type: "website",
    url: "https://acely.in",
    siteName: "Acely",
    title: "Acely – AI Mock Interviews, Resume & Subject Practice for Students & Freshers",
    description: DESC,
  },
  twitter: {
    card: "summary_large_image",
    title: "Acely – AI Mock Interviews, Resume & Subject Practice for Students & Freshers",
    description: DESC,
  },
};

// Structured data — tells Google who runs the site, what the site is called, and that the product is
// a free web app with these features. "alternateName" helps separate this Acely from same-name sites.
const JSON_LD = {
  "@context": "https://schema.org",
  "@graph": [
    {
      "@type": "Organization",
      "@id": "https://acely.in/#org",
      name: "Acely",
      url: "https://acely.in",
      logo: "https://acely.in/logo.svg",
    },
    {
      "@type": "WebSite",
      "@id": "https://acely.in/#site",
      name: "Acely",
      alternateName: ["Acely Mock Interviews", "Acely AI Interview Practice", "acely.in"],
      url: "https://acely.in",
      publisher: { "@id": "https://acely.in/#org" },
    },
    {
      "@type": "SoftwareApplication",
      name: "Acely",
      applicationCategory: "EducationalApplication",
      operatingSystem: "Web",
      url: "https://acely.in",
      description: DESC,
      offers: { "@type": "Offer", price: "0", priceCurrency: "INR" },
      featureList: [
        "AI mock interviews by text or voice",
        "Concept practice for DBMS, Operating Systems, Computer Networks, OOP, DSA and SQL",
        "Questions from your own notes",
        "Exam-style practice with 2, 5 and 10 mark questions",
        "Interview questions from your own resume",
        "Feedback with evidence on your answers",
        "A prep plan for an upcoming interview, from the job description and your resume",
        "Standardized readiness score",
      ],
      publisher: { "@id": "https://acely.in/#org" },
    },
  ],
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en" className={`${jakarta.variable} antialiased`} suppressHydrationWarning>
      <body>
        <script
          type="application/ld+json"
          dangerouslySetInnerHTML={{ __html: JSON.stringify(JSON_LD) }}
        />
        <script
          dangerouslySetInnerHTML={{
            __html:
              "try{var t=sessionStorage.getItem('ppl_theme');if(t)document.documentElement.dataset.theme=t;}catch(e){}",
          }}
        />
        {children}
        <ServerWakeNotice />
      </body>
    </html>
  );
}
