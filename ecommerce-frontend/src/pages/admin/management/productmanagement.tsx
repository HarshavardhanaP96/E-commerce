import { FormEvent, useEffect, useState } from "react";
import toast from "react-hot-toast";
import { LuTrash2 } from "react-icons/lu";
import { useNavigate, useParams } from "react-router-dom";
import DetailLayout from "../../../components/admin/DetailLayout";
import ProductForm from "../../../components/admin/ProductForm";
import VariantEditor from "../../../components/admin/VariantEditor";
import SizeChartEditor from "../../../components/admin/SizeChartEditor";
import { ProductFormValues, emptyProductForm, toFormData } from "../../../components/admin/productFormData";
import Loader from "../../../components/admin/Loader";
import { errorMessage } from "../../../redux/api/baseQuery";
import { featureOn } from "../../../tenant/tenant";
import {
  useDeleteProductMutation,
  useProductDetailsQuery,
  useUpdateProductMutation,
} from "../../../redux/api/productAPI";

const ProductManagement = () => {
  const { id = "" } = useParams();
  const navigate = useNavigate();
  const { data, isLoading, isError } = useProductDetailsQuery(id);
  const [updateProduct, { isLoading: saving }] = useUpdateProductMutation();
  const [deleteProduct, { isLoading: deleting }] = useDeleteProductMutation();
  const [values, setValues] = useState<ProductFormValues>(emptyProductForm);
  const [tab, setTab] = useState<"details" | "variants" | "size">("details");

  const product = data?.product;
  useEffect(() => {
    if (product) {
      setValues({
        ...emptyProductForm,
        name: product.name,
        price: String(product.price),
        stock: String(product.stock),
        category: product.category,
        sku: product.sku ?? "",
        brand: product.brand ?? "",
        description: product.description ?? "",
        mrp: product.mrp != null ? String(product.mrp) : "",
        status: product.status ?? "ACTIVE",
        tags: (product.tags ?? []).join(", "),
        categoryId: product.categoryId ?? "",
        countryOfOrigin: product.countryOfOrigin ?? "",
        lowStockThreshold: product.lowStockThreshold != null ? String(product.lowStockThreshold) : "",
        specifications: product.specifications ?? [],
      });
    }
  }, [product]);

  useEffect(() => {
    if (isError) {
      toast.error("Product not found");
      navigate("/admin/product", { replace: true });
    }
  }, [isError, navigate]);

  if (isLoading || !product) return <Loader />;

  const save = async (e?: FormEvent) => {
    e?.preventDefault();
    const res = await updateProduct({ productId: id, formData: toFormData(values) });
    if ("error" in res) return toast.error(errorMessage(res.error));
    toast.success(res.data.message);
    setValues((v) => ({ ...v, photo: undefined, images: [] }));
  };

  const remove = async () => {
    if (!confirm(`Delete "${product.name}"? This cannot be undone.`)) return;
    const res = await deleteProduct(id);
    if ("error" in res) return toast.error(errorMessage(res.error));
    toast.success(res.data.message);
    navigate("/admin/product");
  };

  return (
    <DetailLayout
      parent={{ to: "/admin/product", label: "Products" }}
      title={product.name}
      subtitle={`ID ${product._id}`}
      actions={
        <>
          {tab === "details" && (
            <button form="product-form" type="submit" className="btn btn--primary" disabled={saving}>
              {saving ? "Saving…" : "Save"}
            </button>
          )}
          <button className="btn btn--danger" onClick={remove} disabled={deleting}>
            <LuTrash2 /> Delete
          </button>
        </>
      }
    >
      <div className="tabs" role="tablist">
        {(["details", "variants", "size"] as const)
          // With variants switched off for this store the editor would only fail to save; keep it for products that
          // already have variants so they stay visible.
          .filter((t) => t !== "variants" || featureOn("variants") || (product.variants?.items.length ?? 0) > 0)
          .map((t) => (
          <button
            key={t}
            role="tab"
            aria-selected={tab === t}
            className={tab === t ? "is-active" : ""}
            onClick={() => setTab(t)}
          >
            {t === "details"
              ? "Details"
              : t === "size"
                ? `Size guide${product.sizeChart ? " ✓" : ""}`
                : `Variants${product.variants?.items.length ? ` (${product.variants.items.length})` : ""}`}
          </button>
        ))}
      </div>
      {tab === "details" ? (
        <ProductForm
          values={values}
          onChange={setValues}
          onSubmit={save}
          currentPhoto={product.photo}
          currentImages={product.images}
          derived={(product.variants?.items.length ?? 0) > 0}
        />
      ) : tab === "variants" ? (
        <VariantEditor key={product._id} product={product} />
      ) : (
        <SizeChartEditor key={product._id} product={product} />
      )}
    </DetailLayout>
  );
};

export default ProductManagement;
