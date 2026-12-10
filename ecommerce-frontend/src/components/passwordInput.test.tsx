// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, click, render } from "../test/dom";
import PasswordInput from "./passwordInput";

afterEach(cleanup);

const input = () => document.querySelector<HTMLInputElement>("input")!;
const toggle = () => document.querySelector<HTMLButtonElement>("button")!;

describe("PasswordInput", () => {
  it("hides the password until the shopper asks to see it, then hides it again", async () => {
    await render(<PasswordInput id="pw" value="secret" onChange={vi.fn()} autoComplete="current-password" />);
    expect(input().type).toBe("password");
    expect(toggle().type).toBe("button");
    expect(toggle().getAttribute("aria-label")).toBe("Show password");
    expect(toggle().getAttribute("aria-pressed")).toBe("false");

    await click(toggle());
    expect(input().type).toBe("text");
    expect(toggle().getAttribute("aria-label")).toBe("Hide password");
    expect(toggle().getAttribute("aria-pressed")).toBe("true");

    await click(toggle());
    expect(input().type).toBe("password");
  });

  it("passes every input attribute through", async () => {
    await render(<PasswordInput id="pw" value="" onChange={vi.fn()} minLength={8} maxLength={72} required />);
    expect(input().id).toBe("pw");
    expect(input().minLength).toBe(8);
    expect(input().maxLength).toBe(72);
    expect(input().required).toBe(true);
    expect(toggle().getAttribute("aria-controls")).toBe("pw");
  });
});
