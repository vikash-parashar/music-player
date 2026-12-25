import { notifyHref } from "@/lib/site";
import { playUrl } from "@/lib/showcase";

/** Live apps link to their Google Play page; apps in testing ask to be emailed when they open to everyone. */
export function PlayButton({ pkg, name, live, small, kicker }: { pkg: string; name: string; live: boolean; small?: boolean; kicker?: string }) {
  if (live)
    return (
      <a className={`gplay${small ? " sm" : ""}`} href={playUrl(pkg)} target="_blank" rel="noopener noreferrer" aria-label={`Get ${name} on Google Play`}>
        <svg viewBox="0 0 24 24" width={small ? 16 : 22} height={small ? 16 : 22} aria-hidden>
          <path fill="#34A853" d="M3.6 2.2 13.4 12l-9.8 9.8c-.4-.2-.6-.6-.6-1.1V3.3c0-.5.2-.9.6-1.1Z" />
          <path fill="#FBBC04" d="m16.8 8.6-3.4 3.4 3.4 3.4 3.9-2.2c.8-.5.8-1.7 0-2.2l-3.9-2.4Z" />
          <path fill="#4285F4" d="M13.4 12 3.6 21.8c.3.2.8.2 1.2 0l12-6.4-3.4-3.4Z" />
          <path fill="#EA4335" d="M3.6 2.2c.4-.2.9-.2 1.2 0l12 6.4-3.4 3.4-9.8-9.8Z" />
        </svg>
        <span>
          {!small && <small>{kicker ?? "Get it on"}</small>}
          Google Play
        </span>
      </a>
    );
  return (
    <a className={`gplay soon${small ? " sm" : ""}`} href={notifyHref(name)}>
      <span>
        {!small && <small>In testing on Google Play</small>}
        Notify me at launch
      </span>
    </a>
  );
}
