import { ContinueMenu } from './ContinueMenu'
import { dateTime } from '@/ui/career/date'

export function DeskHeader({
  club,
  title,
  at,
  busy,
  signOut,
}: {
  club: string
  title: string
  at: string
  busy: boolean
  signOut: () => void
}) {
  return (
    <header className="flex flex-wrap items-center justify-between gap-3 border-b border-line bg-sidebar px-5 py-3.5 sm:px-8">
      <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-sm text-muted">
        <span>{club}</span>
        <span aria-hidden className="text-slate-600">
          /
        </span>
        <span className="font-semibold text-white">{title}</span>
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <time
          dateTime={at}
          className="rounded-lg border border-line bg-inset px-3 py-1.5 text-sm font-medium tabular-nums text-slate-200"
        >
          {dateTime(at)}
        </time>
        <ContinueMenu />
        <button type="button" className="secondary" disabled={busy} onClick={signOut}>
          退出登录
        </button>
      </div>
    </header>
  )
}

export function DeskHeading({
  seasonName,
  title,
  busy,
}: {
  seasonName: string
  title: string
  busy: boolean
}) {
  return (
    <div className="mb-5 flex min-h-15 flex-wrap items-end justify-between gap-3">
      <div>
        <p className="eyebrow">{seasonName}</p>
        <h1 className="mt-1.5 text-3xl font-black tracking-tight sm:text-[34px]">{title}</h1>
      </div>
      {busy && (
        <span
          role="status"
          className="rounded-full border border-line bg-panel px-3 py-1.5 text-sm text-accent"
        >
          正在同步…
        </span>
      )}
    </div>
  )
}
