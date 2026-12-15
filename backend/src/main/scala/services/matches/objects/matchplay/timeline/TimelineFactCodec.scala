package services.matches.objects

import io.circe.{Decoder, DecodingFailure, Encoder, HCursor, Json}
import io.circe.syntax.*
import services.squad.objects.{AthleteId, TeamId}

// Preserve the single-key envelopes used by saved replays and the frontend.
object TimelineFactCodec:
  given Encoder[TimelineFact] = Encoder.instance {
    case value: PlanApplied => Json.obj("PlanApplied" -> value.asJson)
    case value: Substitution => Json.obj("Substitution" -> value.asJson)
    case value: Recovery => Json.obj("Recovery" -> value.asJson)
    case value: Pressure => Json.obj("Pressure" -> value.asJson)
    case value: Progression => Json.obj("Progression" -> value.asJson)
    case value: Stop => Json.obj("Stop" -> value.asJson)
    case value: Carry => Json.obj("Carry" -> value.asJson)
    case value: Kickoff => Json.obj("Kickoff" -> value.asJson)
    case HalfTime => Json.obj("HalfTime" -> Json.obj())
    case value: Goal => Json.obj("Goal" -> value.asJson)
    case FullTime => Json.obj("FullTime" -> Json.obj())
    case value: Touch => Json.obj("Touch" -> value.asJson)
    case value: Pass => Json.obj("Pass" -> value.asJson)
    case value: Shot => Json.obj("Shot" -> value.asJson)
    case value: Clearance => Json.obj("Clearance" -> value.asJson)
    case value: Foul => Json.obj("Foul" -> value.asJson)
    case value: AdvantagePlayed => Json.obj("AdvantagePlayed" -> value.asJson)
    case value: CardShown => Json.obj("CardShown" -> value.asJson)
    case value: RestartTaken => Json.obj("RestartTaken" -> value.asJson)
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
      case "Shoot" | "Shot" if tag == "Shoot" || !source.downField("touch").succeeded =>
        for
          by <- source.get[AthleteId]("athleteId")
          target <- source.get[Option[ShotTarget]]("target")
        yield Shot(Touch(by, None, TouchKind.Unverified), target)
      case "Pass" if !source.downField("touch").succeeded =>
        for
          by <- source.get[AthleteId]("passer")
          target <- source.get[PitchPoint]("target")
        yield Pass(Touch(by, None, TouchKind.Unverified), None, Some(target))
      case "PlanApplied" => source.as[PlanApplied]
      case "Substitution" => source.as[Substitution]
      case "Recovery" => source.as[Recovery]
      case "Pressure" => source.as[Pressure]
      case "Progression" => source.as[Progression]
      case "Stop" => source.as[Stop]
      case "Carry" => source.as[Carry]
      case "Kickoff" => source.as[Kickoff]
      case "HalfTime" => source.as[io.circe.JsonObject].map(_ => HalfTime)
      case "Goal" => source.as[Goal]
      case "FullTime" => source.as[io.circe.JsonObject].map(_ => FullTime)
      case "Touch" => source.as[Touch]
      case "Pass" => source.as[Pass]
      case "Shot" => source.as[Shot]
      case "Clearance" => source.as[Clearance]
      case "Foul" => source.as[Foul]
      case "AdvantagePlayed" => source.as[AdvantagePlayed]
      case "CardShown" => source.as[CardShown]
      case "RestartTaken" => source.as[RestartTaken]
      case _ => Left(DecodingFailure(s"Unknown timeline fact: $tag", source.history))
