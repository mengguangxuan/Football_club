import { numberOf } from './readReport'

export const causes = {
  Interception: '拦截',
  FailedPass: '传球失败',
  Tackle: '抢断',
  Clearance: '解围',
  Unknown: '原因不明',
}
const labels = new Map(
  Object.entries({
    ...causes,
    Goal: '进球',
    Held: '门将接住',
    Parried: '门将拨出',
    Blocked: '被封堵',
    OffTarget: '射偏',
    Completed: '成功',
    OpponentControl: '对手控制',
    SelfRecovery: '自己夺回',
    Out: '出界',
    Offside: '越位',
    Unresolved: '未决',
  }),
)
export const label = (key: unknown) => (typeof key === 'string' ? (labels.get(key) ?? '未知') : '未采集')

export function matchClock(ms: unknown) {
  const value = numberOf(ms)
  if (value === undefined) return '未采集'
  const seconds = Math.floor(value / 1000)
  return Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0')
}

export function seconds(ms: unknown) {
  const value = numberOf(ms)
  return value === undefined ? '未采集' : (value / 1000).toFixed(1) + ' 秒'
}
