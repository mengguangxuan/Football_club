package services.dressingroom.utils

import io.circe.Json
import io.circe.syntax.*
import services.ai.objects.AIRequest
import services.athlete.objects.Athlete
import services.dressingroom.objects.CoachConversation
import services.matches.objects.apiTypes.PlayingTime

private[dressingroom] object PlayerReply:
  def request(player: Athlete, available: Boolean, latest: Option[PlayingTime],
      history: Vector[CoachConversation], text: String): AIRequest =
    val exchanges = history.takeRight(6).map(t => Json.obj(
      "first" -> t.initiatedBy.fold("Player")(_.toString).asJson,
      "coach" -> t.coachReply.take(500).asJson, "footballer" -> t.playerStatement.take(500).asJson))
    AIRequest(
      instructions = """你在足球生涯游戏中扮演指定球员，正在更衣室和主教练私聊。input 是教练刚说的话。
        |用第一人称中文口语直接回应，1 到 3 句，尽量在 80 字内，不写姓名前缀、旁白或格式标记。
        |承接此前对话。谈战术时说清自己会观察的信号、跑位或顾虑，必要时追问一个具体问题。
        |只依据提供的游戏事实。上场记录缺失表示未知。不要编造赛果、伤病、承诺、队友想法或已执行的操作。
        |不能更改战术、阵容、关系或存档。遇到无关要求就把话题带回球队。""".stripMargin,
      input = text,
      context = Json.obj("name" -> player.profile.name.asJson, "positions" -> player.profile.positions.asJson,
        "fitness" -> player.condition.fitness.asJson, "available" -> available.asJson,
        "lastMatch" -> latest.map(p => Json.obj("started" -> p.started.asJson, "durationMs" -> p.durationMs.asJson)).asJson,
        "exchanges" -> exchanges.asJson))

  def resolve(fallback: CoachConversation, result: Option[String]): CoachConversation =
    val reply = result.map(_.trim).filter(s => s.nonEmpty && s.length <= 300 && !s.exists(ch => ch.isControl && ch != '\n'))
    fallback.copy(playerStatement = reply.getOrElse(fallback.playerStatement), aiGenerated = Some(reply.isDefined))
