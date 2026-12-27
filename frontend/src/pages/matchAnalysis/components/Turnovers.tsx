import { label, matchClock, causes } from '../functions/labels'
import { useState } from 'react'
import { display, group, rows, type Row } from '../functions/readReport'
import { filterLosses } from '../functions/filterLosses'

export function Turnovers({
  movement,
  opp,
  side,
  name,
  shotsOnly,
}: {
  movement: Row
  opp: Row
  side: number
  name: (index: unknown, s?: number) => string
  shotsOnly: boolean
}) {
  const [cause, setCause] = useState(''),
    [area, setArea] = useState(''),
    [result, setResult] = useState(shotsOnly ? 'shotsAgainst' : '')
  const [selected, select] = useState<Row>()
  const losses = filterLosses(movement, side, { cause, area, result })
  const loss = selected && losses.includes(selected) ? selected : losses[0]
  const linked = loss ? rows(opp.shotAttempts).filter((a) => a.phaseIndex === loss.opponentPhase) : []
  return (
    <section className="panel space-y-4 p-5 lg:col-span-2">
      <h3>失权后续 · 全场反击 {display(movement.counterAttacks)} 次</h3>
      <div className="grid gap-2 sm:grid-cols-3">
        <select
          aria-label="失权原因"
          className="field"
          value={cause}
          onChange={(e) => setCause(e.target.value)}
        >
          <option value="">全部原因</option>
          {Object.keys(causes).map((x) => (
            <option key={x} value={x}>
              {label(x)}
            </option>
          ))}
        </select>
        <select
          aria-label="失权区域"
          className="field"
          value={area}
          onChange={(e) => setArea(e.target.value)}
        >
          <option value="">全部区域</option>
          {['前场', '中场', '后场'].map((x) => (
            <option key={x}>{x}</option>
          ))}
        </select>
        <select
          aria-label="后续结果"
          className="field"
          value={result}
          onChange={(e) => setResult(e.target.value)}
        >
          <option value="">全部后果</option>
          <option value="shotsAgainst">对手射门</option>
          <option value="counterAttack">反击</option>
          <option value="goalAgainst">失球</option>
        </select>
      </div>
      {loss ? (
        <div className="grid gap-4 text-sm sm:grid-cols-2">
          <div className="max-h-80 overflow-auto">
            {losses.map((t, i) => (
              <button
                className="block w-full border-b border-line py-2 text-left aria-pressed:text-accent"
                key={i}
                aria-pressed={t === loss}
                onClick={() => select(t)}
              >
                {matchClock(group(t.loss).matchMs)} · {name(t.lostBy)} · {label(t.cause)} ·{' '}
                {display(t.shotsAgainst)} 脚 {t.counterAttack ? '反击' : ''} {t.goalAgainst ? '失球' : ''}
              </button>
            ))}
          </div>
          <div className="space-y-2 rounded-lg bg-inset p-4" aria-live="polite">
            <p>{matchClock(group(loss.loss).matchMs)} · 失权 {name(loss.lostBy)} · {label(loss.cause)}</p>
            <p>{matchClock(group(loss.recovery).matchMs)} · 夺回 {name(loss.recoveredBy, 1 - side)}</p>
            {linked.map((a, i) => (
              <p key={i}>
                {matchClock(group(a.start).matchMs)} · 射门 {name(a.shooter, 1 - side)} · {label(a.result)}
              </p>
            ))}
          </div>
        </div>
      ) : (
        <p>没有符合条件的失权记录。</p>
      )}
    </section>
  )
}
