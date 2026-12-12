import { Empty, Pitch } from '../Visuals'

export function PlayerHeatmap({ name, heatmap }: { name: string; heatmap: number[][] }) {
  const cells = heatmap.flat()
  const samples = cells.reduce((sum, count) => sum + count, 0)
  const peak = Math.max(1, ...cells)

  return <figure className="min-w-0 space-y-2">
    <figcaption className="font-semibold">{name} · 活动热图</figcaption>
    {samples === 0 ? <Empty>没有该球员的站位记录。</Empty> : <>
      <Pitch markers={[]} overlay={
        <div className="absolute inset-0 grid"
          style={{ gridTemplateColumns: `repeat(${heatmap[0].length}, minmax(0, 1fr))` }}>
          {cells.map((count, index) => <span key={index} className="bg-amber-400"
            style={{ opacity: count ? 0.12 + 0.82 * Math.sqrt(count / peak) : 0 }} />)}
        </div>
      } />
      <p className="flex flex-wrap justify-between gap-1 text-xs text-muted">
        <span>{samples} 个站位样本</span>
        <span>颜色越亮，球员在该区域出现越多</span>
      </p>
    </>}
  </figure>
}
