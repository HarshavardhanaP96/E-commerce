// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { act } from "react";
import { userReducer } from "../redux/reducer/userReducer";
import { Product, Review, User } from "../types/types";
import { ReviewsResponse } from "../types/api-types";
import { button, cleanup, click, render, settle } from "../test/dom";
import { RatingSummary, RatingsSection } from "./ratingsSection";

const rate = vi.fn();
const toastError = vi.hoisted(() => vi.fn());
const toastSuccess = vi.hoisted(() => vi.fn());
let reviewsFor: (page: number) => { data?: ReviewsResponse; isLoading?: boolean; isError?: boolean };
const refetch = vi.fn();

vi.mock("../redux/api/productAPI", () => ({
  useRateProductMutation: () => [rate, { isLoading: false }],
  useProductReviewsQuery: ({ page }: { id: string; page: number }) => ({
    isLoading: false,
    isError: false,
    refetch,
    ...reviewsFor(page),
  }),
}));
vi.mock("react-hot-toast", () => ({ default: { error: toastError, success: toastSuccess } }));

const product: Product = {
  _id: "p1",
  name: "Tee",
  price: 500,
  stock: 20,
  category: "tops",
  photo: "x",
  rating: { average: 4, count: 2, stars: [0, 0, 0, 2, 0] },
  canRate: true,
  myRating: 4,
};
const asha = { _id: "u1", name: "Asha", email: "a@example.com", role: "user" } as unknown as User;

const review = (n: number, over: Partial<Review> = {}): Review => ({
  id: `r${n}`,
  stars: 4,
  title: `Title ${n}`,
  body: `Body ${n}`,
  author: "Asha K.",
  verified: true,
  createdAt: "2026-01-02T10:00:00Z",
  updatedAt: "2026-01-02T10:00:00Z",
  ...over,
});
const resp = (reviews: Review[], over: Partial<ReviewsResponse> = {}): ReviewsResponse => ({
  success: true,
  reviews,
  page: 1,
  totalPages: 1,
  total: reviews.length,
  mine: null,
  ...over,
});

const show = (p: Product = product, user: User | null = asha) => {
  const store = configureStore({ reducer: { userReducer: userReducer.reducer } });
  if (user) store.dispatch(userReducer.actions.userExist(user));
  return render(
    <Provider store={store}>
      <MemoryRouter>
        <RatingsSection product={p} />
      </MemoryRouter>
    </Provider>,
  );
};

const setValue = (el: HTMLInputElement | HTMLTextAreaElement, value: string) =>
  act(async () => {
    const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto, "value")!.set!.call(el, value);
    el.dispatchEvent(new Event("input", { bubbles: true }));
  });
const titleInput = () => document.querySelector<HTMLInputElement>("input[name=title]")!;
const bodyInput = () => document.querySelector<HTMLTextAreaElement>("textarea[name=body]")!;

beforeEach(() => {
  reviewsFor = () => ({ data: resp([]) });
  rate.mockImplementation(({ stars }: { stars: number }) => ({
    unwrap: () => Promise.resolve({ success: true, rating: { average: 4, count: 2 }, myRating: stars }),
  }));
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe("RatingSummary", () => {
  it("calls onOpen before scrolling to the ratings", async () => {
    const onOpen = vi.fn();
    const el = await render(<RatingSummary rating={{ average: 4, count: 2 }} onOpen={onOpen} />);
    await click(el.querySelector("button")!);
    expect(onOpen).toHaveBeenCalledOnce();
  });
});

describe("Review form", () => {
  it("is shown to buyers with required marks matching validation, and counters", async () => {
    await show();
    expect(document.querySelector("form.review-form")).not.toBeNull();
    expect(titleInput().maxLength).toBe(100);
    expect(bodyInput().maxLength).toBe(2000);
    expect(titleInput().required).toBe(false);
    expect(document.querySelector(".review-form")!.textContent).toContain("0/100");
    await setValue(titleInput(), "Great");
    expect(document.querySelector(".review-form")!.textContent).toContain("5/100");
  });

  it("is hidden from visitors and non-buyers", async () => {
    await show({ ...product, canRate: false });
    expect(document.querySelector("form.review-form")).toBeNull();
    cleanup();
    await show(product, null);
    expect(document.querySelector("form.review-form")).toBeNull();
  });

  it("prefills from the shopper's own review", async () => {
    reviewsFor = () => ({ data: resp([], { mine: { stars: 4, title: "Mine", body: "My words" } }) });
    await show();
    expect(titleInput().value).toBe("Mine");
    expect(bodyInput().value).toBe("My words");
  });

  it("submits stars with title and body", async () => {
    await show();
    await setValue(titleInput(), "Great");
    await setValue(bodyInput(), "Line one\nLine two");
    await click(button("Save review"));
    await settle();
    expect(rate).toHaveBeenCalledExactlyOnceWith({
      productId: "p1",
      stars: 4,
      title: "Great",
      body: "Line one\nLine two",
    });
    expect(toastSuccess).toHaveBeenCalled();
  });

  it("asks for a star rating first with a toast", async () => {
    await show({ ...product, myRating: null });
    await setValue(bodyInput(), "Nice");
    await click(button("Save review"));
    expect(rate).not.toHaveBeenCalled();
    expect(toastError).toHaveBeenCalledWith("Choose a star rating first");
  });

  it("reports a refused review with the server's message", async () => {
    rate.mockImplementation(() => ({ unwrap: () => Promise.reject({ data: { message: "title must be at most 100 characters" } }) }));
    await show();
    await click(button("Save review"));
    await settle();
    expect(toastError).toHaveBeenCalledWith("title must be at most 100 characters");
  });
});

describe("Reviews list", () => {
  it("shows stars, title, body as plain text, author, verified badge and date", async () => {
    reviewsFor = () => ({
      data: resp([review(1, { title: "<b>Bold</b>", body: "Line one\nLine two" })]),
    });
    await show();
    const item = document.querySelector(".reviews__item")!;
    expect(item.querySelector("h4")!.textContent).toBe("<b>Bold</b>");
    expect(item.querySelector("b")).toBeNull();
    expect(item.querySelector(".reviews__body")!.textContent).toBe("Line one\nLine two");
    expect(item.textContent).toContain("Asha K.");
    expect(item.textContent).toContain("Verified buyer");
    expect(item.querySelector("time")!.getAttribute("datetime")).toBe("2026-01-02T10:00:00Z");
    expect(item.querySelector("[data-star]")).not.toBeNull();
  });

  it("says so when there are no written reviews", async () => {
    await show();
    expect(document.querySelector(".reviews")!.textContent).toContain("No written reviews yet");
  });

  it("shows a loading and an error state", async () => {
    reviewsFor = () => ({ isLoading: true });
    await show();
    expect(document.querySelector(".reviews")!.textContent).toContain("Loading reviews");
    cleanup();
    reviewsFor = () => ({ isError: true });
    await show();
    expect(document.querySelector(".reviews")!.textContent).toContain("Couldn't load reviews");
    await click(button("Try again"));
    expect(refetch).toHaveBeenCalled();
  });

  it("loads the next page on Show more until the last one", async () => {
    reviewsFor = (page) => ({
      data: resp([review(page)], { page, totalPages: 2, total: 2 }),
    });
    await show();
    expect(document.querySelectorAll(".reviews__item")).toHaveLength(1);
    await click(button("Show more"));
    expect(document.querySelectorAll(".reviews__item")).toHaveLength(2);
    expect([...document.querySelectorAll(".reviews__item h4")].map((h) => h.textContent)).toEqual(["Title 1", "Title 2"]);
    expect(document.body.textContent).not.toContain("Show more");
  });
});
