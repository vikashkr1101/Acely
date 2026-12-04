import type { MetadataRoute } from "next";
import { BANK } from "@/lib/questionBank";

export default function sitemap(): MetadataRoute.Sitemap {
  const base = "https://acely.in";
  return [
    { url: `${base}/`, changeFrequency: "weekly", priority: 1 },
    { url: `${base}/interview-tips`, changeFrequency: "monthly", priority: 0.8 },
    { url: `${base}/interview-questions`, changeFrequency: "monthly", priority: 0.9 },
    ...BANK.map((b) => ({ url: `${base}/interview-questions/${b.slug}`, changeFrequency: "monthly" as const, priority: 0.8 })),
    { url: `${base}/demo`, changeFrequency: "monthly", priority: 0.7 },
    { url: `${base}/about`, changeFrequency: "monthly", priority: 0.7 },
    { url: `${base}/signup`, changeFrequency: "yearly", priority: 0.5 },
    { url: `${base}/login`, changeFrequency: "yearly", priority: 0.3 },
  ];
}
