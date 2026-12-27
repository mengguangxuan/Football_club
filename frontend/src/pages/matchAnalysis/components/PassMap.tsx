import { PitchArrow } from './PitchArrow'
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
      <Pitch markers={[]} overlay={
        <svg className="absolute inset-0 size-full" viewBox="0 0 110 72" preserveAspectRatio="none" aria-label="传球路线">
          {ordered.map((p, i) => {
            const start = project(group(p.start), side)
            const end = project(group(p.finish), side)
            if (!start) return null
            const color = p.throughBall ? '#ffcd54' : '#e6f6ff'
            return (
              <g key={i} color={color} opacity={p.throughBall || passes.length <= 12 ? 1 : .6}>
                <circle cx={start.x * 1.1} cy={start.y * .72} r={p.throughBall ? 1.2 : .8} fill={color} />
                {end && <PitchArrow start={start} end={end} dashed={p.result !== 'Completed'}
                  width={p.throughBall ? .85 : .5} />}
              </g>
            )
          })}
        </svg>
      } />
      <p className="text-xs leading-5 text-muted">
        向右进攻 →　<span className="text-[#ffcd54]">金色直塞</span> · 实线成功 · 虚线未传成 · 无终点只标起点
        <br />
        {starts.length
          ? `出球位置 · 本方半场 ${own} · 对方半场 ${starts.length - own}（其中进攻三区 ${high}）`
          : '没有符合条件的传球位置'}
      </p>
    </>
  )
}
