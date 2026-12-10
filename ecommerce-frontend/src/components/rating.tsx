import { KeyboardEvent, useRef, useState } from "react";
import { PiStar, PiStarFill, PiStarHalfFill } from "react-icons/pi";
import { ProductRating } from "../types/types";
import { ratingLabel, starKinds } from "../utils/ratings";

const GLYPH = { full: PiStarFill, half: PiStarHalfFill, empty: PiStar };

/** Five decorative stars (hidden from assistive tech; the text next to them carries the meaning). */
export const Stars = ({ value }: { value: number }) => (
  <span className="stars" aria-hidden="true">
    {starKinds(value).map((kind, i) => {
      const Icon = GLYPH[kind];
      return (
        <span key={i} data-star={kind} className={`stars__star stars__star--${kind}`}>
          <Icon />
        </span>
      );
    })}
  </span>
);

/**
 * Compact "stars 4.4 (128)" line. With no ratings it keeps its height but draws nothing, so cards in a
 * row stay the same size and nothing shifts when a first rating arrives.
 */
export const RatingRow = ({ rating, className = "" }: { rating?: ProductRating; className?: string }) => {
  if (!rating || rating.count < 1) return <div className={`rating-row rating-row--empty ${className}`} aria-hidden="true" />;
  return (
    <div className={`rating-row ${className}`}>
      <span role="img" aria-label={ratingLabel(rating)} className="rating-row__inner">
        <Stars value={rating.average} />
        <span className="rating-row__avg">{rating.average.toFixed(1)}</span>
        <span className="rating-row__count">({rating.count})</span>
      </span>
    </div>
  );
};

/**
 * Pick 1 to 5 stars. Radio-group semantics: one tab stop, arrow keys move between stars, and the star in
 * focus (or under the pointer) previews the choice. Choosing (click, Enter or Space) submits at once, so
 * arrows only move focus and never send anything.
 */
export const StarInput = ({
  value,
  onRate,
  disabled = false,
}: {
  value: number | null | undefined;
  onRate: (stars: number) => void;
  disabled?: boolean;
}) => {
  const [cur, setCur] = useState(value || 1);
  const [preview, setPreview] = useState(0);
  const refs = useRef<(HTMLButtonElement | null)[]>([]);
  const shown = preview || value || 0;

  const move = (to: number) => {
    const n = Math.min(5, Math.max(1, to));
    setCur(n);
    refs.current[n - 1]?.focus();
  };
  const onKey = (e: KeyboardEvent, n: number) => {
    const to = { ArrowRight: n + 1, ArrowDown: n + 1, ArrowLeft: n - 1, ArrowUp: n - 1, Home: 1, End: 5 }[e.key];
    if (to === undefined) return;
    e.preventDefault();
    move(to);
  };

  return (
    <div className="star-input" role="radiogroup" aria-label="Your rating" onMouseLeave={() => setPreview(0)}>
      {[1, 2, 3, 4, 5].map((n) => (
        <button
          key={n}
          type="button"
          role="radio"
          ref={(el) => (refs.current[n - 1] = el)}
          aria-checked={value === n}
          aria-label={`${n} ${n === 1 ? "star" : "stars"}`}
          tabIndex={n === cur ? 0 : -1}
          disabled={disabled}
          className={n <= shown ? "is-on" : ""}
          onMouseEnter={() => setPreview(n)}
          onFocus={() => {
            setCur(n);
            setPreview(n);
          }}
          onBlur={() => setPreview(0)}
          onKeyDown={(e) => onKey(e, n)}
          onClick={() => onRate(n)}
        >
          {n <= shown ? <PiStarFill /> : <PiStar />}
        </button>
      ))}
    </div>
  );
};
