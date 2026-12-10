import { describe, expect, it } from "vitest";
import { imageAt, responsiveImage } from "./features";

describe("responsiveImage", () => {
  it("builds a 480/960/1600 srcset for a -1600 jpg or png path", () => {
    const r = responsiveImage("uploads/t/2026/12/10/abc-1600.jpg", "50vw");
    expect(r.src).toBe("/uploads/t/2026/12/10/abc-1600.jpg");
    expect(r.srcSet).toBe(
      "/uploads/t/2026/12/10/abc-480.jpg 480w, /uploads/t/2026/12/10/abc-960.jpg 960w, /uploads/t/2026/12/10/abc-1600.jpg 1600w",
    );
    expect(r.sizes).toBe("50vw");
    expect(responsiveImage("uploads/x/abc-1600.png").srcSet).toContain("abc-480.png 480w");
  });

  it("returns just src for other paths", () => {
    for (const p of ["uploads/old/photo.jpg", "uploads/x/abc-1600.webp", "uploads/x/abc-960.jpg", "https://cdn.test/a.jpg"]) {
      const r = responsiveImage(p, "50vw");
      expect(r.srcSet).toBeUndefined();
      expect(r.sizes).toBeUndefined();
    }
    expect(responsiveImage(undefined).src).toBe("");
  });

  it("imageAt picks one width, or the path as is when it has no siblings", () => {
    expect(imageAt("uploads/x/abc-1600.jpg", 480)).toBe("/uploads/x/abc-480.jpg");
    expect(imageAt("uploads/x/photo.jpg", 480)).toBe("/uploads/x/photo.jpg");
  });
});
