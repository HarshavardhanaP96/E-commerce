import { RefObject, useEffect, useState } from "react";

/** Live value of a media query; false where matchMedia is missing (old browsers, jsdom). */
export const useMediaQuery = (query: string) => {
  const [matches, setMatches] = useState(() => !!window.matchMedia?.(query).matches);
  useEffect(() => {
    const mq = window.matchMedia?.(query);
    if (!mq) return;
    const on = () => setMatches(mq.matches);
    on();
    mq.addEventListener("change", on);
    return () => mq.removeEventListener("change", on);
  }, [query]);
  return matches;
};

export const usePrefersReducedMotion = () => useMediaQuery("(prefers-reduced-motion: reduce)");

type Options = {
  count: number;
  index: number;
  onAdvance: (next: number) => void;
  intervalMs?: number;
  /** The shopper's own play/pause choice. */
  enabled?: boolean;
  /** Transient pause: hover, focus, touch. */
  paused?: boolean;
  /** Element whose visibility gates the timer (off-screen means no advancing). */
  target: RefObject<Element>;
};

/**
 * Moves `index` to the next item (looping) every `intervalMs`. The countdown restarts whenever `index`
 * changes, so a manual move gets a full interval. It holds still while paused, while the tab is hidden,
 * while `target` is off screen, and always under prefers-reduced-motion.
 * `running` is whether autoplay is on at all (for the pause button and the live region), not whether
 * it is momentarily held.
 */
export const useAutoAdvance = ({ count, index, onAdvance, intervalMs = 4500, enabled = true, paused = false, target }: Options) => {
  const reduced = usePrefersReducedMotion();
  const [hidden, setHidden] = useState(() => document.hidden);
  const [visible, setVisible] = useState(true);
  const running = enabled && !reduced && count > 1;

  useEffect(() => {
    const on = () => setHidden(document.hidden);
    document.addEventListener("visibilitychange", on);
    return () => document.removeEventListener("visibilitychange", on);
  }, []);

  useEffect(() => {
    const el = target.current;
    if (!el || typeof IntersectionObserver === "undefined") return;
    const io = new IntersectionObserver(([entry]) => setVisible(entry.isIntersecting));
    io.observe(el);
    return () => io.disconnect();
  }, [target]);

  const active = running && !paused && !hidden && visible;
  useEffect(() => {
    if (!active) return;
    const t = setTimeout(() => onAdvance((index + 1) % count), intervalMs);
    return () => clearTimeout(t);
  }, [active, index, count, intervalMs, onAdvance]);

  return { running };
};
