package services.dressingroom.utils

import services.career.objects.{CareerError, CareerState}
import services.career.objects.CareerError.{InvalidInput, Missing}
import services.dressingroom.objects.{CoachConversation, ConversationSpeaker}
import services.matches.objects.{Match, MatchState}
import services.squad.objects.{Athlete, AthleteId, Coach, CoachControl, TeamId}
import services.squad.objects.apiTypes.SquadAt
import java.util.Locale

private[dressingroom] object DressingRoom:
  private def requireThat(ok: Boolean, message: => String): Either[CareerError, Unit] =
    Either.cond(ok, (), InvalidInput(message))

  private[dressingroom] def conversation(state: CareerState, roster: SquadAt, athlete: AthleteId, statement: String,
    reply: String
  ): Either[CareerError, CareerState] =
    for
      appointment <- roster.coach.toRight(Missing("No active coach for the team"))
      _ <- requireThat(roster.members.contains(athlete), "Athlete is outside this squad")
      _ <- requireThat(statement.trim.nonEmpty && reply.trim.nonEmpty && statement.length <= 4000 && reply.length <= 4000, "Conversation text is invalid")
    yield
      state.copy(conversations = state.conversations :+
        CoachConversation(appointment, athlete, state.at, statement, reply))

  private[dressingroom] def talk(
    state: CareerState, roster: SquadAt, teamId: TeamId, athleteId: AthleteId, text: String
  ): Either[CareerError, CareerState] =
    for
      _ <- requireThat(text.trim.nonEmpty && text.length <= 4000, "请填写 1–4000 字的谈话内容")
      coach <- roster.coach.filter(_.control == CoachControl.Player)
        .toRight(CareerError.InvalidState("请由本队的玩家教练发起谈话"))
      player <- state.athletes.find(_.id == athleteId).filter(_ => roster.members.contains(athleteId))
        .toRight(CareerError.InvalidInput("这名球员当前不在队内"))
    yield
      val response = reply(state, teamId, player, text, roster.available.contains(athleteId))
      state.copy(conversations = state.conversations :+
        CoachConversation(coach, athleteId, state.at, response, text, Some(ConversationSpeaker.Coach)))

  private def reply(state: CareerState, teamId: TeamId, player: Athlete, text: String, available: Boolean): String =
    val lower = text.toLowerCase(Locale.ROOT)
    def refersTo(words: String*): Boolean = words.exists(lower.contains)
    val latest = state.matches.filter(fixture => fixture.home == teamId || fixture.away == teamId)
      .sortBy(_.kickoff).reverseIterator.collectFirst { case Match(_, _, _, _, _, MatchState.Finished(_, Some(detail))) => detail }
    val started = latest.flatMap(_.plans.find(_.teamId == teamId)).exists(_.lineup.starters.exists(_.athleteId == player.id))
    val played = latest.exists(_.appearances.contains(player.id))
    val known = state.conversations.exists(record => record.athleteId == player.id && record.coach.teamId == teamId)
    if refersTo("伤", "恢复", "体能", "injur", "fitness") then
      if !available then "我现在还在恢复。等能随队训练了，我会再跟你汇报。"
      else if player.condition.fitness < 75 then "我还有些疲劳。能先跟教练组确认一下接下来几天的负荷吗？"
      else "我目前感觉可以正常训练。比赛前如果身体有变化，我会告诉你。"
    else if refersTo("首发", "替补", "出场", "轮换", "start", "bench") then
      if started then "上场我踢了首发。下场如果职责有变化，能提前跟我说一声吗？"
      else if played then "上场我是替补登场的。我还想多一点时间，训练里我该先做好什么？"
      else "我想争取上场。你最希望我在训练里证明哪一点？"
    else if refersTo("训练", "战术", "补位", "逼抢", "train", "tactic") then
      "收到，教练。下次合练时能带我过一遍这个要求吗？这样我上场时更清楚该怎么做。"
    else if known then "明白，教练。你想让我接下来先做什么？"
    else "谢谢你来找我，教练。我在听，你希望我重点准备什么？"
