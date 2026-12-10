import { requestCodeAction, type CodeRequestState } from "@/action/authAction";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";

/** Sends a code request from the browser. A call that fails outright gets the generic error. */
export async function sendCodeRequest(email: string): Promise<CodeRequestState> {
  try {
    return await requestCodeAction(email);
  } catch {
    return { error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } };
  }
}
