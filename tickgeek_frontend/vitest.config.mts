import { fileURLToPath } from "node:url";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

const MINIMUM_LINE_COVERAGE = 80;

/** Files held to the coverage bar: those added or changed by openspec change add-resend-code. */
const COVERED_FILES = [
  "action/authAction.ts",
  "action/formState.ts",
  "components/auth/CodeForm.tsx",
  "components/auth/CodeScreen.tsx",
  "components/auth/EmailForm.tsx",
  "components/auth/ResendCode.tsx",
  "components/auth/useCodeScreenSession.ts",
  "components/auth/useResendCountdown.ts",
  "lib/auth/resendSession.ts",
  "lib/auth/sendCodeRequest.ts",
  "lib/auth/signInSession.ts",
];

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: { "@": fileURLToPath(new URL(".", import.meta.url)) },
  },
  test: {
    environment: "jsdom",
    include: ["**/*.test.{ts,tsx}"],
    exclude: ["node_modules/**", ".next/**"],
    restoreMocks: true,
    coverage: {
      provider: "v8",
      include: ["action/**", "components/**", "lib/**"],
      reporter: ["text"],
      thresholds: Object.fromEntries(COVERED_FILES.map((file) => [file, { lines: MINIMUM_LINE_COVERAGE }])),
    },
  },
});
