// @vitest-environment jsdom
import { act } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { applyRating, ratingLabel } from "../utils/ratings";
import { cleanup, click, render } from "../test/dom";
import { RatingRow, Stars, StarInput } from "./rating";

afterEach(cleanup);

const kinds = () => [...document.querySelectorAll("[data-star]")].map((s) => s.getAttribute("data-star"));

describe("Stars", () => {
  it.each([
    [0, "empty empty empty empty empty"],
    [3.5, "full full full half empty"],
    [4.4, "full full full full half"],
    [5, "full full full full full"],
  ])("%s renders %s", async (value, expected) => {
    await render(<Stars value={value} />);
    expect(kinds().join(" ")).toBe(expected);
  });
});

describe("RatingRow", () => {
  it("shows stars, one-decimal average and count with a single accessible label", async () => {
    const el = await render(<RatingRow rating={{ average: 4.4, count: 128 }} />);
    const row = el.querySelector("[role=img]")!;
    expect(row.getAttribute("aria-label")).toBe("Rated 4.4 out of 5 from 128 ratings");
    expect(row.textContent).toContain("4.4");
    expect(row.textContent).toContain("(128)");
    expect(row.querySelector(".stars")!.getAttribute("aria-hidden")).toBe("true");
  });

  it("keeps its space but shows nothing when there are no ratings", async () => {
    const el = await render(<RatingRow rating={{ average: 0, count: 0 }} />);
    expect(el.querySelector("[role=img]")).toBeNull();
    expect(el.querySelector(".rating-row--empty")).not.toBeNull();
    cleanup();
    const el2 = await render(<RatingRow rating={undefined} />);
    expect(el2.querySelector(".rating-row--empty")).not.toBeNull();
  });

  it("says '1 rating' for one", () => {
    expect(ratingLabel({ average: 5, count: 1 })).toBe("Rated 5.0 out of 5 from 1 rating");
  });
});

describe("StarInput", () => {
  const key = (el: Element, k: string) =>
    act(async () => void el.dispatchEvent(new KeyboardEvent("keydown", { key: k, bubbles: true })));

  it("is a radio group of five that shows the current rating", async () => {
    const el = await render(<StarInput value={4} onRate={() => {}} />);
    const radios = [...el.querySelectorAll("[role=radio]")];
    expect(el.querySelector("[role=radiogroup]")).not.toBeNull();
    expect(radios.map((r) => r.getAttribute("aria-checked"))).toEqual(["false", "false", "false", "true", "false"]);
    expect(radios.filter((r) => r.getAttribute("tabindex") === "0")).toHaveLength(1);
  });

  it("moves focus with the arrow keys and rates only when a star is activated", async () => {
    const onRate = vi.fn();
    const el = await render(<StarInput value={null} onRate={onRate} />);
    const radios = [...el.querySelectorAll<HTMLButtonElement>("[role=radio]")];
    await act(async () => radios[0].focus());
    await key(radios[0], "ArrowRight");
    await key(radios[1], "ArrowRight");
    expect(document.activeElement).toBe(radios[2]);
    expect(onRate).not.toHaveBeenCalled();
    await key(radios[2], "ArrowLeft");
    expect(document.activeElement).toBe(radios[1]);
    await key(radios[1], "End");
    expect(document.activeElement).toBe(radios[4]);
    await click(document.activeElement!);
    expect(onRate).toHaveBeenCalledExactlyOnceWith(5);
  });

  it("clicking a star submits that many stars", async () => {
    const onRate = vi.fn();
    const el = await render(<StarInput value={2} onRate={onRate} />);
    await click(el.querySelectorAll("[role=radio]")[2]);
    expect(onRate).toHaveBeenCalledWith(3);
  });
});

describe("applyRating", () => {
  it("adds a first rating", () => {
    expect(applyRating({ average: 4, count: 2, stars: [0, 0, 0, 2, 0] }, null, 5)).toEqual({
      average: 4.3,
      count: 3,
      stars: [0, 0, 0, 2, 1],
    });
  });
  it("moves a changed rating between bars without changing the count", () => {
    expect(applyRating({ average: 3, count: 2, stars: [1, 0, 0, 0, 1] }, 1, 5)).toEqual({
      average: 5,
      count: 2,
      stars: [0, 0, 0, 0, 2],
    });
  });
  it("leaves the rating alone without per-star counts", () => {
    const r = { average: 4, count: 2 };
    expect(applyRating(r, null, 5)).toBe(r);
  });
});
