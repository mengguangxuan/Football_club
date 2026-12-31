import type { AppearanceGame } from '@/objects/matches/apiTypes/AppearanceGame'
import type { RotationPlayer } from '@/objects/squad/apiTypes/RotationPlayer'

export function duration(ms: number) {
  if (ms > 0 && ms < 1000) return ms + ' 毫秒'
  const seconds = Math.floor(ms / 1000)
  return Math.floor(seconds / 60) + ' 分' + (seconds % 60 ? ' ' + seconds % 60 + ' 秒' : '')
}

export function appearanceLabel(game: AppearanceGame, id: string) {
  if (!game.members.includes(id)) return '当时未在队'
  if (game.players === null) return '简赛 · 无个人记录'
  const player = game.players.find(p => p.athleteId === id)
  if (!player) return '在队未报名'
  if (player.enteredMs === null) return '替补未上'
  const role = player.started ? '首发' : '替补登场'
  const left = 'Dismissed' in player.status ? ' · 红牌离场' : 'Withdrawn' in player.status ? ' · 被换下' : ''
  return role + ' · ' + duration(player.playedMs) + left
}

export function sampleSize(row: RotationPlayer) {
  return row.starts + row.substituteEntries + row.unused + row.notRegistered
}

export function rotationWindow(instant: string, days: number) {
  const now = Date.parse(instant)
  return { from: new Date(now - days * 86400000).toISOString(), until: new Date(now + 1).toISOString() }
}
