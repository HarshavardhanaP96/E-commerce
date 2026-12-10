import { ProductRating } from "../types/types";

export type StarKind = "full" | "half" | "empty";

/** The five star glyphs for an average, to the nearest half star (4.4 shows 4 and a half). */
export const starKinds = (value: number): StarKind[] => {
  const v = Math.round(Math.min(5, Math.max(0, value || 0)) * 2) / 2;
  return [1, 2, 3, 4, 5].map((i) => (v >= i ? "full" : v >= i - 0.5 ? "half" : "empty"));
};

export const ratingLabel = ({ average, count }: ProductRating) =>
  `Rated ${average.toFixed(1)} out of 5 from ${count} ${count === 1 ? "rating" : "ratings"}`;

/**
 * The rating after the shopper picks `stars`, for an optimistic update. Needs the per-star counts
 * (details response); without them the rating is returned unchanged and the server's answer fills it in.
 */
export const applyRating = (rating: ProductRating, previous: number | null | undefined, stars: number): ProductRating => {
  if (!rating.stars || rating.stars.length !== 5) return rating;
  const counts = [...rating.stars];
  if (previous) counts[previous - 1] -= 1;
  counts[stars - 1] += 1;
  const count = counts.reduce((a, b) => a + b, 0);
  const sum = counts.reduce((a, c, i) => a + c * (i + 1), 0);
  return { average: count ? Math.round((sum / count) * 10) / 10 : 0, count, stars: counts };
};
