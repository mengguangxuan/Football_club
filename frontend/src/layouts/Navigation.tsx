import { Crest } from '@/ui/club/Crest'
import type { DeskPage } from '@/navigation'

const nav: { page: DeskPage; label: string; glyph: string }[] = [
  { page: 'overview', label: '教练总览', glyph: '◫' },
  { page: 'match', label: '比赛中心', glyph: '◉' },
  { page: 'squad', label: '一线队', glyph: '♟' },
  { page: 'transfers', label: '转会中心', glyph: '⇄' },
  { page: 'tactics', label: '战术设置', glyph: '⊞' },
  { page: 'training', label: '训练日程', glyph: '▤' },
  { page: 'room', label: '更衣室', glyph: '◔' },
]

export const pageTitles = Object.fromEntries(nav.map((entry) => [entry.page, entry.label])) as Record<
  DeskPage,
  string
>

export function Navigation({
  club,
  teamId,
  page,
  onNavigate,
}: {
  club: string
  teamId: string
  page: DeskPage
  onNavigate: (page: DeskPage) => void
}) {
  return (
    <aside className="flex min-w-0 flex-col border-b border-line bg-sidebar md:sticky md:top-0 md:h-dvh md:border-r md:border-b-0">
      <div className="flex items-center gap-3 px-5 py-4 md:py-7">
        <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-accent text-lg font-black text-ink">
          边
        </span>
        <div>
          <div className="text-lg font-black tracking-wide">边线</div>
          <div className="text-[12px] tracking-[0.2em] text-muted">TOUCHLINE</div>
        </div>
      </div>
      <div className="mx-4 mb-6 hidden items-center gap-3 rounded-xl border border-line bg-panel p-2.5 md:flex">
        <Crest id={teamId} />
        <div className="min-w-0">
          <div className="truncate text-sm font-bold">{club}</div>
          <div className="mt-1 text-xs text-muted">一线队 · 主教练</div>
        </div>
      </div>
      <nav
        aria-label="主导航"
        className="flex gap-1 overflow-x-auto px-3 pb-3 md:flex-col md:overflow-visible"
      >
        {nav.map((item) => (
          <button
            key={item.page}
            type="button"
            aria-current={page === item.page ? 'page' : undefined}
            onClick={() => onNavigate(item.page)}
            className={`flex items-center gap-3 rounded-lg border px-3.5 py-2.5 text-left text-sm font-semibold whitespace-nowrap transition ${page === item.page ? 'border-[#425738] bg-accent-soft text-accent' : 'border-transparent text-muted hover:bg-panel hover:text-white'}`}
          >
            <span aria-hidden className="inline-grid w-5 place-items-center text-lg leading-none">
              {item.glyph}
            </span>
            {item.label}
          </button>
        ))}
      </nav>
      <div className="mt-auto hidden items-center gap-3 border-t border-line px-5 py-5 md:flex">
        <span className="size-2 rounded-full bg-accent" aria-hidden />
        <span className="text-sm text-muted">本地执教存档</span>
      </div>
    </aside>
  )
}
