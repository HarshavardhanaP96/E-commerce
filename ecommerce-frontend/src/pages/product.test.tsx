// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { cartReducer } from "../redux/reducer/cartReducer";
import { userReducer } from "../redux/reducer/userReducer";
import { Product, User } from "../types/types";
import { cleanup, click, render, settle } from "../test/dom";
import ProductPage from "./product";

const product: Product = {
  _id: "p1",
  name: "Tee",
  price: 500,
  stock: 20,
  category: "tops",
  photo: "uploads/t/a-1600.jpg",
  images: ["uploads/t/b-1600.jpg"],
  rating: { average: 4.4, count: 10, stars: [0, 1, 1, 3, 5] },
};

let current: Product = product;
let similar: Product[] = [];
const searchArgs = vi.fn();
const reviewsArgs = vi.fn();
const rate = vi.fn();
const toastError = vi.hoisted(() => vi.fn());

vi.mock("../redux/api/productAPI", () => ({
  useProductDetailsQuery: () => ({ data: { success: true, product: current }, isLoading: false, isError: false }),
  useRateProductMutation: () => [rate, { isLoading: false }],
  useProductReviewsQuery: (args: unknown, opts: unknown) => {
    reviewsArgs(args, opts);
    return {
      data: { success: true, reviews: [], page: 1, totalPages: 1, total: 0, mine: null },
      isLoading: false,
      isError: false,
      refetch: vi.fn(),
    };
  },
  useSearchProductsQuery: (args: unknown, opts: unknown) => {
    searchArgs(args, opts);
    return { data: { success: true, products: similar, totalPage: 1 }, isLoading: false, isError: false };
  },
}));
vi.mock("../utils/tracking", async (actual) => ({
  ...(await actual<typeof import("../utils/tracking")>()),
  track: vi.fn(),
}));
vi.mock("react-hot-toast", () => ({ default: { error: toastError, success: vi.fn() } }));

beforeEach(() => {
  current = product;
  similar = [];
  rate.mockImplementation(({ stars }: { stars: number }) => ({
    unwrap: () => Promise.resolve({ success: true, rating: { average: 4.5, count: 11 }, myRating: stars }),
  }));
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const show = (user: User | null, path = "/product/p1") => {
  const store = configureStore({ reducer: { cartReducer: cartReducer.reducer, userReducer: userReducer.reducer } });
  if (user) store.dispatch(userReducer.actions.userExist(user));
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/product/:id" element={<ProductPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const asha = { _id: "u1", name: "Asha", email: "a@example.com", role: "user" } as unknown as User;
const radios = () => [...document.querySelectorAll<HTMLElement>("[role=radiogroup][aria-label='Your rating'] [role=radio]")];

describe("Product page ratings", () => {
  it("shows a summary near the price and a histogram from the per-star counts", async () => {
    await show(null);
    const summary = document.querySelector(".rating-summary")!;
    expect(summary.getAttribute("aria-label")).toBe("Rated 4.4 out of 5 from 10 ratings. Go to ratings");
    const rows = [...document.querySelectorAll(".histogram li")].map((li) => li.textContent);
    expect(rows).toEqual(["5 5", "4 3", "3 1", "2 1", "1 0"]);
    expect(document.querySelector("#ratings h2")!.textContent).toBe("Ratings");
  });

  it("says so when nobody has rated yet", async () => {
    current = { ...product, rating: { average: 0, count: 0, stars: [0, 0, 0, 0, 0] } };
    await show(null);
    expect(document.querySelector(".rating-summary--none")!.textContent).toContain("No ratings yet");
  });

  it("lets a verified buyer rate, and submits the chosen stars", async () => {
    current = { ...product, canRate: true, myRating: null };
    await show(asha);
    expect(radios()).toHaveLength(5);
    await click(radios()[3]);
    await settle();
    expect(rate).toHaveBeenCalledExactlyOnceWith({ productId: "p1", stars: 4 });
  });

  it("shows the buyer's own rating and lets them change it", async () => {
    current = { ...product, canRate: true, myRating: 2 };
    await show(asha);
    expect(radios().map((r) => r.getAttribute("aria-checked"))).toEqual(["false", "true", "false", "false", "false"]);
    expect(document.querySelector("#ratings")!.textContent).toContain("Your rating: 2 stars");
    await click(radios()[4]);
    expect(rate).toHaveBeenCalledWith({ productId: "p1", stars: 5 });
  });

  it("tells a signed-in non-buyer why they cannot rate", async () => {
    current = { ...product, canRate: false, myRating: null };
    await show(asha);
    expect(radios()).toHaveLength(0);
    expect(document.querySelector("#ratings")!.textContent).toContain("Only customers who bought this product can rate it.");
  });

  it("asks a signed-out visitor to sign in", async () => {
    await show(null);
    expect(radios()).toHaveLength(0);
    const link = [...document.querySelectorAll("#ratings a")].find((a) => a.textContent === "Sign in to rate")!;
    expect(link.getAttribute("href")).toBe("/login");
  });

  it("reports a refused rating with a toast", async () => {
    current = { ...product, canRate: true, myRating: null };
    rate.mockImplementation(() => ({
      unwrap: () => Promise.reject({ data: { message: "Only customers who bought this product can rate it" } }),
    }));
    await show(asha);
    await click(radios()[0]);
    await settle();
    expect(toastError).toHaveBeenCalledWith("Only customers who bought this product can rate it");
  });
});

describe("Product page gallery", () => {
  it("renders the carousel with every picture", async () => {
    await show(null);
    expect(document.querySelectorAll(".gallery__thumbs li")).toHaveLength(2);
  });
});

const tabs = () => [...document.querySelectorAll<HTMLElement>("[role=tab]")];
const panel = (name: string) => document.querySelector<HTMLElement>(`[role=tabpanel][aria-labelledby=tab-${name}]`)!;

describe("Product page sections", () => {
  const full: Product = {
    ...product,
    brand: "6Pack",
    countryOfOrigin: "India",
    description: "Soft cotton tee.\nMachine wash cold.",
    specifications: [
      { name: "Material", value: "100% cotton" },
      { name: "Fit", value: "Regular" },
    ],
  };

  it("shows Description, Specifications and Reviews tabs, the description first", async () => {
    current = full;
    await show(null);
    expect(tabs().map((t) => t.textContent)).toEqual(["Description", "Specifications", "Ratings & reviews (10)"]);
    expect(tabs()[0].getAttribute("aria-selected")).toBe("true");
    expect(panel("description").hidden).toBe(false);
    expect(panel("description").textContent).toContain("Machine wash cold.");
    expect(panel("specs").hidden).toBe(true);
    expect(panel("reviews").hidden).toBe(true);
  });

  it("lists the known facts, then the admin specifications in order", async () => {
    current = full;
    await show(null, "/product/p1?tab=specs");
    expect(panel("specs").hidden).toBe(false);
    const rows = [...panel("specs").querySelectorAll("tr")].map((tr) => [...tr.children].map((c) => c.textContent));
    expect(rows).toEqual([
      ["Brand", "6Pack"],
      ["Category", "tops"],
      ["Country of origin", "India"],
      ["Material", "100% cotton"],
      ["Fit", "Regular"],
    ]);
  });

  it("opens on Specifications when there is no description, and moves between tabs by click", async () => {
    await show(null);
    expect(tabs().map((t) => t.textContent)).toEqual(["Specifications", "Ratings & reviews (10)"]);
    expect(panel("specs").hidden).toBe(false);
    await click(tabs()[1]);
    expect(panel("reviews").hidden).toBe(false);
    expect(panel("reviews").querySelector("#ratings")).not.toBeNull();
  });

  it("shows similar products from the same category, without this one, at most 8", async () => {
    similar = Array.from({ length: 10 }, (_, i) => ({ ...product, _id: i === 0 ? "p1" : `s${i}`, name: `Similar ${i}` }));
    await show(null);
    expect(searchArgs).toHaveBeenCalledWith(
      expect.objectContaining({ category: "tops", page: 1 }),
      expect.objectContaining({ skip: false }),
    );
    const section = document.querySelector("[aria-labelledby=similar-title]")!;
    const names = [...section.querySelectorAll(".product-card h3, .product-card [class*=name]")].map((n) => n.textContent);
    expect(section.querySelectorAll(".product-card")).toHaveLength(8);
    expect(names).not.toContain("Similar 0");
  });

  it("leaves out the similar section when nothing else is in the category", async () => {
    similar = [product];
    await show(null);
    expect(document.querySelector("[aria-labelledby=similar-title]")).toBeNull();
  });
});

describe("Product page reviews loading", () => {
  it("fetches reviews only once the Reviews tab is open", async () => {
    await show(null);
    expect(reviewsArgs).toHaveBeenLastCalledWith({ id: "p1", page: 1 }, { skip: true });
    await click(tabs().find((t) => t.textContent?.startsWith("Ratings"))!);
    expect(reviewsArgs).toHaveBeenLastCalledWith({ id: "p1", page: 1 }, { skip: false });
  });

  it("opens the Reviews tab from the rating next to the price", async () => {
    await show(null);
    await click(document.querySelector(".rating-summary")!);
    expect(tabs().find((t) => t.getAttribute("aria-selected") === "true")!.textContent).toBe("Ratings & reviews (10)");
    expect(panel("reviews").hidden).toBe(false);
  });
});
