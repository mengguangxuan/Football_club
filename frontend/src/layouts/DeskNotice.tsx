import type { Notice } from './useWorldWrite'

export function DeskNotice({ notice, dismiss }: { notice: Notice; dismiss: () => void }) {
  return (
    <div
      role={notice.tone === 'error' ? 'alert' : 'status'}
      className={`mb-4 flex items-center justify-between gap-3 rounded-lg border px-4 py-2.5 text-sm ${notice.tone === 'error' ? 'border-[#55343b] bg-[#2c1d28] text-rose-action' : 'border-[#425738] bg-accent-soft text-accent'}`}
    >
      <span>{notice.message}</span>
      <button className="rounded px-1.5" type="button" aria-label="关闭提示" onClick={dismiss}>
        ×
      </button>
    </div>
  )
}
