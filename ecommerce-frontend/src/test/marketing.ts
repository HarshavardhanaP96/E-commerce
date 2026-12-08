// Store and waiting helper shared by the Admin → Marketing page tests.
import { act } from "react";
import { configureStore } from "@reduxjs/toolkit";
import { marketingAPI } from "../redux/api/marketingAPI";

const create = () => configureStore({
  reducer: { [marketingAPI.reducerPath]: marketingAPI.reducer },
  middleware: (getDefault) => getDefault().concat(marketingAPI.middleware),
});

let store: ReturnType<typeof create>;

export const marketingStore = () => (store = create());

/** Waits for the running requests, then for the animation frame on which RTK tells React about them. */
export const settle = () => act(async () => {
  await Promise.all([
    ...store.dispatch(marketingAPI.util.getRunningQueriesThunk()),
    ...store.dispatch(marketingAPI.util.getRunningMutationsThunk()),
  ]);
  await new Promise(requestAnimationFrame);
});
