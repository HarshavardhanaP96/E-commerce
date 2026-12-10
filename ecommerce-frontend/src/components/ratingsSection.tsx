import { useRef } from "react";
import { Link } from "react-router-dom";
import { useSelector } from "react-redux";
import toast from "react-hot-toast";
import { PiStarFill } from "react-icons/pi";
import { errorMessage } from "../redux/api/baseQuery";
import { useRateProductMutation } from "../redux/api/productAPI";
import { RootState } from "../redux/store";
import { Product, ProductRating } from "../types/types";
import { ratingLabel } from "../utils/ratings";
import { useInView } from "../utils/useInView";
import { usePrefersReducedMotion } from "../utils/useAutoAdvance";
import { Stars, StarInput } from "./rating";

/** Stars, average and count next to the price; a click takes the shopper to the ratings section. */
export const RatingSummary = ({ rating }: { rating?: ProductRating }) => {
  const reduced = usePrefersReducedMotion();
  if (!rating || rating.count < 1) {
    return <p className="rating-summary rating-summary--none">No ratings yet</p>;
  }
  const open = () => {
    const el = document.getElementById("ratings");
    el?.scrollIntoView?.({ behavior: reduced ? "auto" : "smooth", block: "start" });
    el?.querySelector<HTMLElement>("h2")?.focus({ preventScroll: true });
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

export const RatingsSection = ({ product }: { product: Product }) => {
  const user = useSelector((s: RootState) => s.userReducer.user);
  const [rate, { isLoading }] = useRateProductMutation();
  const rating = product.rating;
  const total = rating?.count ?? 0;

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
        </div>
      </div>
    </section>
  );
};
