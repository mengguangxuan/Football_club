import { GetPlayerRequestsApi } from '@/apis/dressingroom/GetPlayerRequestsApi'
import { Overview } from './components/Overview'
import { GetStandingsApi } from '@/apis/competition/GetStandingsApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { GetTrainingSessionsApi } from '@/apis/training/GetTrainingSessionsApi'
import { live } from '@/ui/career/matches'
import { useCareer, read } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import { navigate } from '@/navigation'
export function CoachDesk() {
  const { at, team, busy, run, draft } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const r = read(at)
    const [teams, fixtures, selection, training, requests] = await Promise.all([
      new GetTeamsApi(r).send(),
      fixturesAt(at, team),
      selectionAt(at, team),
      new GetTrainingSessionsApi({ ...r, teamId: team }).send(),
      new GetPlayerRequestsApi({ ...r, teamId: team }).send(),
    ])
    const standings = fixtures.season
      ? await new GetStandingsApi({ ...r, seasonId: fixtures.season.id }).send().catch(() => null)
      : []
    return { ...fixtures, ...selection, teams, training, standings, requests }
  })
  return (
    <QueryView query={query}>
      {(data) => {
        const { fixture, squad, roster, tactic } = data
        const advance = () => {
          if (!fixture || live(fixture) || Date.parse(fixture.kickoff) <= Date.parse(at.instant))
            return navigate('match')
          void run((send) => advanceCalendar(at, team, { until: fixture.kickoff }, send), '已推进到开球时间。')
        }
        return (
          <Overview
            {...data}
            now={at.instant}
            team={team}
            navigate={navigate}
            busy={busy}
            onContinue={advance}
            standingsError={!data.standings}
            lineup={draft(team, fixture, roster, squad.available, tactic).lineup}
          />
        )
      }}
    </QueryView>
  )
}
