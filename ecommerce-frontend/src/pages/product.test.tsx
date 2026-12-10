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
const rate = vi.fn();
const toastError = vi.hoisted(() => vi.fn());

vi.mock("../redux/api/productAPI", () => ({
  useProductDetailsQuery: () => ({ data: { success: true, product: current }, isLoading: false, isError: false }),
  useRateProductMutation: () => [rate, { isLoading: false }],
}));
vi.mock("../utils/tracking", async (actual) => ({
  ...(await actual<typeof import("../utils/tracking")>()),
  track: vi.fn(),
}));
vi.mock("react-hot-toast", () => ({ default: { error: toastError, success: vi.fn() } }));

beforeEach(() => {
  current = product;
  rate.mockImplementation(({ stars }: { stars: number }) => ({
    unwrap: () => Promise.resolve({ success: true, rating: { average: 4.5, count: 11 }, myRating: stars }),
  }));
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const show = (user: User | null) => {
  const store = configureStore({ reducer: { cartReducer: cartReducer.reducer, userReducer: userReducer.reducer } });
  if (user) store.dispatch(userReducer.actions.userExist(user));
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={["/product/p1"]}>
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
