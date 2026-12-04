import { MockSetup } from "@/components/mock/MockSetup";
import type { InterviewType } from "@/lib/api";

const TYPES: InterviewType[] = ["HR", "TECHNICAL", "BEHAVIORAL", "PROJECT"];

// ?type=HR (from a Prep tips guide) opens the setup with that round already chosen.
export default async function PracticeSetupPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const wanted = (await searchParams).type;
  const initialType = TYPES.find((t) => t === wanted);
  return <MockSetup scoringMode="PRACTICE" initialType={initialType} />;
}
