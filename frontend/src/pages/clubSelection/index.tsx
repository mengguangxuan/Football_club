import type { ClubLeague } from '@/objects/accounts/ClubLeague'
import type { ClubOption } from '@/objects/accounts/apiTypes/ClubOption'
import { useState } from 'react'
import { ambitionNames, leagueNames } from './labels'
import { Crest } from '@/ui/club/Crest'

export function ClubSelection({
  clubs,
  busy,
  choose,
}: {
  clubs: ClubOption[]
  busy: boolean
  choose: (id: string) => Promise<void>
}) {
  const openLeagues = new Set(clubs.filter((club) => club.available).map((club) => club.league))
  const leagues = Object.keys(leagueNames) as ClubLeague[]
  const [league, setLeague] = useState<ClubLeague>(
    () => leagues.find((value) => openLeagues.has(value)) ?? 'PremierLeague',
  )
  const [selected, setSelected] = useState('')
  const current = clubs.find((club) => club.id === selected && club.league === league && club.available)
  return (
    <section>
      <h1 className="text-3xl font-black">选择执教俱乐部</h1>
      <div className="my-6 flex flex-wrap gap-2" aria-label="联赛">
        {leagues.map((value) => (
          <button
            key={value}
            type="button"
            aria-pressed={league === value}
            disabled={busy}
            className={league === value ? 'primary' : 'secondary'}
            onClick={() => {
              setLeague(value)
              setSelected('')
            }}
          >
            {leagueNames[value]}
            {openLeagues.has(value) ? '' : ' · 暂未开放'}
          </button>
        ))}
      </div>
      {openLeagues.has(league) ? (
        <>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {clubs
              .filter((club) => club.league === league)
              .map((club) => (
                <button
                  key={club.id}
                  type="button"
                  aria-pressed={selected === club.id}
                  disabled={busy || !club.available}
                  className={`panel flex items-center gap-3 p-4 text-left transition enabled:hover:border-accent disabled:opacity-60 ${selected === club.id ? 'border-accent bg-accent-soft' : ''}`}
                  onClick={() => setSelected(club.id)}
                >
                  <Crest id={club.id} />
                  <span>
                    <span className="block font-semibold">{club.name}</span>
                    <span className="text-sm text-muted">
                      {club.available ? ambitionNames[club.ambition] : '球队暂未开放'}
                    </span>
                  </span>
                </button>
              ))}
          </div>
          <button
            className="primary mt-6"
            type="button"
            disabled={busy || !current}
            onClick={() => current && void choose(current.id)}
          >
            {busy ? '正在创建…' : current ? '开始执教' + current.name : '选择球队后开始执教'}
          </button>
        </>
      ) : (
        <p role="status" className="panel p-5">
          {leagueNames[league]}暂未开放，缺少开局数据。
        </p>
      )}
    </section>
  )
}
