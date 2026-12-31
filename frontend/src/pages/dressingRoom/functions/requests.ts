import type { PlayerRequest } from '@/objects/dressingroom/request/PlayerRequest'
import type { RequestStatus } from '@/objects/dressingroom/request/RequestStatus'

export const statusText: Record<RequestStatus, string> = {
  Waiting: '待回复', Explained: '已说明轮换', Declined: '已告知暂无位置', Promised: '待兑现',
  Fulfilled: '已兑现', Broken: '未兑现', Withdrawn: '已获出场机会', Cancelled: '约定已终止',
}

export function inbox(requests: PlayerRequest[]) {
  const waiting = requests.filter(r => r.status === 'Waiting')
  const promised = requests.filter(r => r.status === 'Promised')
  const history = requests.filter(r => r.status !== 'Waiting' && r.status !== 'Promised')
  return { waiting, promised, history }
}

export function resultText(r: PlayerRequest) {
  const delta = r.scoreChange
  const progress = r.status === 'Promised' || r.checked.length > 0
    ? ' · 已核验 ' + r.checked.length + '/2 场 · 单场最长 ' + Math.floor(r.bestMs / 60000) + ' 分钟' : ''
  return statusText[r.status] + progress + (delta ? ' · 关系 ' + (delta > 0 ? '+' : '') + delta : '')
}
