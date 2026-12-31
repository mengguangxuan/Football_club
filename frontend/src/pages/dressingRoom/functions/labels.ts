import type { AthleteActionKind } from '@/objects/dressingroom/athleteAction/AthleteActionKind'
import type { PublicStatementChannel } from '@/objects/dressingroom/athleteAction/PublicStatementChannel'
import type { PublicStatementStance } from '@/objects/dressingroom/athleteAction/PublicStatementStance'
import type { RelationshipKind } from '@/objects/dressingroom/relationship/RelationshipKind'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import type { RivalryFocus } from '@/objects/dressingroom/relationship/RivalryFocus'

const rivalryLabels: Record<RivalryFocus, string> = {
  Possession: '球权',
  TacticalRole: '战术地位',
  PlayingTime: '出场时间',
  SetPieceDuty: '定位球主罚权',
  Leadership: '队内领导地位',
}

const channelLabels: Record<PublicStatementChannel, string> = {
  PressConference: '新闻发布会',
  MediaInterview: '媒体采访',
  SocialMedia: '社交媒体',
  ClubStatement: '俱乐部渠道',
}

const stanceLabels: Record<PublicStatementStance, string> = {
  Criticism: '批评',
  Support: '支持',
  Apology: '道歉',
  Explanation: '解释',
  TransferIntent: '表达离队意向',
}

export function relationshipLabel(kind: RelationshipKind, name: (id: string) => string) {
  if ('Rivalry' in kind) return '竞争 · ' + kind.Rivalry.focus.map((focus) => rivalryLabels[focus]).join('、')
  if ('Score' in kind) return '关系分 ' + (kind.Score.value > 0 ? '+' : '') + kind.Score.value
  if ('Following' in kind) return '跟从'
  if ('PlayingTimeGrievance' in kind) return '对出场安排不满'
  if ('Trust' in kind) return '信任'
  if ('Distrust' in kind) return '不信任'
  if ('Mentorship' in kind) return '指导与提携'
  if ('PersonalConflict' in kind) return '个人冲突'
  if ('TacticalDisagreement' in kind) return '战术分歧'
  if ('DisciplinaryTension' in kind) return '纪律摩擦'
  return '认为对方偏袒' + name(kind.PerceivedFavoritism.favored)
}

export function actionLabel(
  kind: AthleteActionKind,
  name: (id: string) => string,
  personName: (person: RelationshipPerson) => string,
) {
  if ('LeaveTrainingEarly' in kind) return '提前离开训练'
  if ('RaisePlayingTimeConcern' in kind) return '向教练反映连续未获得出场时间'
  if ('MissTraining' in kind) return '缺席训练'
  if ('RefuseTrainingDrill' in kind) return '拒绝参加训练项目'
  if ('RefuseSubstituteAppearance' in kind)
    return '第 ' + Math.floor(kind.RefuseSubstituteAppearance.clock.matchTimeMs / 60000) + ' 分钟拒绝替补上场'
  if ('ConfrontTeammate' in kind) return '在训练中与' + name(kind.ConfrontTeammate.teammate) + '发生争执'
  if ('RequestMeeting' in kind)
    return '请求与' + personName({ Coach: { id: kind.RequestMeeting.coachId } }) + '面谈'
  if ('AppealToBoard' in kind) return '向管理层申诉'
  if ('RequestTransfer' in kind) return '向俱乐部提交离队申请'
  if ('ApologizePrivately' in kind) return '私下向' + personName(kind.ApologizePrivately.to) + '道歉'
  if ('MediateDispute' in kind) {
    const { first, second } = kind.MediateDispute
    return '出面调解' + personName(first) + '与' + personName(second) + '的分歧'
  }
  if ('SpeakPublicly' in kind) {
    const { channel, stance, about } = kind.SpeakPublicly.statement
    return (
      channelLabels[channel] + ' · ' + stanceLabels[stance] + (about ? ' · 关于' + personName(about) : '')
    )
  }
  const { clock, teammate, chosenInstead } = kind.AvoidPassingTo
  return (
    '第 ' +
    Math.floor(clock.matchTimeMs / 60000) +
    ' 分钟避开' +
    name(teammate) +
    '，选择传给' +
    name(chosenInstead)
  )
}
