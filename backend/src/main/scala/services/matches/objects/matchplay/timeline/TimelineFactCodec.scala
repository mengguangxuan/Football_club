package services.matches.objects

import io.circe.{Decoder, DecodingFailure, Encoder, HCursor, Json}
import io.circe.syntax.*
import services.squad.objects.TeamId

// Preserve the single-key envelopes used by saved replays and the frontend.
object TimelineFactCodec:
  given Encoder[TimelineFact] = Encoder.instance {
    case value: ArchivedFact => value.asJson
    case value: PlanApplied => Json.obj("PlanApplied" -> value.asJson)
    case value: Substitution => Json.obj("Substitution" -> value.asJson)
    case HalfTime => Json.obj("HalfTime" -> Json.obj())
    case value: Goal => Json.obj("Goal" -> value.asJson)
    case FullTime => Json.obj("FullTime" -> Json.obj())
    case value: Foul => Json.obj("Foul" -> value.asJson)
    case value: CardShown => Json.obj("CardShown" -> value.asJson)
  }

  given Decoder[TimelineFact] = Decoder.instance { cursor =>
    cursor.keys.map(_.toList) match
      case Some(List(tag)) => decodeFact(tag, cursor)
      case _ => Left(DecodingFailure("Expected one timeline fact", cursor.history))
  }

  private def decodeFact(tag: String, cursor: HCursor): Decoder.Result[TimelineFact] =
    val source = cursor.downField(tag)
    tag match
      case "TeamGoal" => source.get[TeamId]("teamId").map(Goal(_, None))
      case "PlanApplied" => source.as[PlanApplied]
      case "Substitution" => source.as[Substitution]
      case "HalfTime" => source.as[io.circe.JsonObject].map(_ => HalfTime)
      case "Goal" => source.as[Goal]
      case "FullTime" => source.as[io.circe.JsonObject].map(_ => FullTime)
      case "Foul" => source.as[Foul]
      case "CardShown" => source.as[CardShown]
      case _ => cursor.as[ArchivedFact]
