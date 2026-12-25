import { Facebook, Instagram, Youtube } from "lucide-react";
import type { LucideProps } from "lucide-react";

const icons = { youtube: Youtube, instagram: Instagram, facebook: Facebook };

export function SocialIcon({ id, ...props }: { id: keyof typeof icons } & LucideProps) {
  const Icon = icons[id];
  return <Icon aria-hidden {...props} />;
}
