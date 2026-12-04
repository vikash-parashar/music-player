import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import path from "node:path";

export const metadata: Metadata = {
  title: "Bruh Planet Privacy Policy",
  description: "Privacy policy for the Bruh Planet game (formerly Oopsnaut).",
  alternates: { canonical: "/privacy/oopsnaut/" },
};

// Bruh Planet (formerly Oopsnaut) privacy policy (com.ampli.oopsnaut), covering AdMob, UMP and Firebase Analytics.
const html = readFileSync(path.join(process.cwd(), "src/content/privacy-oopsnaut.html"), "utf8");

export default function BruhPlanetPrivacy() {
  return (
    <article className="container max-w-3xl py-16">
      <div className="prose-ampli" dangerouslySetInnerHTML={{ __html: html }} />
    </article>
  );
}
