export default function SignInLayout({ children }: LayoutProps<"/sign-in">) {
  return (
    <main>
      <p className="wordmark">TickGeek</p>
      {children}
    </main>
  );
}
