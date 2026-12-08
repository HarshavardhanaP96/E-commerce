import { describe, expect, it } from "vitest";
import { homeGrid } from "./grid";

describe("homeGrid: cards shown and columns the 'Browse all' tile spans", () => {
  it("drops the cards of a short last row and gives the tile a row of its own", () => {
    expect(homeGrid(5, 4)).toEqual({ visible: 4, span: 4 });
    expect(homeGrid(5, 3)).toEqual({ visible: 3, span: 3 });
    expect(homeGrid(5, 2)).toEqual({ visible: 4, span: 2 });
  });
  it("keeps every card when they fill their rows exactly", () => {
    expect(homeGrid(8, 4)).toEqual({ visible: 8, span: 4 });
    expect(homeGrid(6, 3)).toEqual({ visible: 6, span: 3 });
  });
  it("keeps every card when there are fewer than one row, and the tile fills the rest", () => {
    expect(homeGrid(1, 4)).toEqual({ visible: 1, span: 3 });
    expect(homeGrid(3, 4)).toEqual({ visible: 3, span: 1 });
  });
  it("rejects a column count below 1", () => {
    expect(() => homeGrid(3, 0)).toThrow();
  });
});
