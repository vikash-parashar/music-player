import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import path from "node:path";

export const metadata: Metadata = {
  title: "Mehfil Privacy Policy",
  description: "Privacy policy for the Mehfil card game app.",
  alternates: { canonical: "/privacy/mehfil/" },
};

// Mehfil (app.mehfil.taash) privacy policy; source kept in /mnt/project-files/taash/play/site/privacy-mehfil.html.
const html = readFileSync(path.join(process.cwd(), "src/content/privacy-mehfil.html"), "utf8");

export default function MehfilPrivacy() {
  return (
    <article className="container max-w-3xl py-16">
      <div className="prose-ampli" dangerouslySetInnerHTML={{ __html: html }} />
    </article>
  );
}
