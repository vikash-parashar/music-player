"use client";
import { m, useReducedMotion } from "framer-motion";
import { Reveal } from "@/components/ui/reveal";
import { SocialIcon } from "@/components/ui/social-icon";
import { socials } from "@/lib/site";

const blurb: Record<(typeof socials)[number]["id"], string> = {
  youtube: "Shorts and walkthroughs of every Ampli app.",
  instagram: "Daily reels, new features first.",
  facebook: "News, updates and launch days.",
};

/** Follow us: one big tilting card per official Ampli account. */
export function Follow() {
  const reduce = useReducedMotion();
  return (
    <section id="follow" className="wrap section" aria-labelledby="follow-title">
      <Reveal>
        <p className="eyebrow">Ampli Apps on social media</p>
      </Reveal>
      <Reveal>
        <h2 id="follow-title" className="disp section-title">
          Follow
          <br />
          <em>the making.</em>
        </h2>
      </Reveal>
      <div className="follow-grid">
        {socials.map((s, i) => (
          <Reveal key={s.id} delay={i * 0.07}>
            <m.a
              href={s.href}
              target="_blank"
              rel="noopener noreferrer"
              className={`social-card sc-${s.id}`}
              whileHover={reduce ? undefined : { y: -8, rotateX: 6, rotateY: i === 0 ? -6 : i === 2 ? 6 : 0 }}
              whileTap={{ scale: 0.97 }}
              transition={{ type: "spring", stiffness: 260, damping: 20 }}
            >
              <span className="sc-icon">
                <SocialIcon id={s.id} size={28} />
              </span>
              <span className="sc-label">{s.label}</span>
              <b>{s.handle}</b>
              <span className="sc-blurb">{blurb[s.id]}</span>
              <span className="sc-go">Follow →</span>
            </m.a>
          </Reveal>
        ))}
      </div>
    </section>
  );
}
