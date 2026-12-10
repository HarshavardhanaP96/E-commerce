import { LuAlertCircle, LuArrowDown, LuArrowUp, LuPlus, LuX } from "react-icons/lu";
import { ProductSpec } from "../../types/types";
import { MAX_SPECS, MAX_SPEC_NAME, MAX_SPEC_VALUE, specErrors } from "./productFormData";

type Props = { rows: ProductSpec[]; onChange: (rows: ProductSpec[]) => void };

/** Repeatable Name/Value rows shown to shoppers on the product page's Specifications tab. */
const SpecificationsEditor = ({ rows, onChange }: Props) => {
  const errors = specErrors(rows);
  const edit = (i: number, patch: Partial<ProductSpec>) =>
    onChange(rows.map((r, j) => (j === i ? { ...r, ...patch } : r)));
  const move = (i: number, to: number) => {
    const next = [...rows];
    [next[i], next[to]] = [next[to], next[i]];
    onChange(next);
  };

  return (
    <fieldset className="span-2 spec-editor">
      <legend>Specifications</legend>
      <small className="field-help">
        Shown in order on the product page, after brand, SKU and category. Up to {MAX_SPECS} rows; blank rows are ignored.
      </small>
      {rows.map((row, i) => (
        <div key={i} className="spec-editor__row">
          <input
            value={row.name}
            onChange={(e) => edit(i, { name: e.target.value })}
            placeholder="Name, e.g. Material"
            maxLength={MAX_SPEC_NAME + 20}
            aria-label={`Specification ${i + 1} name`}
            aria-invalid={!!errors[i]}
          />
          <input
            value={row.value}
            onChange={(e) => edit(i, { value: e.target.value })}
            placeholder="Value, e.g. 100% cotton"
            maxLength={MAX_SPEC_VALUE + 50}
            aria-label={`Specification ${i + 1} value`}
            aria-invalid={!!errors[i]}
          />
          <span className="spec-editor__actions">
            <button type="button" className="icon-btn" onClick={() => move(i, i - 1)} disabled={i === 0} aria-label={`Move specification ${i + 1} up`}>
              <LuArrowUp />
            </button>
            <button type="button" className="icon-btn" onClick={() => move(i, i + 1)} disabled={i === rows.length - 1} aria-label={`Move specification ${i + 1} down`}>
              <LuArrowDown />
            </button>
            <button type="button" className="icon-btn" onClick={() => onChange(rows.filter((_, j) => j !== i))} aria-label={`Remove specification ${i + 1}`}>
              <LuX />
            </button>
          </span>
          {errors[i] && (
            <p className="field-error spec-editor__error" role="alert">
              <LuAlertCircle aria-hidden /> {errors[i]}
            </p>
          )}
        </div>
      ))}
      <button type="button" className="btn" onClick={() => onChange([...rows, { name: "", value: "" }])} disabled={rows.length >= MAX_SPECS}>
        <LuPlus /> Add row
      </button>
    </fieldset>
  );
};

export default SpecificationsEditor;
