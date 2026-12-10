// @vitest-environment jsdom
import { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, click, render } from "../test/dom";
import ProductGallery from "./productGallery";

let reduced = false;

beforeEach(() => {
  vi.useFakeTimers();
  reduced = false;
  vi.stubGlobal("matchMedia", (q: string) => ({
    matches: q.includes("reduce") && reduced,
    addEventListener: () => {},
    removeEventListener: () => {},
  }));
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

const IMAGES = ["uploads/t/a-1600.jpg", "uploads/t/b-1600.jpg", "uploads/t/c-1600.jpg"];

const show = (images = IMAGES) => render(<ProductGallery images={images} name="Tee" />);
const tick = (ms: number) => act(async () => void vi.advanceTimersByTime(ms));
const slide = () => document.querySelector<HTMLElement>(".gallery__slide:not(.is-leaving)")!;
const label = () => slide().getAttribute("aria-label");
const btn = (name: string) => document.querySelector<HTMLButtonElement>(`button[aria-label="${name}"]`)!;
const stage = () => document.querySelector<HTMLElement>(".gallery__stage")!;
const fire = (el: Element, type: string, init: object = {}) =>
  act(async () => void el.dispatchEvent(new (type.startsWith("key") ? KeyboardEvent : MouseEvent)(type, { bubbles: true, ...init })));

describe("ProductGallery", () => {
  it("is an announced carousel whose slides say where they are", async () => {
    await show();
    expect(document.querySelector("[aria-roledescription=carousel]")).not.toBeNull();
    expect(slide().getAttribute("aria-roledescription")).toBe("slide");
    expect(label()).toBe("1 of 3");
  });

  it("loads the first image eagerly at high priority with a responsive srcset, thumbnails at 480", async () => {
    await show();
    const main = slide().querySelector<HTMLImageElement>("img[alt='Tee']")!;
    expect(main.getAttribute("fetchpriority")).toBe("high");
    expect(main.getAttribute("loading")).toBe("eager");
    expect(main.getAttribute("srcset")).toContain("a-960.jpg 960w");
    expect(slide().querySelector(".gallery__backdrop")!.getAttribute("src")).toBe("/uploads/t/a-480.jpg");
    const thumbs = [...document.querySelectorAll<HTMLImageElement>(".gallery__thumbs img")];
    expect(thumbs.map((t) => t.getAttribute("src"))).toEqual([
      "/uploads/t/a-480.jpg",
      "/uploads/t/b-480.jpg",
      "/uploads/t/c-480.jpg",
    ]);
  });

  it("has previous and next buttons that loop, and thumbnails that mark the active one", async () => {
    await show();
    await click(btn("Next image"));
    expect(label()).toBe("2 of 3");
    expect(document.querySelectorAll(".gallery__thumbs button")[1].getAttribute("aria-current")).toBe("true");
    await click(btn("Previous image"));
    await click(btn("Previous image"));
    expect(label()).toBe("3 of 3");
    await click(document.querySelectorAll(".gallery__thumbs button")[1]);
    expect(label()).toBe("2 of 3");
  });

  it("steps with the arrow keys when focused", async () => {
    await show();
    await fire(stage(), "keydown", { key: "ArrowRight" });
    expect(label()).toBe("2 of 3");
    await fire(stage(), "keydown", { key: "ArrowLeft" });
    expect(label()).toBe("1 of 3");
  });

  it("swipes on touch", async () => {
    await show();
    const touch = (type: string, x: number) =>
      act(async () => {
        const e = new Event(type, { bubbles: true }) as Event & { changedTouches: object[]; touches: object[] };
        e.touches = [{ clientX: x }];
        e.changedTouches = [{ clientX: x }];
        stage().dispatchEvent(e);
      });
    await touch("touchstart", 200);
    await touch("touchend", 100);
    expect(label()).toBe("2 of 3");
    await touch("touchstart", 100);
    await touch("touchend", 220);
    expect(label()).toBe("1 of 3");
    await touch("touchstart", 100);
    await touch("touchend", 110); // too short to count
    expect(label()).toBe("1 of 3");
  });

  it("auto-advances, with a polite live region only once it is not auto-playing", async () => {
    await show();
    const live = () => stage().querySelector("[aria-live]")!.getAttribute("aria-live");
    expect(live()).toBe("off");
    await tick(4500);
    expect(label()).toBe("2 of 3");
    await click(btn("Pause slideshow"));
    expect(live()).toBe("polite");
    await tick(20000);
    expect(label()).toBe("2 of 3");
    await click(btn("Play slideshow"));
    expect(live()).toBe("off");
    await tick(4500);
    expect(label()).toBe("3 of 3");
  });

  it("holds still while hovered or focused and resumes afterwards", async () => {
    await show();
    const root = document.querySelector(".gallery")!;
    await fire(root, "mouseover");
    await tick(10000);
    expect(label()).toBe("1 of 3");
    await fire(root, "mouseout");
    await tick(4500);
    expect(label()).toBe("2 of 3");
    await act(async () => btn("Next image").focus());
    await tick(10000);
    expect(label()).toBe("2 of 3");
    await act(async () => btn("Next image").blur());
    await tick(4500);
    expect(label()).toBe("3 of 3");
  });

  it("has no autoplay and no pause button under reduced motion", async () => {
    reduced = true;
    await show();
    await tick(20000);
    expect(label()).toBe("1 of 3");
    expect(btn("Pause slideshow")).toBeNull();
    expect(stage().querySelector("[aria-live]")!.getAttribute("aria-live")).toBe("polite");
  });

  it("shows plain controls-free image for a single picture and scrolls long strips", async () => {
    await show(["uploads/t/a-1600.jpg"]);
    expect(btn("Next image")).toBeNull();
    expect(document.querySelector(".gallery__thumbs")).toBeNull();
    cleanup();
    await show(Array.from({ length: 10 }, (_, i) => `uploads/t/${i}-1600.jpg`));
    expect(document.querySelectorAll(".gallery__thumbs li")).toHaveLength(10);
  });

  it("removes its timers on unmount", async () => {
    await show();
    cleanup();
    expect(vi.getTimerCount()).toBe(0);
  });
});
