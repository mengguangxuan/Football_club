import { Pitch } from '@/ui/pitch/Pitch'
import { project } from '../functions/pitch'
import { group, type Row } from '../functions/readReport'

export function PassMap({ passes, side }: { passes: Row[]; side: number }) {
  const starts = passes.flatMap(p => project(group(p.start), side) ?? [])
  const own = starts.filter(p => p.x < 50).length
  const high = starts.filter(p => p.x >= 200 / 3).length
  const ordered = [...passes].sort((a, b) => Number(!!a.throughBall) - Number(!!b.throughBall))
  return (
    <>
      {starts.length > 0 && (
        <p className="text-xs">
          出球位置 · 本方半场 {own} · 对方半场 {starts.length - own}（其中进攻三区 {high}）
        </p>
      )}
      <Pitch markers={[]} overlay={
        <svg className="absolute inset-0 size-full" viewBox="0 0 110 72" preserveAspectRatio="none" aria-label="传球路线">
          {ordered.map((p, i) => {
            const start = project(group(p.start), side)
            const end = project(group(p.finish), side)
            if (!start) return null
            const x = start.x * 1.1, y = start.y * .72
            const dx = end ? end.x * 1.1 - x : 0, dy = end ? end.y * .72 - y : 0
            const length = Math.hypot(dx, dy)
            const color = p.throughBall ? '#ffcd54' : '#e6f6ff'
            return (
              <g key={i} transform={`translate(${x} ${y}) rotate(${Math.atan2(dy, dx) * 180 / Math.PI})`}
                fill={color} opacity={p.throughBall ? 1 : .65}>
                <circle r={p.throughBall ? 1.3 : .8} />
                {length > 0 && <>
                  <line x2={length} stroke={color} strokeWidth={p.throughBall ? .8 : .45}
                    strokeDasharray={p.result === 'Completed' ? undefined : '1.5 1'} />
                  <path transform={`translate(${length} 0)`} d="M0 0 L-2.3 -1.2 V1.2 Z" />
                </>}
              </g>
            )
          })}
        </svg>
      } />
      <p className="text-xs text-muted">
        向右进攻 →　<span className="text-[#ffcd54]">金色直塞</span> · 实线成功 · 虚线未传成 · 无落点只标起点
      </p>
    </>
  )
}
