import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'

export function BehindPair({ roster, lineup, pair, onChange }: {
  roster: Athlete[]
  lineup?: Lineup
  pair: { passer: string; runner: string }
  onChange: (pair: { passer: string; runner: string }) => void
}) {
  const starters = new Set(lineup?.starters.map((item) => item.athleteId))
  const choices = roster.filter((a) => !a.profile.positions.some(
    (p) => p.position === 'Goalkeeper',
  ))
  const enabled = !!(pair.passer || pair.runner)
  return (
    <fieldset className="space-y-3 border-t border-current/10 pt-4 text-sm">
      <div className="flex items-center justify-between">
        <span className="font-semibold">直塞打身后 · 狗叼飞盘</span>
        {enabled && <button type="button" onClick={() => onChange({ passer: '', runner: '' })}>清除组合</button>}
      </div>
      <div className="grid grid-cols-2 gap-3">
        {(['passer', 'runner'] as const).map((key) => (
          <label key={key} className="min-w-0">
            {key === 'passer' ? '传球人' : '前插球员'}
            <select className="mt-1 w-full" value={pair[key]}
              onChange={(e) => onChange({ ...pair, [key]: e.target.value })}>
              <option value="">请选择球员</option>
              {pair[key] && !choices.some((a) => a.id === pair[key]) && (
                <option value={pair[key]} disabled>球员已离队</option>
              )}
              {choices.map(({ id, profile }) => (
                <option key={id} value={id} disabled={id === pair[key === 'runner' ? 'passer' : 'runner']}>
                  {profile.name}{starters.has(id) ? ' · 首发' : ''}
                </option>
              ))}
            </select>
          </label>
        ))}
      </div>
      <p className="text-muted">
        传球人多尝试直塞。他持球时，前插球员会寻找防线身后的空当。
        {enabled && (!pair.passer || !pair.runner) ? '请选择两名球员，或清除组合。'
          : enabled && lineup && (!starters.has(pair.passer) || !starters.has(pair.runner))
            ? '两人同时在场时才能打出配合。' : ''}
      </p>
    </fieldset>
  )
}
