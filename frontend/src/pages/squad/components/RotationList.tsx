import { Fragment, useState } from 'react'
import type { RotationPlayer } from '@/objects/squad/apiTypes/RotationPlayer'
import { shirtName, type SquadPlayer } from '@/ui/career/players'
import { duration, sampleSize } from '../functions/rotation'
import { RotationDetails } from './RotationDetails'

type Props = {
  rows: RotationPlayer[]
  ids: string[]
  roster: SquadPlayer[]
  days: number
  toggle: (id: string) => void
}

export function RotationList({ rows, ids, roster, days, toggle }: Props) {
  const [selected, select] = useState('')
  if (!rows.length) return <p>当前没有在队球员。</p>
  const games = sampleSize(rows[0]) + rows[0].missing + rows[0].outsideSquad
  const max = Math.max(1, ...rows.map(r => r.playedMs))
  return (
    <>
      <p className="text-xs text-muted">{games ? '已结束 ' + games + ' 场 · 横条按本队最高出场时间比较' : '这段时间没有已结束的比赛。仍可查看当前体能和队籍。'}</p>
      <div className="max-h-[32rem] divide-y divide-line overflow-y-auto">
        {rows.map(row => {
          const id = row.athleteId
          const name = shirtName(roster, id)
          const checked = ids.includes(id)
          const open = id === selected
          return (
            <Fragment key={id}>
              <div className="flex items-center gap-2 py-2 pr-1">
                <input type="checkbox" className="size-4 shrink-0 accent-accent" aria-label={'比较 ' + name}
                  checked={checked} disabled={!checked && ids.length >= 11} onChange={() => toggle(id)} />
                <button type="button" aria-expanded={open} onClick={() => select(open ? '' : id)}
                  className="grid min-w-0 flex-1 items-center gap-x-4 gap-y-1 rounded-lg p-2 text-left hover:bg-inset sm:grid-cols-[1.2fr_1fr_1fr]">
                  <span className="font-semibold wrap-anywhere">{name} <span className="text-accent">{open ? '−' : '+'}</span></span>
                  <span>
                    <strong className="tabular-nums">{sampleSize(row) ? duration(row.playedMs) : '无可核实记录'}</strong>
                    <span className="mt-1 block h-1 rounded bg-inset">
                      <span className="block h-1 rounded bg-accent" style={{ width: (row.playedMs / max) * 100 + '%' }} />
                    </span>
                  </span>
                  <span className={row.available ? 'text-muted' : 'text-amber-300'}>
                    体能 {row.condition.fitness} · {row.available ? '当前可用' : '暂不可用'}
                  </span>
                  <span className="text-xs leading-5 text-muted sm:col-span-3">
                    首发 {row.starts} · 替补登场 {row.substituteEntries} · 替补未上 {row.unused} · 未报名 {row.notRegistered}
                    {row.missing > 0 && ' · 缺记录 ' + row.missing}
                    {row.outsideSquad > 0 && ' · 未在队 ' + row.outsideSquad}
                  </span>
                </button>
              </div>
              {open && <RotationDetails id={id} days={days} />}
            </Fragment>
          )
        })}
      </div>
    </>
  )
}
