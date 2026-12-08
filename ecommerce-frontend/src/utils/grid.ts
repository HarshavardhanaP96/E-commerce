/**
 * The home grid's layout for `count` cards in `columns` columns: how many cards to show and how many columns the
 * trailing "Browse all" tile spans. A short last row is dropped so the tile gets a row of its own, unless the cards
 * do not fill even one row, in which case they all show and the tile fills the rest.
 */
export const homeGrid = (count: number, columns: number) => {
  if (columns < 1) throw new Error("columns must be at least 1");
  if (count < columns) return { visible: count, span: columns - count };
  return { visible: count - (count % columns), span: columns };
};
