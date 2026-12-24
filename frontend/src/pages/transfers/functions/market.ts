import { compareValues } from './valuation'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Team } from '@/objects/squad/team/Team'
import { positionLabels } from '@/ui/career/players'

export type Player = Athlete & { club: Team; available: boolean }
export type Metric = keyof Athlete['attributes']
export type MarketSort = Metric | 'expensive' | 'affordable'
export const tabs = { market: '转会市场', saved: '关注名单', outgoing: '队内转出' }
export type Tab = keyof typeof tabs
export const positions = (p: Player) => p.profile.positions.map(x => positionLabels[x.position]).join(' / ')
export const points = (p: Player, key: Metric) => Math.round(p.attributes[key] * 100)
const normalize = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim()

export function filterPlayers(players: Player[], team: string, tab: Tab, saved: string[],
  name: string, club: string, position: string, metric: MarketSort, league = '') {
  const term = normalize(name)
  return players.filter(p =>
    (tab === 'outgoing' ? p.club.id === team : p.club.id !== team) &&
    (tab !== 'saved' || saved.includes(p.id)) &&
    (!league || (p.club.marketLeague ?? 'PremierLeague') === league) &&
    (!club || p.club.id === club) &&
    (!position || p.profile.positions.some(x => x.position === position)) &&
    normalize(p.profile.name).includes(term)
  ).sort((a, b) => {
    const order = metric === 'expensive' || metric === 'affordable'
      ? compareValues(a.id, b.id, metric === 'affordable')
      : points(b, metric) - points(a, metric)
    return order || a.profile.name.localeCompare(b.profile.name)
  })
}

export function peers(player: Player, own: Player[]) {
  const overlap = (p: Player) => p.profile.positions.some(x =>
    player.profile.positions.some(y => y.position === x.position))
  return own.filter(p => p.id !== player.id).sort((a,b) => Number(overlap(b)) - Number(overlap(a)))
}
