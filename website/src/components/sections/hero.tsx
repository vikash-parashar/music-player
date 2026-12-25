"use client";
import { m, useMotionValue, useReducedMotion, useScroll, useSpring, useTransform } from "framer-motion";
import { Reveal } from "@/components/ui/reveal";
import { useNight } from "@/components/theme";
import { PlayButton } from "@/components/ui/play-button";
import { SocialIcon } from "@/components/ui/social-icon";
import { socials } from "@/lib/site";

/** Hero. The phone fan tilts toward the pointer; at night the headline zooms toward the viewer as you scroll. */
export function Hero() {
  const night = useNight();
  const reduce = useReducedMotion();
  const { scrollY } = useScroll();
  const zoom = !reduce && night;
  const progress = (y: number) => Math.min(1, y / ((typeof window === "undefined" ? 800 : window.innerHeight) * 0.8));
  const scale = useTransform(scrollY, (y) => (zoom ? 1 + progress(y) ** 2 * 6 : 1));
  const opacity = useTransform(scrollY, (y) => (zoom ? Math.max(0, 1 - progress(y) * 1.3) : 1));

  const px = useMotionValue(0);
  const py = useMotionValue(0);
  const rotateY = useSpring(useTransform(px, [-1, 1], [-10, 10]), { stiffness: 120, damping: 18 });
  const rotateX = useSpring(useTransform(py, [-1, 1], [8, -8]), { stiffness: 120, damping: 18 });

  return (
    <section className="wrap hero" aria-labelledby="hero-title">
      <div>
        <Reveal>
          <p className="eyebrow">A product by Ampli · Made in India</p>
        </Reveal>
        <Reveal delay={0.05}>
          <m.h1 id="hero-title" className="disp hero-title" style={{ scale, opacity, transformOrigin: "20% 50%" }}>
            Five apps.
            <br />
            <em>Zero rent.</em>
          </m.h1>
        </Reveal>
        <Reveal delay={0.1}>
          <p className="hero-sub">
            A music player with no monthly fee and a trap game that lies to you are live on Google Play. A govt-job tracker, an Indian card table and a construction calculator are in testing.
          </p>
        </Reveal>
        <Reveal delay={0.15} className="ctas">
          <PlayButton pkg="com.vikash.ampli" name="Ampli MP3 Player" live />
          <a className="pill" href="#apps">
            See all 5 apps →
          </a>
        </Reveal>
        <Reveal delay={0.2} className="hero-social">
          {socials.map((s) => (
            <a key={s.id} href={s.href} target="_blank" rel="noopener noreferrer" aria-label={`Ampli on ${s.label} (${s.handle})`}>
              <SocialIcon id={s.id} size={18} />
              <span>{s.handle}</span>
            </a>
          ))}
        </Reveal>
      </div>
      <Reveal className="fan-stage" delay={0.1}>
        <m.div
          className="fan"
          style={reduce ? undefined : { rotateX, rotateY }}
          onPointerMove={(e) => {
            const r = e.currentTarget.getBoundingClientRect();
            px.set(((e.clientX - r.left) / r.width) * 2 - 1);
            py.set(((e.clientY - r.top) / r.height) * 2 - 1);
          }}
          onPointerLeave={() => {
            px.set(0);
            py.set(0);
          }}
        >
          <div className="ph p1 bob">
            <img src="/img/apps/joining-0.webp" alt="Joining: which recruitment is right for you" width={720} height={1280} />
          </div>
          <div className="ph p2 bob">
            <img src="/img/apps/mp3-3.webp" alt="Ampli MP3 Player: your music, no monthly fee" width={720} height={1280} />
          </div>
          <div className="ph p3 bob">
            <img src="/img/apps/calc-1.webp" alt="Ampli Construction Calculator: stairs with a drawing" width={720} height={1280} />
          </div>
          <div className="car-screen bob">
            <img src="/img/apps/dnd-7.webp" alt="Do Not Die: 1000 levels, 10 bosses" width={1280} height={720} />
          </div>
        </m.div>
      </Reveal>
    </section>
  );
}
