// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { productAPI } from "./productAPI";

const product = { _id: "p1", name: "Tee", price: 1, stock: 1, category: "c", photo: "", rating: { average: 4, count: 2, stars: [0, 0, 0, 2, 0] }, myRating: null, canRate: true };

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

afterEach(() => vi.unstubAllGlobals());

const setup = async (post: () => Response) => {
  // Node's Request rejects the app's same-origin relative URLs; resolve them against a dummy origin.
  const NodeRequest = Request;
  vi.stubGlobal(
    "Request",
    class extends NodeRequest {
      constructor(input: RequestInfo | URL, init?: RequestInit) {
        super(typeof input === "string" && input.startsWith("/") ? `http://localhost${input}` : input, init);
      }
    },
  );
  vi.stubGlobal("fetch", vi.fn(async (req: Request) => (req.method === "POST" ? post() : json(200, { success: true, product }))));
  const store = configureStore({
    reducer: { [productAPI.reducerPath]: productAPI.reducer },
    middleware: (gdm) => gdm().concat(productAPI.middleware),
  });
  await store.dispatch(productAPI.endpoints.productDetails.initiate("p1"));
  const read = () => productAPI.endpoints.productDetails.select("p1")(store.getState()).data!.product;
  return { store, read };
};

describe("rateProduct", () => {
  it("updates the cached product at once and settles on the server's answer", async () => {
    const { store, read } = await setup(() => json(200, { success: true, rating: { average: 4.3, count: 3, stars: [0, 0, 0, 2, 1] }, myRating: 5 }));
    const pending = store.dispatch(productAPI.endpoints.rateProduct.initiate({ productId: "p1", stars: 5 }));
    await Promise.resolve();
    expect(read().myRating).toBe(5);
    expect(read().rating).toMatchObject({ count: 3, average: 4.3 });
    await pending;
    expect(read().rating).toEqual({ average: 4.3, count: 3, stars: [0, 0, 0, 2, 1] });
  });

  it("rolls back when the server refuses", async () => {
    const { store, read } = await setup(() => json(403, { success: false, message: "Only customers who bought this product can rate it" }));
    await store.dispatch(productAPI.endpoints.rateProduct.initiate({ productId: "p1", stars: 5 }));
    expect(read().myRating).toBeNull();
    expect(read().rating).toEqual(product.rating);
  });
});
