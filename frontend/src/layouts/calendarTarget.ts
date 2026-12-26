import type { Match } from '@/objects/matches/matchplay/Match'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'
import { dateTime } from '@/ui/career/date'

export type CalendarChoice = 'hour' | 'afternoon' | 'tomorrow' | 'event' | 'match' | 'practice' | { until: string }

export function calendarTarget(instant: string, choice: CalendarChoice, fixture: Match | undefined, sessions: TrainingSession[]) {
  const now = Date.parse(instant)
  const kickoff = fixture ? Date.parse(fixture.kickoff) : Infinity
  if (fixture && ('Playing' in fixture.state || kickoff <= now))
    throw new Error('本队比赛已到开球时间，请先在比赛中心完成比赛。')
  const training = Math.min(...sessions.filter(s => 'Scheduled' in s.state)
    .map(s => Date.parse(s.endsAt)).filter(t => t > now))
  // World dates use Shanghai time, independent of the browser's local timezone.
  const hour = 3600000
  const day = 24 * hour
  const midnight = Math.floor((now + 8 * hour) / day) * day - 8 * hour
  const afternoon = midnight + 14 * hour
  const target = typeof choice === 'object' ? Date.parse(choice.until)
    : choice === 'hour' ? now + hour
    : choice === 'practice' ? now + 5 * 60000
    : choice === 'tomorrow' ? midnight + day + 8 * hour
    : choice === 'afternoon' ? afternoon + (now >= afternoon ? day : 0)
    : choice === 'event' ? Math.min(training, kickoff) : kickoff
  if (!Number.isFinite(target) || target <= now)
    throw new Error(choice === 'match' ? '暂无下一场比赛。' : '暂无待完成的训练或比赛。')
  const stop = Math.min(target, training, kickoff)
  const until = new Date(stop).toISOString()
  const message = (choice === 'practice' ? '演练完成。' : '') + '已推进至' + dateTime(until) + '。' +
    (stop === training ? '训练已结束，请查看训练记录。' : '') +
    (stop === kickoff ? '本队即将开球，请进入比赛中心。' : '')
  return { until, message }
}
