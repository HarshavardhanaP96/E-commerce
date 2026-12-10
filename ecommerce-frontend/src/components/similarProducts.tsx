import { useRef } from "react";
import { useDispatch } from "react-redux";
import toast from "react-hot-toast";
import ProductCard from "./productCard";
import { useSearchProductsQuery } from "../redux/api/productAPI";
import { addToCart } from "../redux/reducer/cartReducer";
import { CartItem, Product } from "../types/types";
import { cartLine, track } from "../utils/tracking";
import { useInView } from "../utils/useInView";

const MAX = 8;

/** Other products from the same category; fetched only once the section scrolls near the viewport. */
const SimilarProducts = ({ product }: { product: Product }) => {
  const dispatch = useDispatch();
  const ref = useRef<HTMLDivElement>(null);
  const seen = useInView(ref);
  const { data } = useSearchProductsQuery(
    { category: product.category, page: 1, price: 0, search: "", sort: "" },
    { skip: !seen },
  );
  const items = (data?.products ?? []).filter((p) => p._id !== product._id).slice(0, MAX);

  const add = (item: CartItem) => {
    if (item.stock < 1) return toast.error("Out of stock");
    dispatch(addToCart(item));
    track("add_to_cart", { items: [cartLine(item)], value: item.price * item.quantity });
    toast.success("Added to cart");
  };

  // The empty div keeps something to observe until the list arrives.
  if (!items.length) return <div ref={ref} aria-hidden />;
  return (
    <section className="similar" aria-labelledby="similar-title" ref={ref}>
      <h2 id="similar-title">Similar products</h2>
      <div className="product-grid similar__grid">
        {items.map((p) => (
          <ProductCard key={p._id} product={p} handler={add} />
        ))}
      </div>
    </section>
  );
};

export default SimilarProducts;
