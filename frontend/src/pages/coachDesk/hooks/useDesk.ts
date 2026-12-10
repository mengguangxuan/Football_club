import { useEffect, useState } from 'react'
import { GetStandingsApi } from '../../../apis/career/GetStandingsApi'
import type { CareerSnapshot, Standing } from '../../../apis/career/objects/career'
import type { Lineup } from '../../../apis/matches/objects/match'
import { advanceCalendar } from '../functions/calendar'
import { clubGames, currentTactic, defaultLineup, live, managedTeam, played, squadOf, teamName } from '../functions/football'
import type { DeskPage, Run } from '../objects/desk'

export function useDesk(snapshot: CareerSnapshot, worldId: string, run: Run) {
  const [page, setPage] = useState<DeskPage>('overview')
  const [draft, setDraft] = useState<{ key: string; lineup: Lineup } | null>(null)
  const [table, setTable] = useState<{ key: string; rows: Standing[] | null } | null>(null)
  const { state, revision } = snapshot
  const team = managedTeam(state)
  const club = teamName(state, team)
  const roster = squadOf(state, team)
  const games = clubGames(state, team)
  const fixture = games.find(live) ?? games.find(match => !played(match))
  const tactic = currentTactic(state)
  const season = state.seasons.find(entry => entry.id === fixture?.seasonId) ?? state.seasons.at(-1)
  const seasonId = season?.id
  const standingsKey = season ? season.id + ':' + revision : ''
  const draftKey = team + ':' + (fixture?.id ?? '') + ':' + roster.map(player => player.id).join(',')
  const lineup = tactic ? (draft?.key === draftKey ? draft.lineup : defaultLineup(tactic, roster, state.at)) : undefined

  useEffect(() => {
    if (seasonId === undefined) return
    let current = true
    void new GetStandingsApi({ worldId, seasonId, revision }).send().then(
      rows => { if (current) setTable({ key: standingsKey, rows }) },
      () => { if (current) setTable({ key: standingsKey, rows: null }) },
    )
    return () => { current = false }
  }, [worldId, seasonId, standingsKey, revision])

  function navigate(section: DeskPage) {
    setPage(section)
    window.scrollTo({ top: 0, behavior: 'instant' })
  }

  async function advance() {
    if (!fixture) return
    if (live(fixture) || fixture.kickoff <= state.at) {
      navigate('match')
      return
    }
    const ok = await run(send => advanceCalendar(state, team, fixture.kickoff, send), '已推进至开球时间。')
    if (ok) navigate('match')
  }

  return {
    state, page, team, club, roster, fixture, tactic, season, lineup, navigate, advance,
    standings: table?.key === standingsKey ? table.rows : null,
    standingsError: !season || (table?.key === standingsKey && table.rows === null),
    changeLineup: (value: Lineup) => setDraft({ key: draftKey, lineup: value }),
  }
}
