"use client";

import { useRef, useState, type ChangeEvent, type ClipboardEvent, type KeyboardEvent } from "react";

export const CODE_LENGTH = 6;
const DIGIT = /^[0-9]$/;
const NON_DIGITS = /\D/g;
const EMPTY_DIGITS: string[] = Array.from({ length: CODE_LENGTH }, () => "");

type Props = { onChange?: () => void };

/**
 * Six one-digit boxes. The joined digits are submitted as the `code` field
 * (specs/003-validate-code/research.md R12).
 */
export default function CodeInput({ onChange }: Props) {
  const [digits, setDigits] = useState<string[]>(EMPTY_DIGITS);
  const boxes = useRef<(HTMLInputElement | null)[]>([]);

  function update(next: string[], focusIndex: number) {
    setDigits(next);
    onChange?.();
    boxes.current[focusIndex]?.focus();
  }

  function fill(index: number, digit: string) {
    const next = digits.with(index, digit);
    update(next, Math.min(index + 1, CODE_LENGTH - 1));
  }

  function handleChange(index: number, event: ChangeEvent<HTMLInputElement>) {
    const value = event.target.value;
    if (value === "") {
      update(digits.with(index, ""), index);
    } else if (DIGIT.test(value)) {
      fill(index, value);
    }
  }

  function handleKeyDown(index: number, event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Backspace" && digits[index] === "" && index > 0) {
      event.preventDefault();
      boxes.current[index - 1]?.focus();
    } else if (DIGIT.test(event.key) && digits[index] !== "") {
      // A full box ignores typing because of maxLength, so replace its digit here.
      event.preventDefault();
      fill(index, event.key);
    }
  }

  function handlePaste(event: ClipboardEvent<HTMLInputElement>) {
    event.preventDefault();
    const pasted = event.clipboardData.getData("text").replace(NON_DIGITS, "").slice(0, CODE_LENGTH);
    if (pasted) {
      update(EMPTY_DIGITS.map((_, i) => pasted[i] ?? ""), pasted.length - 1);
    }
  }

  return (
    <div className="code-boxes">
      {digits.map((digit, index) => (
        <input
          key={index}
          ref={(element) => {
            boxes.current[index] = element;
          }}
          value={digit}
          inputMode="numeric"
          maxLength={1}
          aria-label={`Digit ${index + 1} of ${CODE_LENGTH}`}
          autoComplete={index === 0 ? "one-time-code" : "off"}
          autoFocus={index === 0}
          onChange={(event) => handleChange(index, event)}
          onKeyDown={(event) => handleKeyDown(index, event)}
          onPaste={handlePaste}
        />
      ))}
      <input type="hidden" name="code" value={digits.join("")} />
    </div>
  );
}
