import { ApiError } from '../../../apis/ApiMessage'
import { type Account, type ClubEntry, leagueNames } from '../../../apis/accounts/objects/account'
import { AddSeasonApi } from '../../../apis/football/AddSeasonApi'
import { AdvanceWorldApi } from '../../../apis/football/AdvanceWorldApi'
import { CreateWorldApi } from '../../../apis/football/CreateWorldApi'
import { GetWorldApi } from '../../../apis/football/GetWorldApi'
import { ResolveMatchSummaryApi } from '../../../apis/football/ResolveMatchSummaryApi'
import { SaveTacticApi } from '../../../apis/football/SaveTacticApi'
import { ScheduleMatchApi } from '../../../apis/football/ScheduleMatchApi'
import { ScheduleTrainingApi } from '../../../apis/football/ScheduleTrainingApi'
import { StartImportedCareerApi } from '../../../apis/football/StartImportedCareerApi'
import type { CareerSetup, CareerSnapshot, Season } from '../../../apis/football/objects/career'
import type { FormationSlot, Tactic } from '../../../apis/football/objects/match'
import type { Athlete, Position, Team } from '../../../apis/football/objects/squad'
import type { Command } from '../objects/desk'

export const clubTacticId = 'club-match-plan'
export const opponentTacticId = 'opponent-match-plan'
const opening = '2026-08-15T08:00:00Z'
const present = '2026-08-28T08:00:00Z'
const names = [
  '陈一凡', '许文川', '江北辰', '韩承礼', '肖嘉树', '方远航', '何亦松', '陆星野',
  '宋予安', '顾云舟', '程越', '周澈', '梁丰', '沈清和', '白言',
]
const opponentSurnames = [['林', '崔', '段', '秦'], ['袁', '叶', '谢', '田'], ['夏', '黄', '王', '蒋']]
const otherNames = ['星泽', '修远', '云川', '景澄', '思远', '亦明', '寻', '子林', '青', '牧', '镜川', '青禾', '思源', '书彦', '云']
const slotData: [string, Position, number, number, number, number][] = [
  ['GK', 'Goalkeeper', 8, 50, 7, 50],
  ['LB', 'FullBack', 35, 14, 25, 16], ['LCB', 'CentreBack', 25, 36, 25, 38],
  ['RCB', 'CentreBack', 25, 64, 25, 62], ['RB', 'FullBack', 38, 86, 25, 84],
  ['DM', 'DefensiveMidfield', 45, 50, 39, 50],
  ['LCM', 'CentralMidfield', 57, 32, 47, 36], ['RCM', 'CentralMidfield', 57, 68, 47, 64],
  ['LW', 'Winger', 73, 15, 58, 19], ['ST', 'Striker', 85, 50, 65, 50],
  ['RW', 'Winger', 73, 85, 58, 81],
]
const slots: FormationSlot[] = slotData.map(([id, position, ax, ay, dx, dy]) =>
  ({ id, position, inPossession: { x: ax, y: ay }, outOfPossession: { x: dx, y: dy } }))
const reservePositions: Position[] = ['Goalkeeper', 'FullBack', 'CentralMidfield', 'Striker']

function roster(team: string, index: number): Athlete[] {
  return [...slots.map(slot => slot.position), ...reservePositions].map((position, number) => {
    const rating = (factor: number) => 64 + (number * factor + index * 3) % 25
    return {
      id: team + '-' + (number + 1),
      profile: {
        name: index === 0 ? names[number] : opponentSurnames[index - 1][number % 4] + otherNames[number],
        birthDate: (1996 + number % 9) + '-04-12',
        preferredFoot: number % 4 === 1 ? 'Left' : 'Right',
        positions: [{ position, proficiency: 92 }],
        traits: [],
      },
      attributes: {
        passing: rating(3), pace: rating(7), tackling: rating(11), finishing: rating(5),
        positioning: rating(4), goalkeeping: position === 'Goalkeeper' ? rating(6) + 5 : 22,
      },
      condition: { fitness: 79 + (number * 7 + index) % 21, unavailableUntil: null },
    }
  })
}

function buildOpening(account: Account, club: ClubEntry, catalog: ClubEntry[]) {
  const opponents = catalog.filter(entry => entry.league === club.league && entry.id !== club.id)
  if (opponents.length !== 3) throw new Error('这个开局需要同联赛的四支球队。')
  const chairpeople = ['严正', '霍明川', '唐修远', '程清岚']
  const teams: Team[] = [club, ...opponents].map((entry, index) => ({
    id: entry.id, name: entry.name, board: { chairperson: chairpeople[index], ambition: entry.ambition },
  }))
  const lineups = teams.map((team, index) => roster(team.id, index))
  const setup: CareerSetup = {
    at: opening, seed: 22913, athletes: lineups.flat(), teams,
    coaches: teams.map(team => ({
      id: 'coach-' + team.id, name: team.id === club.id ? account.username : team.name + '主教练',
    })),
    appointments: teams.map(team => ({
      coachId: 'coach-' + team.id, teamId: team.id, startsAt: opening,
      endsAt: null, control: team.id === club.id ? 'Player' : 'Computer',
    })),
    squads: teams.flatMap((team, index) => lineups[index].map(athlete =>
      ({ athleteId: athlete.id, teamId: team.id, startsAt: opening, endsAt: null }))),
  }
  const season: Season = {
    id: club.league.toLowerCase() + '-scenario-26', name: leagueNames[club.league] + ' · 试玩赛程',
    startsAt: opening, endsAt: '2027-06-01T08:00:00Z',
    teams: teams.map(team => team.id), points: { win: 3, draw: 1, loss: 0 },
  }
  const [managed, first, second, third] = teams.map(team => team.id)
  const rounds = [
    ['2026-08-15T10:00:00Z', third, managed, first, second],
    ['2026-08-22T10:00:00Z', managed, second, third, first],
    ['2026-08-29T11:30:00Z', managed, first, second, third],
    ['2026-09-05T10:00:00Z', managed, third, second, first],
    ['2026-09-12T10:00:00Z', second, managed, first, third],
  ]
  const fixtures = rounds.flatMap(([kickoff, home, away, otherHome, otherAway], index) => [
    { matchId: 'r' + (index + 1) + '-north', home, away, kickoff },
    { matchId: 'r' + (index + 1) + '-other', home: otherHome, away: otherAway, kickoff },
  ])
  return { setup, season, fixtures }
}

export const defaultTactic: Tactic = {
  id: clubTacticId,
  version: 1,
  formation: { slots },
  instructions: {
    inPossession: { passing: 'Short', focus: 'Right' },
    outOfPossession: { block: 'Mid', pressing: 'WideReception' },
    transition: { onRegain: 'Counter', onLoss: 'Regroup' },
  },
  positions: [
    { slotId: 'RB', inPossession: 'Overlap', outOfPossession: 'Cover' },
    { slotId: 'DM', inPossession: 'OfferSupport', outOfPossession: 'Cover' },
    { slotId: 'ST', inPossession: 'RunBehind', outOfPossession: 'Press' },
  ],
}

const controlTactic: Tactic = {
  ...defaultTactic, id: opponentTacticId,
  instructions: { ...defaultTactic.instructions, inPossession: { passing: 'Direct', focus: 'Flanks' }, adaptToScore: true },
}

const pending = new Map<string, Promise<CareerSnapshot>>()

export function openCareer(account: Account, club: ClubEntry, catalog: ClubEntry[]): Promise<CareerSnapshot> {
  const previous = pending.get(account.id)
  if (previous) return previous
  const request = bootstrap(account, club, catalog).finally(() => { pending.delete(account.id) })
  pending.set(account.id, request)
  return request
}

async function bootstrap(account: Account, club: ClubEntry, catalog: ClubEntry[]): Promise<CareerSnapshot> {
  const worldId = account.id
  const { setup, season, fixtures } = buildOpening(account, club, catalog)
  const fetchWorld = () => new GetWorldApi({ worldId }).send()
  let snapshot: CareerSnapshot
  try {
    snapshot = await fetchWorld()
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 404) throw error
    if (club.league === 'PremierLeague' &&
      await new StartImportedCareerApi({ tactics: [defaultTactic, controlTactic] }).send()) return fetchWorld()
    await new CreateWorldApi({ worldId, operationId: 'demo-create', setup }).send()
    snapshot = await fetchWorld()
  }
  if (snapshot.state.seasons.some(value => value.id.startsWith('premier-league-real-'))) return snapshot

  async function apply(operationId: string, make: Command) {
    await make({ worldId, expectedRevision: snapshot.revision, operationId }).send()
    snapshot = await fetchWorld()
  }

  if (!snapshot.state.seasons.some(value => value.id === season.id)) {
    await apply('demo-season', write => new AddSeasonApi({ write, season }))
  }
  if (!snapshot.state.tactics.some(value => value.id === clubTacticId)) {
    await apply('demo-club-tactic', write => new SaveTacticApi({ write, tactic: defaultTactic }))
  }
  if (!snapshot.state.tactics.some(value => value.id === opponentTacticId)) {
    await apply('demo-away-tactic', write => new SaveTacticApi({
      write,
      tactic: controlTactic,
    }))
  }

  for (const { matchId, home, away, kickoff } of fixtures) {
    if (!snapshot.state.matches.some(value => value.id === matchId) && kickoff >= snapshot.state.at) {
      await apply('demo-fixture-' + matchId, write => new ScheduleMatchApi({
        write, matchId, home, away, kickoff, seasonId: season.id,
      }))
    }
  }
  if (!snapshot.state.training.some(value => value.id === 'demo-recovery') && snapshot.state.at < present) {
    await apply('demo-training', write => new ScheduleTrainingApi({
      write, trainingId: 'demo-recovery', teamId: club.id, startsAt: '2026-08-28T09:00:00Z',
      endsAt: '2026-08-28T10:00:00Z', content: { Foundation: { exercise: 'Recovery' } },
      participants: [3, 6, 10].map(number => club.id + '-' + number),
    }))
  }
  if (snapshot.state.at < present) {
    const past = snapshot.state.matches.filter(match => 'Scheduled' in match.state && match.kickoff < present)
      .sort((a, b) => a.kickoff.localeCompare(b.kickoff))
    for (const match of past) {
      if (snapshot.state.at < match.kickoff) {
        await apply('demo-advance-' + match.id, write => new AdvanceWorldApi({ write, target: match.kickoff }))
      }
      await apply('demo-result-' + match.id, write => new ResolveMatchSummaryApi({ write, matchId: match.id }))
    }
    await apply('demo-ready', write => new AdvanceWorldApi({ write, target: present }))
  }
  return snapshot
}
