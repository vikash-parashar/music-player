import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import path from "node:path";

export const metadata: Metadata = {
  title: "Ampli Construction Calculator Privacy Policy",
  description: "Privacy policy for the Ampli Construction Calculator Android app.",
  alternates: { canonical: "/privacy/construction-calc/" },
};

// Ampli Construction Calculator privacy policy (com.ampli.constructioncalc): collects nothing.
const html = readFileSync(path.join(process.cwd(), "src/content/privacy-construction-calc.html"), "utf8");

export default function ConstructionCalcPrivacy() {
  return (
    <article className="container max-w-3xl py-16">
      <div className="prose-ampli" dangerouslySetInnerHTML={{ __html: html }} />
    </article>
  );
}
