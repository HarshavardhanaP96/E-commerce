import { createApi } from "@reduxjs/toolkit/query/react";
import {
  CategoriesResponse,
  CsvImportResponse,
  SizeChartRequest,
  StockAlertsResponse,
  OptionFacetsResponse,
  MessageResponse,
  ProductResponse,
  ProductSavedResponse,
  VariantsRequest,
  ProductsResponse,
  RateProductResponse,
  ReviewsResponse,
  SearchProductsRequest,
  SearchProductsResponse,
} from "../../types/api-types";
import { applyRating } from "../../utils/ratings";
import { authedBaseQuery } from "./baseQuery";
import { clean } from "./userAPI";

export const productAPI = createApi({
  reducerPath: "productApi",
  baseQuery: authedBaseQuery("product/"),
  tagTypes: ["product", "reviews"],
  endpoints: (builder) => ({
    latestProducts: builder.query<ProductsResponse, void>({
      query: () => "latest",
      providesTags: ["product"],
    }),
    adminProducts: builder.query<ProductsResponse, void>({
      query: () => "admin-products",
      providesTags: ["product"],
    }),
    categories: builder.query<CategoriesResponse, void>({
      query: () => "categories",
      providesTags: ["product"],
    }),
    optionFacets: builder.query<OptionFacetsResponse, void>({
      query: () => "options",
      providesTags: ["product"],
    }),
    searchProducts: builder.query<SearchProductsResponse, SearchProductsRequest>({
      query: ({ price, search, sort, category, page, options }) => {
        const params = new URLSearchParams();
        Object.entries(clean({ search, sort, category, page, price: price || undefined })).forEach(([k, v]) =>
          params.set(k, String(v))
        );
        options?.forEach((o) => params.append("option", o));
        return `all?${params}`;
      },
      providesTags: ["product"],
    }),
    productDetails: builder.query<ProductResponse, string>({
      query: (id) => id,
      providesTags: ["product"],
    }),
    productReviews: builder.query<ReviewsResponse, { id: string; page: number }>({
      query: ({ id, page }) => `${id}/reviews?page=${page}`,
      providesTags: (_r, _e, { id }) => [{ type: "reviews", id }],
    }),
    // The product page is not refetched: the response carries the new rating, and the cache is patched in place
    // (optimistically first, rolled back if the server refuses). Only this product's reviews list is refetched.
    // title/body are optional: leaving them out keeps the stored text.
    rateProduct: builder.mutation<RateProductResponse, { productId: string; stars: number; title?: string; body?: string }>({
      query: ({ productId, stars, title, body }) => ({ url: `${productId}/rating`, method: "POST", body: { stars, title, body } }),
      invalidatesTags: (_r, _e, { productId }) => [{ type: "reviews", id: productId }],
      async onQueryStarted({ productId, stars }, { dispatch, queryFulfilled }) {
        const patch = dispatch(
          productAPI.util.updateQueryData("productDetails", productId, (draft) => {
            const p = draft.product;
            if (p.rating) p.rating = applyRating(p.rating, p.myRating, stars);
            p.myRating = stars;
          }),
        );
        try {
          const { data } = await queryFulfilled;
          dispatch(
            productAPI.util.updateQueryData("productDetails", productId, (draft) => {
              draft.product.rating = data.rating;
              draft.product.myRating = data.myRating;
            }),
          );
        } catch {
          patch.undo();
        }
      },
    }),
    newProduct: builder.mutation<MessageResponse, FormData>({
      query: (body) => ({ url: "new", method: "POST", body }),
      invalidatesTags: ["product"],
    }),
    updateProduct: builder.mutation<MessageResponse, { productId: string; formData: FormData }>({
      query: ({ productId, formData }) => ({ url: productId, method: "PUT", body: formData }),
      invalidatesTags: ["product"],
    }),
    replaceVariants: builder.mutation<ProductSavedResponse, { productId: string; body: VariantsRequest }>({
      query: ({ productId, body }) => ({ url: `${productId}/variants`, method: "PUT", body }),
      invalidatesTags: ["product"],
    }),
    adjustVariantStock: builder.mutation<
      ProductSavedResponse,
      { productId: string; variantId: string; set: number }
    >({
      query: ({ productId, variantId, set }) => ({
        url: `${productId}/variants/${variantId}/stock`,
        method: "PATCH",
        body: { set },
      }),
      invalidatesTags: ["product"],
    }),
    lowStock: builder.query<StockAlertsResponse, void>({
      query: () => "low-stock",
      providesTags: ["product"],
    }),
    replaceSizeChart: builder.mutation<ProductSavedResponse, { productId: string; body: SizeChartRequest }>({
      query: ({ productId, body }) => ({ url: `${productId}/size-chart`, method: "PUT", body }),
      invalidatesTags: ["product"],
    }),
    importProducts: builder.mutation<CsvImportResponse, { file: File; dryRun: boolean }>({
      query: ({ file, dryRun }) => {
        const body = new FormData();
        body.set("file", file);
        return { url: `import?dryRun=${dryRun}`, method: "POST", body };
      },
      invalidatesTags: ["product"],
    }),
    deleteProduct: builder.mutation<MessageResponse, string>({
      query: (productId) => ({ url: productId, method: "DELETE" }),
      invalidatesTags: ["product"],
    }),
  }),
});

export const {
  useLatestProductsQuery,
  useAdminProductsQuery,
  useCategoriesQuery,
  useOptionFacetsQuery,
  useSearchProductsQuery,
  useProductDetailsQuery,
  useRateProductMutation,
  useProductReviewsQuery,
  useNewProductMutation,
  useUpdateProductMutation,
  useReplaceVariantsMutation,
  useAdjustVariantStockMutation,
  useLowStockQuery,
  useReplaceSizeChartMutation,
  useImportProductsMutation,
  useDeleteProductMutation,
} = productAPI;
