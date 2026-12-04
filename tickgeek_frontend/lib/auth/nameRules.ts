/**
 * The name checks the browser can make before sending: empty and too long. The backend's NameRules
 * stays the source of truth; these messages must match it (specs/004-complete-registration/research.md R9).
 */
export type NameBox = "first" | "last";

/** Matches tickgeek.auth.registration.name-max-length in the backend. */
export const NAME_MAX_LENGTH = 50;

const MISSING_MESSAGE: Record<NameBox, string> = {
  first: "Enter your first name.",
  last: "Enter your last name.",
};
const TOO_LONG_MESSAGE = `Use ${NAME_MAX_LENGTH} characters or fewer.`;
const graphemes = new Intl.Segmenter(undefined, { granularity: "grapheme" });

/** The name as the backend cleans it: NFC, whitespace runs shrunk to one space, ends trimmed. */
function cleanName(value: string): string {
  return value.normalize("NFC").replace(/\s+/gu, " ").trim();
}

/** Characters as people see them, as the backend counts them. */
function visibleLength(value: string): number {
  return Array.from(graphemes.segment(value)).length;
}

export function nameProblem(value: string, box: NameBox): string | undefined {
  const name = cleanName(value);
  if (!name) {
    return MISSING_MESSAGE[box];
  }
  return visibleLength(name) > NAME_MAX_LENGTH ? TOO_LONG_MESSAGE : undefined;
}
