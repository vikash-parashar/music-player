import type { Metadata, Viewport } from "next";
import "./globals.css";
import { Navbar } from "@/components/sections/navbar";
import { Footer } from "@/components/sections/footer";
import { site, socials } from "@/lib/site";
import { MotionProvider } from "@/components/motion-provider";
import { themeScript } from "@/lib/theme-script";

export const metadata: Metadata = {
  metadataBase: new URL(site.url),
  title: { default: `Ampli — MP3 Player, Do Not Die, Joining, Mehfil, Construction Calculator`, template: `%s — ${site.name}` },
  description: site.description,
  applicationName: site.name,
  icons: { icon: "/favicon.png", apple: "/img/apple-touch-icon.png" },
  openGraph: {
    type: "website",
    url: site.url,
    title: "Ampli — Apps made in India, no monthly fees",
    description: site.tagline,
    images: [{ url: "/img/og.png", width: 1200, height: 630, alt: site.name }],
    locale: "en_IN",
  },
  twitter: { card: "summary_large_image", title: "Ampli — Apps made in India, no monthly fees", description: site.tagline, images: ["/img/og.png"] },
  alternates: { canonical: "/" },
};

export const viewport: Viewport = { themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#FFF7ED" },
    { media: "(prefers-color-scheme: dark)", color: "#000000" },
  ], width: "device-width", initialScale: 1 };

const publisher = { "@type": "Organization", name: site.company, url: site.url, email: site.email, sameAs: socials.map((s) => s.href) };
const jsonLd = [
  ["Ampli: Offline Music Player", "MusicApplication", "com.vikash.ampli"],
  ["Do Not Die: Impossible Traps", "GameApplication", "com.ampli.oopsnaut"],
].map(([name, applicationCategory, pkg]) => ({
  "@context": "https://schema.org",
  "@type": "MobileApplication",
  name,
  operatingSystem: "Android",
  applicationCategory,
  offers: { "@type": "Offer", price: "0", priceCurrency: "INR" },
  publisher,
  url: `https://play.google.com/store/apps/details?id=${pkg}`,
}));

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en-IN" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: themeScript }} />
        {/* Google AdSense site verification + auto ads loader (no ad units placed here). */}
        <script async src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-8097353665002950" crossOrigin="anonymous" />
        <link rel="preconnect" href="https://fonts.googleapis.com" />
        <link rel="preconnect" href="https://fonts.gstatic.com" crossOrigin="anonymous" />
        <link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Anton&family=Space+Grotesk:wght@500;600;700&display=swap" />
      </head>
      <body>
        <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[60] focus:rounded-full focus:bg-raised focus:px-4 focus:py-2">
          Skip to content
        </a>
        <MotionProvider>
          <Navbar />
          <main id="main">{children}</main>
          <Footer />
        </MotionProvider>
        <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(jsonLd) }} />
      </body>
    </html>
  );
}
