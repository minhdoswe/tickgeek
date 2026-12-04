import ClientCodeScreen from "@/components/auth/ClientCodeScreen";
import FreshOnVisit from "@/components/auth/FreshOnVisit";

export default function SignInCodePage() {
  return (
    <>
      <h1>Enter your code</h1>
      <FreshOnVisit>
        <ClientCodeScreen />
      </FreshOnVisit>
    </>
  );
}
