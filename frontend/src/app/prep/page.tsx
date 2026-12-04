import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/layout/PageHeader";
import { PrepGuides } from "@/components/prep/PrepGuides";

export const metadata = {
  title: "Prep tips",
  description: "Practise common HR, technical, resume, behavioural and project interview questions.",
};

export default function PrepPage() {
  return (
    <AppShell>
      <PageHeader
        eyebrow="Prep tips"
        title="How to answer the questions everyone gets"
        subtitle="Short, honest guides for the questions that trip people up. Each one gives you a structure, a real example, and a button to practise it straight away."
      />
      <PrepGuides mode="app" />
    </AppShell>
  );
}
