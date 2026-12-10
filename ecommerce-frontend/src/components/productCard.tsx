import { useEffect, useMemo } from "react";
import { Link } from "react-router-dom";
import { PiArrowRight, PiPlus } from "react-icons/pi";
import { CartItem, Product } from "../types/types";
import { formatMoney, imageAt, responsiveImage } from "../utils/features";
import { useHoverCycle } from "../utils/useHoverCycle";
import { RatingRow } from "./rating";
import { cardPricing, hasVariants, swatches } from "../utils/variants";

type ProductsProps = {
  product: Product;
  handler: (item: CartItem) => void;
  className?: string;
};

const MAX_SWATCHES = 5;
// Roughly the card's width at each grid breakpoint.
const CARD_SIZES = "(min-width: 1100px) 25vw, (min-width: 640px) 33vw, 50vw";
const photoProps = (url: string) => ({ ...responsiveImage(url, CARD_SIZES), decoding: "async" as const });

const ProductCard = ({ product, handler, className }: ProductsProps) => {
  const { _id: productId, photo, name, price, stock, taxRate } = product;
  const soldOut = stock < 1;
  const withVariants = hasVariants(product);
  const pricing = cardPricing(product);
  const colours = swatches(product);
  const to = `/product/${productId}`;
  const photos = useMemo(() => [...new Set([photo, ...(product.images ?? [])].filter(Boolean))], [photo, product.images]);
  const cycle = useHoverCycle(photos.length);
  const shown = cycle.index > 0 ? photos[cycle.index] : undefined;

  // Fetch the next picture only once the pointer is on the card, so idle cards cost nothing.
  useEffect(() => {
    if (cycle.hovering) new Image().src = responsiveImage(photos[(cycle.index + 1) % photos.length]).src;
  }, [cycle.hovering, cycle.index, photos]);

  return (
    <article className={className ? `product-card ${className}` : "product-card"} {...cycle.handlers}>
      <Link to={to} className="product-card__media" aria-label={`View ${name}`}>
        <img className="product-card__backdrop" src={imageAt(photo, 480)} alt="" aria-hidden loading="lazy" decoding="async" />
        <img {...photoProps(photo)} alt={name} loading="lazy" />
        {shown && (
          <span key={shown} className="product-card__alt" aria-hidden>
            <img className="product-card__backdrop" src={imageAt(shown, 480)} alt="" />
            <img {...photoProps(shown)} alt="" />
          </span>
        )}
        {soldOut ? (
          <span className="product-card__tag product-card__tag--muted">Sold out</span>
        ) : (
          stock <= (product.lowStockAt ?? 5) && <span className="product-card__tag">Only {stock} left</span>
        )}
      </Link>

      <div className="product-card__body">
        <div>
          <h3 title={name}>
            <Link to={to}>{name}</Link>
          </h3>
          <p className="product-card__price">
            {pricing.from && <small>From </small>}
            {formatMoney(pricing.price)}
            {pricing.mrp && (
              <span className="product-card__was">
                <s aria-label={`MRP ${formatMoney(pricing.mrp)}`}>{formatMoney(pricing.mrp)}</s>
                <span className="product-card__off">{pricing.off}% off</span>
              </span>
            )}
          </p>
          <RatingRow rating={product.rating} />
          {colours.length > 0 && (
            <ul className="swatches swatches--small" aria-label="Available colours">
              {colours.slice(0, MAX_SWATCHES).map((c) => (
                <li key={c.label} title={c.label} style={{ background: c.hex }}>
                  <span className="sr-only">{c.label}</span>
                </li>
              ))}
              {colours.length > MAX_SWATCHES && <li className="swatches__more">+{colours.length - MAX_SWATCHES}</li>}
            </ul>
          )}
        </div>
        {withVariants ? (
          <Link
            to={to}
            className="product-card__add product-card__add--options"
            aria-label={`Choose options for ${name}`}
            title="Choose options"
          >
            <PiArrowRight />
          </Link>
        ) : (
          <button
            className="product-card__add"
            onClick={() => handler({ productId, photo, name, price, quantity: 1, stock, taxRate })}
            disabled={soldOut}
            aria-label={`Add ${name} to cart`}
            title="Add to cart"
          >
            <PiPlus />
          </button>
        )}
      </div>
    </article>
  );
};

export default ProductCard;
