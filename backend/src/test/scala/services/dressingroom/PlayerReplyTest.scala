package services.dressingroom

import io.circe.syntax.*
import services.dressingroom.objects.{CoachConversation, ConversationSpeaker}
import services.dressingroom.utils.PlayerReply
import services.system.SmokeData.*

object PlayerReplyTest:
  def verify(): Unit =
    val player = homeRoster(5)
    val talk = CoachConversation(setup.appointments.head, player.id, start, "本地回复", "怎么跑？", Some(ConversationSpeaker.Coach))
    val old = talk.asJson.mapObject(_.remove("aiGenerated"))
    assert(old.as[CoachConversation] == Right(talk))
    val history = Vector.tabulate(8)(i => talk.copy(coachReply = s"教练$i"))
    val request = PlayerReply.request(player, true, None, history, "那如果被盯住呢？")
    val turns = request.context.hcursor.downField("exchanges").focus.get.asArray.get
    assert(turns.size == 6 && turns.head.hcursor.get[String]("coach") == Right("教练2"))
    assert(request.context.hcursor.get[Int]("fitness") == Right(60))
    assert(PlayerReply.resolve(talk, Some(" 从左肋前插。 ")) ==
      talk.copy(playerStatement = "从左肋前插。", aiGenerated = Some(true)))
    for invalid <- List(None, Some(" "), Some("a" * 301), Some("a\u0000b")) do
      assert(PlayerReply.resolve(talk, invalid) == talk.copy(aiGenerated = Some(false)))
