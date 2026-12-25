import Link from "next/link";
import { Mail } from "lucide-react";
import { BlurFade } from "@/components/ui/blur-fade";
import { SocialIcon } from "@/components/ui/social-icon";
import { PlayButton } from "@/components/ui/play-button";
import { footerLinks, site, socials } from "@/lib/site";

export function Footer() {
  return (
    <footer className="border-t border-line">
      <div className="container py-20">
        <BlurFade className="text-center">
          <p className="eyebrow">A product by Ampli</p>
          <p className="disp big-ampli" aria-hidden="true">Ampli</p>
          <h2 className="mx-auto max-w-xl text-2xl font-bold tracking-tight sm:text-3xl">Get Ampli on Google Play.</h2>
          <div className="mt-8 flex flex-wrap justify-center gap-3">
            <PlayButton pkg="com.vikash.ampli" name="Ampli MP3 Player" live kicker="MP3 Player · get it on" />
            <PlayButton pkg="com.ampli.oopsnaut" name="Do Not Die" live kicker="Do Not Die · get it on" />
          </div>
          <ul className="foot-social" aria-label="Ampli on social media">
            {socials.map((s) => (
              <li key={s.id}>
                <a href={s.href} target="_blank" rel="noopener noreferrer" aria-label={`Ampli on ${s.label} (${s.handle})`}>
                  <SocialIcon id={s.id} size={20} />
                </a>
              </li>
            ))}
          </ul>
        </BlurFade>
      </div>
      <div className="container flex flex-col gap-6 border-t border-line py-10 text-sm text-ink-faint md:flex-row md:items-center md:justify-between">
        <div className="flex items-center gap-2.5">
          <img src="/img/icon-192.png" alt="" width={28} height={28} className="rounded-lg" />
          <span>© 2026 {site.company}, India</span>
        </div>
        <ul className="flex flex-wrap gap-x-6 gap-y-2">
          {footerLinks.map((n) => (
            <li key={n.href}>
              <Link href={n.href} className="hover:text-ink">
                {n.label}
              </Link>
            </li>
          ))}
          {socials.map((s) => (
            <li key={s.id}>
              <a href={s.href} target="_blank" rel="noopener noreferrer" className="hover:text-ink">
                {s.label}
              </a>
            </li>
          ))}
          <li>
            <a href={`mailto:${site.email}`} className="inline-flex items-center gap-1.5 hover:text-ink">
              <Mail size={14} /> {site.email}
            </a>
          </li>
        </ul>
      </div>
    </footer>
  );
}
