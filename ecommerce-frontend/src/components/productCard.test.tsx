// @vitest-environment jsdom
import { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { MemoryRouter } from "react-router-dom";
import { Product } from "../types/types";
import { cleanup, render } from "../test/dom";
import ProductCard from "./productCard";

let fine = true;
let reduced = false;

beforeEach(() => {
  vi.useFakeTimers();
  fine = true;
  reduced = false;
  vi.stubGlobal("matchMedia", (q: string) => ({
    matches: q.includes("reduce") ? reduced : q.includes("hover: hover") && fine,
    addEventListener: () => {},
    removeEventListener: () => {},
  }));
  vi.stubGlobal(
    "Image",
    class {
      static loaded: string[] = [];
      set src(v: string) {
        (this.constructor as unknown as { loaded: string[] }).loaded.push(v);
      }
    },
  );
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

const base: Product = {
  _id: "p1",
  name: "Tee",
  price: 500,
  stock: 20,
  category: "tops",
  photo: "uploads/t/a-1600.jpg",
  images: ["uploads/t/b-1600.jpg", "uploads/t/c-1600.jpg"],
};

const show = (p: Partial<Product> = {}) =>
  render(
    <MemoryRouter>
      <ProductCard product={{ ...base, ...p }} handler={() => {}} />
    </MemoryRouter>,
  );

const card = () => document.querySelector("article")!;
const over = () => act(async () => void card().dispatchEvent(new MouseEvent("mouseover", { bubbles: true })));
const out = () => act(async () => void card().dispatchEvent(new MouseEvent("mouseout", { bubbles: true })));
const tick = (ms: number) => act(async () => void vi.advanceTimersByTime(ms));
const overlay = () => document.querySelector<HTMLImageElement>(".product-card__alt img:not(.product-card__backdrop)");

describe("ProductCard rating", () => {
  it("shows stars, average and count with one accessible label", async () => {
    await show({ rating: { average: 4.4, count: 128 } });
    const row = document.querySelector("[role=img]")!;
    expect(row.getAttribute("aria-label")).toBe("Rated 4.4 out of 5 from 128 ratings");
  });

  it("shows nothing but keeps the row's space when nobody has rated", async () => {
    await show({ rating: { average: 0, count: 0 } });
    expect(document.querySelector("[role=img]")).toBeNull();
    expect(document.querySelector(".rating-row--empty")).not.toBeNull();
  });
});

describe("ProductCard images", () => {
  it("serves resized variants with lazy, async loading", async () => {
    await show();
    const img = document.querySelector<HTMLImageElement>(".product-card__media img[alt='Tee']")!;
    expect(img.getAttribute("srcset")).toContain("a-480.jpg 480w");
    expect(img.getAttribute("sizes")).toBeTruthy();
    expect(img.getAttribute("loading")).toBe("lazy");
    expect(img.getAttribute("decoding")).toBe("async");
    expect(document.querySelector(".product-card__backdrop")!.getAttribute("src")).toBe("/uploads/t/a-480.jpg");
  });

  it("cycles through the images only while hovered, and resets on leave", async () => {
    await show();
    await tick(5000);
    expect(overlay()).toBeNull();
    await over();
    expect((Image as unknown as { loaded: string[] }).loaded.length).toBeGreaterThan(0); // next one preloaded
    await tick(1200);
    expect(overlay()!.getAttribute("src")).toContain("b-1600.jpg");
    await tick(1200);
    expect(overlay()!.getAttribute("src")).toContain("c-1600.jpg");
    await out();
    expect(overlay()).toBeNull();
  });

  it("does not cycle without a fine hovering pointer, under reduced motion, or with one image", async () => {
    fine = false;
    await show();
    await over();
    await tick(3000);
    expect(overlay()).toBeNull();
    cleanup();
    fine = true;
    reduced = true;
    await show();
    await over();
    await tick(3000);
    expect(overlay()).toBeNull();
    cleanup();
    reduced = false;
    await show({ images: [] });
    await over();
    await tick(3000);
    expect(overlay()).toBeNull();
  });

  it("stops its timer on unmount", async () => {
    await show();
    await over();
    cleanup();
    expect(vi.getTimerCount()).toBe(0);
  });
});
