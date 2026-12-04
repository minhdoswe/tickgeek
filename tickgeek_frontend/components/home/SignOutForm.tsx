/**
 * A plain HTML form, not a Server Action: the browser does a full page load to /sign-in, which
 * clears every page Next.js keeps hidden (Next.js docs: guides/preserving-ui-state, "State and
 * authentication").
 */
export default function SignOutForm() {
  return (
    <form method="post" action="/auth/sign-out">
      <button type="submit">Sign out</button>
    </form>
  );
}
