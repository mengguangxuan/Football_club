import type { Conditions } from '../functions/scene'

interface Props {
  conditions: Conditions
  players: Map<string, string>
  change: (patch: Partial<Conditions>) => void
}

function Choices<T extends string | null>({ label, value, options, choose }: {
  label: string
  value: T
  options: [T, string][]
  choose: (v: T) => void
}) {
  return (
    <fieldset className="min-w-0">
      <legend className="mb-1.5 text-xs font-semibold text-muted">{label}</legend>
      <div className="flex gap-1 rounded-xl bg-inset p-1">
        {options.map(([key, text]) => (
          <button key={text} type="button" aria-pressed={key === value} onClick={() => choose(key)}
            className={'min-h-9 flex-1 rounded-lg px-1 text-xs font-semibold sm:text-sm ' +
              (key === value ? 'bg-accent text-ink' : 'text-muted hover:bg-line hover:text-white')}>
            {text}
          </button>
        ))}
      </div>
    </fieldset>
  )
}

export function SceneControls({ conditions: c, players, change }: Props) {
  const own = c.side === 'Ours'
  return (
    <div className="space-y-3 px-5 pb-5">
      <Choices<Conditions['score']> label="本队比分" value={c.score} choose={(score) => change({ score })}
        options={[['Leading', '领先'], ['Level', '平局'], ['Trailing', '落后'], [null, '未知']]} />
      <Choices<Conditions['side']> label="球权" value={c.side} choose={(side) => change({ side })}
        options={[['Ours', '本方控球'], ['Theirs', '对方控球'], ['Disputed', '争抢中'], ['Unknown', '未知']]} />
      {(own || c.side === 'Theirs') && (
        <>
          <Choices<Conditions['phase']> label="攻防阶段" value={c.phase} choose={(phase) => change({ phase })}
            options={[['Transition', own ? '转换进攻' : '转换防守'], ['Settled', own ? '阵地进攻' : '阵地防守'], [null, '未知']]} />
          {own ? (
            <label className="block space-y-1.5 text-xs font-semibold text-muted">
              <span>假设持球人</span>
              <select className="field font-normal text-white" value={'Player' in c.holder ? 'id:' + c.holder.Player.id : 'InFlight' in c.holder ? 'flight' : 'unknown'}
                onChange={(e) => change({ holder: e.target.value === 'unknown' ? { Unknown: {} }
                  : e.target.value === 'flight' ? { InFlight: {} } : { Player: { id: e.target.value.slice(3) } } })}>
                <option value="unknown">持球人未知</option>
                <option value="flight">传球在途</option>
                {[...players].map(([id, name]) => <option key={id} value={'id:' + id}>{name}</option>)}
              </select>
            </label>
          ) : (
            <label className="block space-y-1.5 text-xs font-semibold text-muted">
              <span>对方持球状态</span>
              <select className="field font-normal text-white" value={String(c.confirmed)}
                onChange={(e) => change({ confirmed: e.target.value === 'null' ? null : e.target.value === 'true' })}>
                <option value="true">已确认持球人</option>
                <option value="false">无人持球</option>
                <option value="null">未知</option>
              </select>
            </label>
          )}
        </>
      )}
      <Choices<Conditions['lane']> label="球所在区域" value={c.lane} choose={(lane) => change({ lane })}
        options={[['Left', '左路'], ['Centre', '中路'], ['Right', '右路'], [null, '未知']]} />
    </div>
  )
}

export function DistanceControls({ conditions, players, change, selected, select }: Props & {
  selected: string
  select: (id: string) => void
}) {
  const distances = conditions.distances
  const entered = [...players.keys()].filter((id) => distances[id]?.trim())
  return (
    <div className="space-y-2 text-xs text-muted">
      <div className="flex items-center justify-between gap-2">
        <span>离球距离 · 留空表示未知</span>
        {entered.length > 0 && <button type="button" className="text-accent"
          onClick={() => change({ distances: {} })}>清空距离</button>}
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)_7rem] gap-2">
        <select aria-label="距离对应球员" className="field text-white" value={selected} disabled={!players.size}
          onChange={(e) => select(e.target.value)}>
          {[...players].map(([id, name]) => <option key={id} value={id}>{name}</option>)}
        </select>
        <label className="relative">
          <input aria-label="离球距离（米）" className="field pr-8 text-white" inputMode="decimal" disabled={!selected}
            value={distances[selected] ?? ''} placeholder="未知"
            onChange={(e) => change({ distances: { ...distances, [selected]: e.target.value } })} />
          <span className="absolute top-1/2 right-3 -translate-y-1/2">米</span>
        </label>
      </div>
      {entered.length > 0 && <div className="flex flex-wrap gap-1.5">
        {entered.map((id) => (
          <button key={id} className={'max-w-full truncate rounded-lg border bg-inset px-2 py-1 ' +
            (selected === id ? 'border-accent text-accent' : 'border-line text-white')}
            type="button" onClick={() => select(id)}>{players.get(id)} · {distances[id]} 米</button>
        ))}
      </div>}
    </div>
  )
}
