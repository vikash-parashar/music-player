export const site = {
  name: "Ampli",
  url: "https://ampliapps.in",
  email: "support@ampliapps.in",
  tagline: "Apps you buy once. No monthly fees. Made in India.",
  description:
    "Ampli makes Android apps: Ampli MP3 Player and the game Do Not Die are live on Google Play; Joining, Mehfil and Ampli Construction Calculator are in testing. Made in India.",
  company: "Ampli Studio",
};

/** Official Ampli social accounts. Every page and every video description links all of them. */
export const socials = [
  { id: "youtube", label: "YouTube", handle: "@ampliappsofficial", href: "https://www.youtube.com/@ampliappsofficial" },
  { id: "instagram", label: "Instagram", handle: "@ampli.apps", href: "https://www.instagram.com/ampli.apps/" },
  { id: "facebook", label: "Facebook", handle: "Ampli Apps", href: "https://www.facebook.com/profile.php?id=61597675455327" },
] as const;

/** For apps still in testing: people ask to be emailed when the app opens to everyone on Google Play. */
export const notifyHref = (app: string) =>
  `mailto:${site.email}?subject=${encodeURIComponent(`Notify me: ${app} on Google Play`)}&body=${encodeURIComponent(
    `Please email me when ${app} is open to everyone on Google Play.`,
  )}`;

export const feedbackHref = `mailto:${site.email}?subject=${encodeURIComponent("Feedback for Ampli")}`;

export const shareText =
  "Ampli: apps made in India. Ampli MP3 Player (no monthly fee) and the game Do Not Die are on Google Play. https://ampliapps.in";

export const nav = [
  { href: "/#apps", label: "Apps" },
  { href: "/#music", label: "MP3 Player" },
  { href: "/#donotdie", label: "Do Not Die" },
  { href: "/#pricing", label: "Status" },
  { href: "/#follow", label: "Follow" },
  { href: "/#faq", label: "FAQ" },
];

export const footerLinks = [
  { href: "/privacy/", label: "Privacy (MP3 Player)" },
  { href: "/privacy/oopsnaut/", label: "Privacy (Do Not Die)" },
  { href: "/privacy/mehfil/", label: "Privacy (Mehfil)" },
  { href: "/privacy/construction-calc/", label: "Privacy (Construction Calculator)" },
];

/** When the app list was last checked against Play Console; update with every status change. */
export const statusUpdated = "25 December 2026";

export const faqs = [
  {
    q: "Which Ampli apps are on Google Play?",
    a: "Ampli MP3 Player and the game Do Not Die: Impossible Traps are live on Google Play for everyone. Joining, Mehfil and Ampli Construction Calculator are in testing on Google Play; tap “Notify me” and we will email you the day each one opens to everyone.",
  },
  {
    q: "Is there a monthly fee for any Ampli app?",
    a: "No. Every Ampli app is free to use. Where there is a Pro upgrade, you pay for it once and keep it for life.",
  },
  {
    q: "What does Ampli MP3 Player Pro add?",
    a: "No ads, all Now Playing styles and themes, the 10-band equalizer with bass boost and 3D surround, Hi-Res output and more. ₹299 once, and every new user gets 14 days of Pro free. There is also a ₹599 Pro + Supporter plan.",
  },
  {
    q: "Can I download songs from YouTube with Ampli?",
    a: "No. Ampli respects artists and copyright. The MP3 Player plays music you already have on your phone.",
  },
  {
    q: "What does the MP3 Player send over the internet?",
    a: "Your songs never leave your phone. The internet is used for audiobooks and podcasts, ads in the free version, Google Play purchases, song recognition (only when you tap it), and Help & feedback (only when you send a message). The app also sends a random app ID with installs, purchases and simple usage counts, which you can turn off. The privacy page has the full list.",
  },
  {
    q: "Does Mehfil use real money?",
    a: "No. Mehfil is free to play, and its coins are only for fun. They never cash out.",
  },
  {
    q: "Where can I follow Ampli?",
    a: "On YouTube (@ampliappsofficial), Instagram (@ampli.apps) and our Facebook Page “Ampli Apps”. New videos of every app go up there first.",
  },
  {
    q: "How can I help Ampli grow?",
    a: "Install the apps, rate them honestly on Google Play, send us feedback, follow us on YouTube, Instagram and Facebook, and share Ampli with friends and family.",
  },
];
