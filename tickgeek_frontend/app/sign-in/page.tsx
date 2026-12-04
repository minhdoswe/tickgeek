import EmailForm from "@/components/auth/EmailForm";
import FreshOnVisit from "@/components/auth/FreshOnVisit";

export default function SignInPage() {
  return (
    <>
      <h1>Sign in or create an account</h1>
      <FreshOnVisit>
        <EmailForm />
      </FreshOnVisit>
    </>
  );
}
