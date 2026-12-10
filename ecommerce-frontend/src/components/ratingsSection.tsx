import { FormEvent, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { useSelector } from "react-redux";
import toast from "react-hot-toast";
import { PiStarFill } from "react-icons/pi";
import { errorMessage } from "../redux/api/baseQuery";
import { useProductReviewsQuery, useRateProductMutation } from "../redux/api/productAPI";
import { RootState } from "../redux/store";
import { Product, ProductRating, Review } from "../types/types";
import { formatDate } from "../utils/features";
import { ratingLabel } from "../utils/ratings";
import { useInView } from "../utils/useInView";
import { usePrefersReducedMotion } from "../utils/useAutoAdvance";
import { Stars, StarInput } from "./rating";

/** Stars, average and count next to the price; a click takes the shopper to the ratings section. */
export const RatingSummary = ({ rating, onOpen }: { rating?: ProductRating; onOpen?: () => void }) => {
  const reduced = usePrefersReducedMotion();
  if (!rating || rating.count < 1) {
    return <p className="rating-summary rating-summary--none">No ratings yet</p>;
  }
  const open = () => {
    onOpen?.();
    // Next frame: onOpen may have just un-hidden the section, and a hidden element cannot be scrolled to.
    requestAnimationFrame(() => {
      const el = document.getElementById("ratings");
      el?.scrollIntoView?.({ behavior: reduced ? "auto" : "smooth", block: "start" });
      el?.querySelector<HTMLElement>("h2")?.focus({ preventScroll: true });
    });
  };
  return (
    <button type="button" className="rating-summary" onClick={open} aria-label={`${ratingLabel(rating)}. Go to ratings`}>
      <Stars value={rating.average} />
      <strong>{rating.average.toFixed(1)}</strong>
      <span className="rating-summary__link">{rating.count} {rating.count === 1 ? "rating" : "ratings"}</span>
    </button>
  );
};

/** The 5 to 1 bars; they grow to their width the first time the section scrolls into view. */
const Histogram = ({ counts, total }: { counts: number[]; total: number }) => {
  const ref = useRef<HTMLUListElement>(null);
  const seen = useInView(ref);
  return (
    <ul className="histogram" ref={ref} aria-label="Ratings by star">
      {[5, 4, 3, 2, 1].map((star) => {
        const n = counts[star - 1] ?? 0;
        return (
          <li key={star}>
            <span className="histogram__label">
              {star} <PiStarFill aria-hidden />
            </span>
            <span className="histogram__bar" aria-hidden>
              <i style={{ width: seen && total ? `${(n / total) * 100}%` : 0 }} />
            </span>
            <span className="histogram__n">{n}</span>
          </li>
        );
      })}
    </ul>
  );
};

const TITLE_MAX = 100;
const BODY_MAX = 2000;

type Mine = { title: string | null; body: string | null } | null;

/** Optional written review for a buyer; the stars come from the star input above it. */
const ReviewForm = ({ product, mine }: { product: Product; mine: Mine }) => {
  const [rate, { isLoading }] = useRateProductMutation();
  const [title, setTitle] = useState(mine?.title ?? "");
  const [body, setBody] = useState(mine?.body ?? "");

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!product.myRating) return void toast.error("Choose a star rating first");
    try {
      await rate({ productId: product._id, stars: product.myRating, title, body }).unwrap();
      toast.success("Thanks for your review");
    } catch (err) {
      toast.error(errorMessage(err, "Couldn't save your review, please try again"));
    }
  };

  return (
    <form className="review-form" onSubmit={submit}>
      <h3>{mine?.title || mine?.body ? "Edit your review" : "Write a review (optional)"}</h3>
      <label>
        Title
        <input name="title" value={title} maxLength={TITLE_MAX} onChange={(e) => setTitle(e.target.value)} />
        <small>{title.length}/{TITLE_MAX}</small>
      </label>
      <label>
        Review
        <textarea name="body" rows={5} value={body} maxLength={BODY_MAX} onChange={(e) => setBody(e.target.value)} />
        <small>{body.length}/{BODY_MAX}</small>
      </label>
      <button type="submit" className="btn btn--primary" disabled={isLoading}>
        Save review
      </button>
    </form>
  );
};

const ReviewItem = ({ review }: { review: Review }) => (
  <li className="reviews__item">
    <div className="reviews__head">
      <Stars value={review.stars} />
      <span className="sr-only">Rated {review.stars} out of 5</span>
      {review.title && <h4>{review.title}</h4>}
    </div>
    {review.body && <p className="reviews__body">{review.body}</p>}
    <p className="reviews__meta">
      {review.author} · <span className="reviews__verified">Verified buyer</span> ·{" "}
      <time dateTime={review.updatedAt}>{formatDate(review.updatedAt)}</time>
    </p>
  </li>
);

/** Pages after the first; each page is its own cached query, so "Show more" only fetches the next one. */
const MoreReviews = ({ id, page }: { id: string; page: number }) => {
  const { data, isLoading, isError, refetch } = useProductReviewsQuery({ id, page });
  if (isLoading) return <p className="reviews__state">Loading reviews…</p>;
  if (isError || !data) return <ReviewsError retry={refetch} />;
  return (
    <>
      {data.reviews.map((r) => (
        <ReviewItem key={r.id} review={r} />
      ))}
    </>
  );
};

const ReviewsError = ({ retry }: { retry: () => void }) => (
  <p className="reviews__state" role="alert">
    Couldn't load reviews.{" "}
    <button type="button" className="btn" onClick={retry}>
      Try again
    </button>
  </p>
);

/** `active` false (a hidden tab) holds back the reviews request until the shopper opens it. */
export const RatingsSection = ({ product, active = true }: { product: Product; active?: boolean }) => {
  const user = useSelector((s: RootState) => s.userReducer.user);
  const [rate, { isLoading }] = useRateProductMutation();
  const rating = product.rating;
  const total = rating?.count ?? 0;
  const [pages, setPages] = useState(1);
  const { data, isLoading: loadingReviews, isError, refetch } = useProductReviewsQuery(
    { id: product._id, page: 1 },
    { skip: !active },
  );

  const submit = async (stars: number) => {
    try {
      await rate({ productId: product._id, stars }).unwrap();
      toast.success("Thanks for rating");
    } catch (err) {
      toast.error(errorMessage(err, "Couldn't save your rating, please try again"));
    }
  };

  return (
    <section className="ratings" id="ratings" aria-labelledby="ratings-title">
      <h2 id="ratings-title" tabIndex={-1}>
        Ratings
      </h2>
      <div className="ratings__grid">
        <div>
          {rating && total > 0 ? (
            <>
              <div className="ratings__score">
                <strong>{rating.average.toFixed(1)}</strong>
                <div>
                  <Stars value={rating.average} />
                  <small>
                    {total} {total === 1 ? "rating" : "ratings"}
                  </small>
                </div>
              </div>
              <Histogram counts={rating.stars ?? []} total={total} />
            </>
          ) : (
            <p className="ratings__none">No ratings yet.</p>
          )}
        </div>

        <div className="ratings__rate">
          <h3>{product.myRating ? "Change your rating" : "Rate this product"}</h3>
          {!user ? (
            <p>
              <Link to="/login">Sign in to rate</Link>
            </p>
          ) : product.canRate ? (
            <>
              <StarInput value={product.myRating} onRate={submit} disabled={isLoading} />
              {product.myRating ? (
                <p aria-live="polite">
                  Your rating: {product.myRating} {product.myRating === 1 ? "star" : "stars"}
                </p>
              ) : (
                <p>Tap a star to rate.</p>
              )}
            </>
          ) : (
            <p>Only customers who bought this product can rate it.</p>
          )}
          {user && product.canRate && (
            <ReviewForm key={`${data?.mine?.title}|${data?.mine?.body}`} product={product} mine={data?.mine ?? null} />
          )}
        </div>
      </div>

      <div className="reviews" aria-labelledby="reviews-title">
        <h3 id="reviews-title">Reviews{data && data.total > 0 ? ` (${data.total})` : ""}</h3>
        {loadingReviews ? (
          <p className="reviews__state">Loading reviews…</p>
        ) : isError || !data ? (
          <ReviewsError retry={refetch} />
        ) : data.reviews.length === 0 ? (
          <p className="reviews__state">No written reviews yet.</p>
        ) : (
          <>
            <ul className="reviews__list">
              {data.reviews.map((r) => (
                <ReviewItem key={r.id} review={r} />
              ))}
              {Array.from({ length: pages - 1 }, (_, i) => (
                <MoreReviews key={i + 2} id={product._id} page={i + 2} />
              ))}
            </ul>
            {pages < data.totalPages && (
              <button type="button" className="btn" onClick={() => setPages(pages + 1)}>
                Show more
              </button>
            )}
          </>
        )}
      </div>
    </section>
  );
};
