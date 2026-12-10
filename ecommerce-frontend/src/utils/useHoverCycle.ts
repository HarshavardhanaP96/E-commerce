import { useEffect, useState } from "react";
import { useMediaQuery, usePrefersReducedMotion } from "./useAutoAdvance";

/**
 * Index that steps through `count` items every `intervalMs` while the pointer is over the element, and
 * snaps back to 0 on leave. Only for a mouse-like pointer: touch and reduced-motion users never see it cycle.
 */
export const useHoverCycle = (count: number, intervalMs = 1200) => {
  const fine = useMediaQuery("(hover: hover) and (pointer: fine)");
  const reduced = usePrefersReducedMotion();
  const [hover, setHover] = useState(false);
  const [index, setIndex] = useState(0);
  const hovering = fine && !reduced && count > 1 && hover;

  useEffect(() => {
    if (!hovering) return setIndex(0);
    const t = setInterval(() => setIndex((i) => (i + 1) % count), intervalMs);
    return () => clearInterval(t);
  }, [hovering, count, intervalMs]);

  return {
    index,
    hovering,
    handlers: { onMouseEnter: () => setHover(true), onMouseLeave: () => setHover(false) },
  };
};
