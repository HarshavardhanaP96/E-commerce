// @vitest-environment jsdom
import { act, useRef, useState } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, render } from "../test/dom";
import { useAutoAdvance } from "./useAutoAdvance";

let reduced = false;
let io: { cb: IntersectionObserverCallback; disconnect: ReturnType<typeof vi.fn> } | null = null;

beforeEach(() => {
  vi.useFakeTimers();
  reduced = false;
  io = null;
  vi.stubGlobal("matchMedia", (q: string) => ({
    matches: q.includes("reduce") && reduced,
    addEventListener: () => {},
    removeEventListener: () => {},
  }));
  vi.stubGlobal(
    "IntersectionObserver",
    class {
      disconnect = vi.fn();
      constructor(cb: IntersectionObserverCallback) {
        io = { cb, disconnect: this.disconnect };
      }
      observe() {}
      unobserve() {}
    },
  );
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

const Probe = ({ count = 3, paused = false, enabled = true }: { count?: number; paused?: boolean; enabled?: boolean }) => {
  const ref = useRef<HTMLDivElement>(null);
  const [index, setIndex] = useState(0);
  const { running } = useAutoAdvance({ count, index, onAdvance: setIndex, intervalMs: 1000, paused, enabled, target: ref });
  return (
    <div ref={ref} data-running={running}>
      <span id="i">{index}</span>
    </div>
  );
};

const idx = () => document.getElementById("i")!.textContent;
const tick = (ms: number) => act(async () => void vi.advanceTimersByTime(ms));
const inView = (v: boolean) => act(async () => io!.cb([{ isIntersecting: v } as IntersectionObserverEntry], {} as IntersectionObserver));
const hide = (v: boolean) =>
  act(async () => {
    Object.defineProperty(document, "hidden", { configurable: true, value: v });
    document.dispatchEvent(new Event("visibilitychange"));
  });

describe("useAutoAdvance", () => {
  it("advances every interval and loops back to the first", async () => {
    await render(<Probe />);
    await inView(true);
    await tick(1000);
    expect(idx()).toBe("1");
    await tick(1000);
    expect(idx()).toBe("2");
    await tick(1000);
    expect(idx()).toBe("0");
  });

  it("does nothing for a single image or when disabled", async () => {
    await render(<Probe count={1} />);
    await tick(5000);
    expect(idx()).toBe("0");
    cleanup();
    await render(<Probe enabled={false} />);
    await tick(5000);
    expect(idx()).toBe("0");
  });

  it("pauses while paused and resumes with a fresh full interval", async () => {
    await render(<Probe paused />);
    await tick(5000);
    expect(idx()).toBe("0");
    cleanup();
    await render(<Probe />);
    await tick(999);
    expect(idx()).toBe("0");
    await tick(1);
    expect(idx()).toBe("1");
  });

  it("pauses while the tab is hidden and resumes when it is back", async () => {
    await render(<Probe />);
    await hide(true);
    await tick(5000);
    expect(idx()).toBe("0");
    await hide(false);
    await tick(1000);
    expect(idx()).toBe("1");
  });

  it("pauses while the gallery is off screen", async () => {
    await render(<Probe />);
    await inView(false);
    await tick(5000);
    expect(idx()).toBe("0");
    await inView(true);
    await tick(1000);
    expect(idx()).toBe("1");
  });

  it("never autoplays under prefers-reduced-motion", async () => {
    reduced = true;
    await render(<Probe />);
    await tick(10000);
    expect(idx()).toBe("0");
    expect(document.querySelector("[data-running]")!.getAttribute("data-running")).toBe("false");
  });

  it("clears its timer and observer on unmount", async () => {
    await render(<Probe />);
    expect(vi.getTimerCount()).toBeGreaterThan(0);
    const disconnect = io!.disconnect;
    cleanup();
    expect(vi.getTimerCount()).toBe(0);
    expect(disconnect).toHaveBeenCalled();
  });
});
