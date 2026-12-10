import { FocusEvent, KeyboardEvent, TouchEvent, useCallback, useEffect, useRef, useState } from "react";
import { PiCaretLeft, PiCaretRight, PiPause, PiPlay } from "react-icons/pi";
import { imageAt, responsiveImage } from "../utils/features";
import { useAutoAdvance } from "../utils/useAutoAdvance";

const INTERVAL_MS = 4500;
const FADE_MS = 600;
const SWIPE_PX = 40;
const MAIN_SIZES = "(min-width: 801px) 50vw, 100vw";

/**
 * Product pictures as a carousel: crossfading autoplay that holds still whenever the shopper is engaging
 * (hover, focus, touch), is hidden or off screen, plus buttons, thumbnails, arrow keys and swipe.
 * The pause button is always there while autoplay is on (WCAG 2.2.2).
 */
const ProductGallery = ({ images, name }: { images: string[]; name: string }) => {
  const root = useRef<HTMLElement>(null);
  const thumbs = useRef<HTMLUListElement>(null);
  const [index, setIndex] = useState(0);
  const [leaving, setLeaving] = useState<number | null>(null);
  const [playing, setPlaying] = useState(true);
  const [hover, setHover] = useState(false);
  const [focus, setFocus] = useState(false);
  const [touch, setTouch] = useState(false);
  const swipeFrom = useRef<number | null>(null);
  const shown = useRef(0);

  const count = images.length;
  const sameSet = images.join("|");
  const current = Math.min(index, Math.max(0, count - 1));

  // A different option (colour) brings a different set: start from its first picture.
  useEffect(() => setIndex(0), [sameSet]);

  // Keep the outgoing slide around just long enough to fade out.
  useEffect(() => {
    if (shown.current === current) return;
    setLeaving(shown.current);
    shown.current = current;
    const t = setTimeout(() => setLeaving(null), FADE_MS);
    return () => clearTimeout(t);
  }, [current]);

  // Bring the active thumbnail into view in a strip that scrolls (up to 10 pictures).
  useEffect(() => {
    const el = thumbs.current?.children[current] as HTMLElement | undefined;
    if (!el || !thumbs.current) return;
    const box = thumbs.current;
    box.scrollTo?.({ left: el.offsetLeft - (box.clientWidth - el.clientWidth) / 2, behavior: "smooth" });
  }, [current]);

  const go = useCallback((to: number) => setIndex(((to % count) + count) % count), [count]);
  const { running } = useAutoAdvance({
    count,
    index: current,
    onAdvance: go,
    intervalMs: INTERVAL_MS,
    enabled: playing,
    paused: hover || focus || touch,
    target: root,
  });

  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === "ArrowRight") go(current + 1);
    else if (e.key === "ArrowLeft") go(current - 1);
    else return;
    e.preventDefault();
  };
  const onTouchStart = (e: TouchEvent) => {
    setTouch(true);
    swipeFrom.current = e.touches[0]?.clientX ?? null;
  };
  const onTouchEnd = (e: TouchEvent) => {
    setTouch(false);
    const from = swipeFrom.current;
    swipeFrom.current = null;
    const dx = from === null ? 0 : (e.changedTouches[0]?.clientX ?? from) - from;
    if (Math.abs(dx) >= SWIPE_PX) go(current + (dx < 0 ? 1 : -1));
  };
  const onBlur = (e: FocusEvent) => {
    if (!e.currentTarget.contains(e.relatedTarget as Node | null)) setFocus(false);
  };

  const slide = (i: number, isLeaving = false) => (
    <figure
      key={i}
      className={`gallery__slide${isLeaving ? " is-leaving" : ""}`}
      role="group"
      aria-roledescription="slide"
      aria-label={`${i + 1} of ${count}`}
      aria-hidden={isLeaving || undefined}
    >
      <img className="gallery__backdrop" src={imageAt(images[i], 480)} alt="" aria-hidden />
      <img
        {...responsiveImage(images[i], MAIN_SIZES)}
        alt={isLeaving ? "" : name}
        loading="eager"
        decoding="async"
        // React 18 does not know the camel-case prop yet; the lowercase attribute reaches the DOM as is.
        {...(i === 0 ? { fetchpriority: "high" } : {})}
      />
    </figure>
  );

  return (
    <section
      ref={root}
      className="gallery"
      aria-label="Product images"
      aria-roledescription="carousel"
      onMouseEnter={() => setHover(true)}
      onMouseLeave={() => setHover(false)}
      onFocus={() => setFocus(true)}
      onBlur={onBlur}
    >
      <div
        className="gallery__stage"
        tabIndex={count > 1 ? 0 : undefined}
        onKeyDown={count > 1 ? onKeyDown : undefined}
        onTouchStart={count > 1 ? onTouchStart : undefined}
        onTouchEnd={count > 1 ? onTouchEnd : undefined}
        onTouchCancel={() => setTouch(false)}
      >
        {/* Polite announcements only when nothing is advancing on its own: otherwise every fade would talk. */}
        <div className="gallery__main" aria-live={running ? "off" : "polite"} aria-atomic="false">
          {count > 0 && leaving !== null && leaving !== current && leaving < count && slide(leaving, true)}
          {count > 0 && slide(current)}
        </div>

        {count > 1 && (
          <>
            <button type="button" className="gallery__nav gallery__nav--prev" onClick={() => go(current - 1)} aria-label="Previous image">
              <PiCaretLeft />
            </button>
            <button type="button" className="gallery__nav gallery__nav--next" onClick={() => go(current + 1)} aria-label="Next image">
              <PiCaretRight />
            </button>
            {(running || !playing) && (
              <button
                type="button"
                className="gallery__toggle"
                onClick={() => setPlaying((p) => !p)}
                aria-label={playing ? "Pause slideshow" : "Play slideshow"}
              >
                {playing ? <PiPause /> : <PiPlay />}
              </button>
            )}
          </>
        )}
      </div>

      {count > 1 && (
        <ul className="gallery__thumbs" ref={thumbs}>
          {images.map((src, i) => (
            <li key={src}>
              <button
                type="button"
                className={i === current ? "is-active" : ""}
                onClick={() => go(i)}
                aria-label={`Show image ${i + 1}`}
                aria-current={i === current}
              >
                <img src={imageAt(src, 480)} alt="" loading="lazy" decoding="async" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
};

export default ProductGallery;
