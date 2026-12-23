export function OnboardingHeader({
  signedIn,
  busy,
  signOut,
}: {
  signedIn: boolean
  busy: boolean
  signOut: () => Promise<void>
}) {
  return (
    <header className="mb-10 flex items-center justify-between gap-3">
      <div className="flex items-center gap-3">
        <span className="grid size-10 place-items-center rounded-lg bg-accent text-xl font-black text-ink">
          边
        </span>
        <span className="font-black tracking-wider">边线</span>
      </div>
      {signedIn && (
        <button className="secondary" disabled={busy} onClick={() => void signOut()}>
          退出登录
        </button>
      )}
    </header>
  )
}
