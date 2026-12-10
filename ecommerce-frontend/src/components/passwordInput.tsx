import { InputHTMLAttributes, useState } from "react";
import { PiEye, PiEyeSlash } from "react-icons/pi";

/** A password field with a show/hide button; every other input attribute passes through. */
const PasswordInput = (props: Omit<InputHTMLAttributes<HTMLInputElement>, "type">) => {
  const [shown, setShown] = useState(false);
  return (
    <span className="password-input">
      <input {...props} type={shown ? "text" : "password"} />
      <button
        type="button"
        className="password-input__toggle"
        aria-label={shown ? "Hide password" : "Show password"}
        aria-pressed={shown}
        aria-controls={props.id}
        onClick={() => setShown((s) => !s)}
      >
        {shown ? <PiEyeSlash aria-hidden /> : <PiEye aria-hidden />}
      </button>
    </span>
  );
};

export default PasswordInput;
