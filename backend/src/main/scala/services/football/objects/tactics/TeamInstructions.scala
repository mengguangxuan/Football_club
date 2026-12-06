package services.football.objects

import io.circe.{Decoder, DecodingFailure, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.util.Locale

final case class TeamInstructions(
  inPossession: PossessionInstructions,
  outOfPossession: DefensiveInstructions,
  transition: TransitionInstructions,
  mentality: Option[Mentality] = None,
  width: Option[TeamWidth] = None,
  adaptToScore: Option[Boolean] = None
)

object TeamInstructions:
  given Encoder[TeamInstructions] = deriveEncoder
  private val currentDecoder: Decoder[TeamInstructions] = deriveDecoder
  given Decoder[TeamInstructions] = Decoder.instance { cursor =>
    if cursor.keys.exists(_.exists(key => key == "inPossession" || key == "outOfPossession")) then currentDecoder(cursor)
    else
      for
        buildUp <- cursor.get[String]("buildUp")
        defence <- cursor.get[String]("defence")
        regain <- cursor.get[OnRegain]("transition")
        possession <- buildUp.trim.toLowerCase(Locale.ROOT) match
          case "short" => Right(PossessionInstructions(PassingStyle.Short, ProgressionFocus.Balanced))
          case "direct" => Right(PossessionInstructions(PassingStyle.Direct, ProgressionFocus.Balanced))
          case "wide" => Right(PossessionInstructions(PassingStyle.Mixed, ProgressionFocus.Flanks))
          case _ => Left(DecodingFailure(s"Unknown legacy build-up: $buildUp", cursor.history))
        defensive <- defence.trim.toLowerCase(Locale.ROOT) match
          case "highpress" => Right(DefensiveInstructions(DefensiveBlock.High, PressingTrigger.OnReception))
          case "midblock" => Right(DefensiveInstructions(DefensiveBlock.Mid, PressingTrigger.HoldShape))
          case "lowblock" => Right(DefensiveInstructions(DefensiveBlock.Low, PressingTrigger.HoldShape))
          case _ => Left(DecodingFailure(s"Unknown legacy defence: $defence", cursor.history))
      yield TeamInstructions(possession, defensive, TransitionInstructions(regain, OnLoss.Regroup))
  }
