import { useEffect, useMemo, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { useDispatch, useSelector } from "react-redux";
import toast from "react-hot-toast";
import { PiArrowLeft, PiMinus, PiPlus, PiShoppingCartSimple, PiTruck } from "react-icons/pi";
import Loader from "../components/loader";
import SizeGuide from "../components/sizeGuide";
import { useProductDetailsQuery } from "../redux/api/productAPI";
import { addToCart } from "../redux/reducer/cartReducer";
import { RootState } from "../redux/store";
import { OptionAxis, Product as ProductType } from "../types/types";
import { formatMoney } from "../utils/features";
import ProductGallery from "../components/productGallery";
import { RatingsSection, RatingSummary } from "../components/ratingsSection";
import Tabs, { TabDef } from "../components/admin/Tabs";
import SimilarProducts from "../components/similarProducts";
import { commerce, shippingNote } from "../utils/pricing";
import { policyPath } from "../legal/policies";
import {
  Selection,
  cartKey,
  defaultSelection,
  discountPercent,
  findVariant,
  galleryImages,
  hasVariants,
  isValueAvailable,
  priceRange,
  quantityInCart,
} from "../utils/variants";
import { cartLine, track } from "../utils/tracking";

const MAX_PER_ORDER = 100;

const ProductPage = () => {
  const { id = "" } = useParams();
  const { data, isLoading, isError } = useProductDetailsQuery(id);

  if (isLoading) return <Loader />;
  if (isError || !data) {
    return (
      <div className="product-page product-page--empty">
        <p>We couldn't find that product.</p>
        <Link to="/search">Browse products</Link>
      </div>
    );
  }
  // Keyed by id so the picked options reset when the shopper moves to another product.
  return <ProductDetail key={data.product._id} product={data.product} />;
};

const ProductDetail = ({ product }: { product: ProductType }) => {
  const dispatch = useDispatch();
  const cart = useSelector((s: RootState) => s.cartReducer.cartItems);
  const withVariants = hasVariants(product);
  const axes = product.variants?.axes ?? [];

  const [, setParams] = useSearchParams();
  const [selection, setSelection] = useState<Selection>(() => defaultSelection(product));
  const [quantity, setQuantity] = useState(1);

  const variant = useMemo(() => findVariant(product, selection), [product, selection]);
  const images = useMemo(() => galleryImages(product, selection), [product, selection]);
  const available = product.status === undefined || product.status === "ACTIVE";

  // What is on sale for the current choice (the product itself when it has no variants).
  const line = withVariants ? variant : { price: product.price, mrp: product.mrp, stock: product.stock, id: undefined };
  const range = priceRange(product, selection);
  const missing = axes.filter((a) => !selection[a.name]).map((a) => a.name.toLowerCase());
  const key = cartKey({ productId: product._id, variantId: variant?.id });
  const inCart = withVariants && !variant ? 0 : quantityInCart(cart, key);
  const room = line ? Math.min(line.stock, MAX_PER_ORDER) - inCart : 0;

  useEffect(() => {
    track("view_item", { items: [{ id: product._id, name: product.name, price: product.price, quantity: 1 }], value: product.price });
  }, [product]);
  // Keep the stepper within what can still be added after the choice or the cart changes.
  useEffect(() => setQuantity((q) => Math.max(1, Math.min(q, room || 1))), [room]);

  const pick = (axis: OptionAxis, label: string) =>
    setSelection((s) => ({ ...s, [axis.name]: s[axis.name] === label ? "" : label }));

  const addHandler = () => {
    if (!available) return;
    if (withVariants && !variant) return toast.error(`Please choose ${missing.join(" and ")}`);
    if (!line || line.stock < 1) return toast.error("Out of Stock");
    if (room < 1) return toast.error("You already have the maximum available in your cart");
    const item = {
      productId: product._id,
      variantId: variant?.id,
      variantLabel: variant?.label,
      photo: images[0] ?? product.photo,
      name: product.name,
      price: line.price,
      quantity: inCart + quantity,
      stock: Math.min(line.stock, MAX_PER_ORDER),
      taxRate: product.taxRate,
    };
    dispatch(addToCart(item));
    track("add_to_cart", { items: [cartLine({ ...item, quantity })], value: line.price * quantity });
    toast.success("Added to Cart");
  };

  const price = line?.price ?? range.min;
  const showFrom = withVariants && !variant && range.min !== range.max;
  const discount = discountPercent(price, line?.mrp ?? product.mrp);
  const soldOut = !!line && line.stock < 1;
  const lowStock = !!line && line.stock > 0 && line.stock <= (product.lowStockAt ?? 5);

  return (
    <div className="product-page">
      <Link to="/search" className="product-page__back">
        <PiArrowLeft /> All products
      </Link>

      <div className="product-page__grid">
        <ProductGallery images={images} name={product.name} />

        <section className="product-info">
          {product.brand && <p className="eyebrow">{product.brand}</p>}
          <h1>{product.name}</h1>
          <RatingSummary rating={product.rating} onOpen={() => setParams({ tab: "reviews" }, { replace: true })} />

          <p className="product-info__price">
            {showFrom && <small>From </small>}
            {formatMoney(price)}
            {discount > 0 && (
              <>
                <s>{formatMoney((line?.mrp ?? product.mrp) as number)}</s>
                <span className="product-info__off">{discount}% off</span>
              </>
            )}
          </p>
          <small className="product-info__tax">Tax and shipping are added at checkout.</small>

          {!available && <p className="notice notice--warn">This product is not available right now.</p>}

          {product.sizeChart && <SizeGuide chart={product.sizeChart} productName={product.name} />}

          {axes.map((axis) => (
            <fieldset key={axis.name} className="option">
              <legend>
                {axis.name}
                {selection[axis.name] && <strong>: {selection[axis.name]}</strong>}
              </legend>
              <div className={axis.type === "COLOUR" ? "swatches" : "chips"} role="radiogroup">
                {axis.values.map((v) => {
                  const ok = isValueAvailable(product, axis, v.label, selection);
                  const on = selection[axis.name] === v.label;
                  return (
                    <button
                      key={v.label}
                      role="radio"
                      aria-checked={on}
                      aria-label={ok ? v.label : `${v.label} (sold out)`}
                      title={ok ? v.label : `${v.label} — sold out`}
                      className={`${axis.type === "COLOUR" ? "swatch" : "chip"}${on ? " is-on" : ""}${ok ? "" : " is-out"}`}
                      style={axis.type === "COLOUR" && v.hex ? { background: v.hex } : undefined}
                      onClick={() => pick(axis, v.label)}
                    >
                      {axis.type === "COLOUR" && v.hex ? <span className="sr-only">{v.label}</span> : v.label}
                    </button>
                  );
                })}
              </div>
            </fieldset>
          ))}

          <p
            className={`product-info__stock${soldOut ? " is-out" : ""}${lowStock ? " is-low" : ""}${withVariants && !variant ? " is-hint" : ""}`}
            aria-live="polite"
          >
            {withVariants && !variant
              ? `Choose ${missing.join(" and ")} to see availability`
              : soldOut
                ? "Sold out"
                : lowStock
                  ? `Only ${line?.stock} left`
                  : "In stock"}
          </p>

          <div className="product-info__buy">
            <div className="stepper">
              <button onClick={() => setQuantity((q) => q - 1)} disabled={quantity <= 1} aria-label="Decrease quantity">
                <PiMinus />
              </button>
              <span key={quantity} aria-live="polite">{quantity}</span>
              <button onClick={() => setQuantity((q) => q + 1)} disabled={quantity >= room} aria-label="Increase quantity">
                <PiPlus />
              </button>
            </div>
            <button className="product-info__add" onClick={addHandler} disabled={!available || soldOut}>
              <PiShoppingCartSimple /> {withVariants && !variant ? "Select options" : "Add to cart"}
            </button>
          </div>
          {inCart > 0 && (
            <p className="product-info__incart">
              {inCart} in your cart · <Link to="/cart">View cart</Link>
            </p>
          )}

          <div className="product-info__delivery">
            <PiTruck aria-hidden />
            <p>
              {shippingNote(commerce, formatMoney)}{" "}
              <Link to={policyPath("refunds")}>Returns and refunds</Link>
            </p>
          </div>

        </section>
      </div>

      <ProductSections product={product} sku={variant?.sku} />
      <SimilarProducts product={product} />
    </div>
  );
};

/** Description | Specifications | Reviews, one visible at a time; the tab is in the URL (?tab=) so it can be linked. */
const ProductSections = ({ product, sku }: { product: ProductType; sku?: string }) => {
  const [params] = useSearchParams();
  const count = product.rating?.count ?? 0;
  const tabs: TabDef[] = [
    ...(product.description ? [{ key: "description", label: "Description" }] : []),
    { key: "specs", label: "Specifications" },
    { key: "reviews", label: count ? `Ratings & reviews (${count})` : "Ratings & reviews" },
  ];
  const asked = params.get("tab");
  const active = tabs.some((t) => t.key === asked) ? (asked as string) : tabs[0].key;
  const specs: [string, string | undefined][] = [
    ["Brand", product.brand],
    ["SKU", sku],
    ["Category", product.category],
    ["Country of origin", product.countryOfOrigin],
    ...(product.variants?.axes ?? []).map((a): [string, string] => [a.name, a.values.map((v) => v.label).join(", ")]),
    ...(product.specifications ?? []).map((r): [string, string] => [r.name, r.value]),
  ];

  const panel = (key: string) => ({
    role: "tabpanel",
    id: `panel-${key}`,
    "aria-labelledby": `tab-${key}`,
    hidden: active !== key,
    className: "product-sections__panel",
  });

  return (
    <div className="product-sections">
      <Tabs tabs={tabs} active={active} label="Product details" hrefFor={(key) => `?tab=${key}`} />
      {product.description && (
        <div {...panel("description")}>
          <p className="product-sections__desc">{product.description}</p>
        </div>
      )}
      <div {...panel("specs")}>
        <table className="specs">
          <tbody>
            {specs
              .filter(([, value]) => value)
              .map(([name, value], i) => (
                <tr key={i}>
                  <th scope="row">{name}</th>
                  <td>{value}</td>
                </tr>
              ))}
          </tbody>
        </table>
      </div>
      <div {...panel("reviews")}>
        <RatingsSection product={product} active={active === "reviews"} />
      </div>
    </div>
  );
};

export default ProductPage;
