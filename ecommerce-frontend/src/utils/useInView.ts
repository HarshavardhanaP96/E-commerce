import { RefObject, useEffect, useState } from "react";

/** True once `ref` has scrolled into view (and stays true). Without IntersectionObserver it is true at once. */
export const useInView = (ref: RefObject<Element>) => {
  const [seen, setSeen] = useState(typeof IntersectionObserver === "undefined");
  useEffect(() => {
    const el = ref.current;
    if (seen || !el) return;
    const io = new IntersectionObserver(([e]) => e.isIntersecting && setSeen(true), { threshold: 0.2 });
    io.observe(el);
    return () => io.disconnect();
  }, [ref, seen]);
  return seen;
};
