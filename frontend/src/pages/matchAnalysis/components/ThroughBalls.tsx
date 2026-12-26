import { percentage } from '../functions/metrics'
import { throughBalls } from '../functions/throughBalls'
import type { Row } from '../functions/readReport'

export function ThroughBalls({ movement, passer, name }: {
  movement: Row
  passer?: number
  name: (index: number) => string
}) {
  const data = throughBalls(movement, passer)
  if (!data) return <p className="text-muted">直塞 · 本场未采集</p>
  return (
    <div className="space-y-2 rounded-lg border border-line p-3 tabular-nums">
      <div className="flex flex-wrap items-baseline gap-x-3">
        <strong>直塞</strong>
        <b className="text-lg text-accent">{data.completed} / {data.attempts.length}</b>
        <span>成功 / 尝试</span>
        <span>成功率 {percentage(data.success)}</span>
      </div>
      <p>创造射门 {data.shots} · 助攻 {data.assists}</p>
      {data.unresolved > 0 && <p>未决 {data.unresolved} 次，未计入成功率</p>}
      {data.targets.size > 0 && (
        <div className="space-y-1 border-t border-line pt-2">
          <p className="text-xs text-muted">目标球员 · 本人接到 / 传向次数</p>
          {[...data.targets].sort((a, b) => b[1].attempts - a[1].attempts).map(([id, t]) => (
            <div key={id} className="flex items-center gap-3">
              <span>{name(id)}</span>
              <span className="ml-auto h-1.5 w-1/3 overflow-hidden rounded bg-white/15">
                <span className="block h-full bg-accent" style={{ width: 100 * t.received / t.attempts + '%' }} />
              </span>
              <b>{t.received} / {t.attempts}</b>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
