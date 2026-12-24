import { priceLabel } from '../functions/valuation'
import { useState } from 'react'
import { abilityLabels } from '@/ui/career/abilityLabels'
import { points, positions, type Metric, type Player } from '../functions/market'

const keys = Object.keys(abilityLabels) as Metric[]
const highlights: Metric[] = ['physical_velocity', 'physical_stamina', 'technical_shortpass',
  'technical_dribble', 'technical_shot', 'technical_standingtackle', 'mental_defensivepositioning', 'mental_vision']

export function Comparison({ player, choices }: { player: Player; choices: Player[] }) {
  const [id, setId] = useState(choices[0]?.id)
  const [all, expand] = useState(false)
  const other = choices.find(p => p.id === id)
  return <div className="mt-5 border-t border-line pt-4">
    <label className="text-sm font-bold">与队内球员对比
      <select className="field my-3 font-normal" value={id} disabled={!choices.length} onChange={e => setId(e.target.value)}>
        {!choices.length && <option>暂无其他球员</option>}
        {choices.map(p => <option key={p.id} value={p.id}>{p.profile.name} · {positions(p)} · {priceLabel(p.id)}</option>)}
      </select>
    </label>
    <div className="mb-3 flex justify-between gap-3 text-xs">
      <span className="truncate text-accent">● {player.profile.name}</span>
      {other && <span className="truncate text-sky-300">● {other.profile.name}</span>}
    </div>
    {(all ? keys : highlights).map(k => {
      const a = points(player, k)
      const b = other && points(other, k)
      return <div key={k} className="mb-2 grid grid-cols-[5rem_2ch_1fr_2ch] items-center gap-3 text-xs tabular-nums">
        <span className="text-muted">{abilityLabels[k]}</span>
        <span className="text-accent">{a}</span>
        <div className="space-y-1">
          <div className="bg-inset"><div className="h-1 rounded bg-accent" style={{ width: a + '%' }} /></div>
          {other && <div className="bg-inset"><div className="h-1 rounded bg-sky-300" style={{ width: b + '%' }} /></div>}
        </div>
        <span className="text-sky-300">{b}</span>
      </div>
    })}
    <button className="mt-2 text-sm text-accent" aria-expanded={all} onClick={() => expand(!all)}>
      {all ? '收起' : '查看全部 22 项能力'}</button>
    <p className="mt-2 text-xs text-muted">* 当前引擎尚未使用</p>
  </div>
}
