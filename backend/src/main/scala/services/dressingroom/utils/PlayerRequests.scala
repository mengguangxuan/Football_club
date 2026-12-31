package services.dressingroom.utils

import services.athlete.objects.AthleteId
import services.career.objects.CareerEvent
import services.dressingroom.objects.*
import services.dressingroom.objects.RelationshipKind.{PlayingTimeGrievance, Score}
import services.dressingroom.objects.RelationshipPerson.{Coach, Player}
import services.dressingroom.objects.RequestStatus.*
import services.matches.objects.MatchId
import services.squad.objects.CoachAppointment
import services.timeline.objects.ReadAt

private[dressingroom] object PlayerRequests:
  def active(r: PlayerRequest): Boolean = r.status == Waiting || r.status == Promised

  def event(r: PlayerRequest): CareerEvent =
    CareerEvent.PlayerRequestChanged(r.coach.teamId, r.athleteId, r.id, r.status, r.scoreChange)

  def open(at: ReadAt, coach: CoachAppointment, id: AthleteId, matches: Vector[MatchId]): PlayerRequest =
    PlayerRequest(s"${at.revision}:${id.value}", coach, id, at.instant,
      "教练，最近两次我都可以上场，但没得到时间。我还需要在哪些地方提高？下场有机会吗？", matches, Waiting)

  def answer(r: PlayerRequest, reply: RequestReply): PlayerRequest =
    val (status, text) = reply match
      case RequestReply.Explain => Explained -> "我会根据对手、体能和训练表现轮换。你先保持状态，我会继续观察。"
      case RequestReply.Decline => Declined -> "现阶段我会优先使用其他人，暂时无法给你出场时间。"
      case RequestReply.Promise => Promised -> "接下来两场你能出场且有详细记录的比赛，我保证其中一场让你踢满 30 分钟。"
    r.copy(status = status, reply = Some(text))

  def review(r: PlayerRequest, game: MatchId, ms: Int): PlayerRequest =
    if r.missed.contains(game) || r.checked.contains(game) then r
    else r.status match
      case Waiting if ms > 0 => r.copy(status = Withdrawn)
      case Waiting => r.copy(missed = r.missed :+ game)
      case Promised =>
        val checked = r.checked :+ game
        val status = if ms >= 1800000 then Fulfilled else if checked.size == 2 then Broken else Promised
        r.copy(checked = checked, bestMs = ms.max(r.bestMs), status = status)
      case _ => r

  private def directed(edge: Relationship, r: PlayerRequest): Boolean =
    edge.teamId == r.coach.teamId && edge.from == Player(r.athleteId) && edge.to == Coach(r.coach.coachId)

  def score(edges: Vector[Relationship], r: PlayerRequest): Int =
    edges.collectFirst { case edge @ Relationship(_, _, _, Score(n)) if directed(edge, r) => n }.getOrElse(0)

  def applyChange(edges: Vector[Relationship], r: PlayerRequest): Vector[Relationship] =
    val kept = edges.filterNot(edge => directed(edge, r) &&
      (edge.kind == PlayingTimeGrievance || (r.scoreChange != 0 && edge.kind.isInstanceOf[Score])))
    if r.scoreChange == 0 then kept
    else kept :+ Relationship(r.coach.teamId, Player(r.athleteId), Coach(r.coach.coachId),
      Score(score(edges, r) + r.scoreChange))
