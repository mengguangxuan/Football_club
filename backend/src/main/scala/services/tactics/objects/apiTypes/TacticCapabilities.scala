package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.{Attribute, Position}

final case class TacticCapabilities(
  version: Int, withBall: Vector[BallAction], support: Vector[SupportAction], defend: Vector[DefenceAction],
  runKinds: Vector[RunKind], tendencies: Vector[Tendency], scores: Vector[ScoreState],
  attackPhases: Vector[AttackPhase], defencePhases: Vector[DefencePhase], sides: Vector[RelativeSide],
  attributes: Vector[Attribute], positions: Vector[Position], teamDefaults: TeamInstructions,
  withBallFields: Vector[String], supportFields: Vector[String], defendFields: Vector[String],
  maxPlayers: Int, maxRules: Int, maxLimits: Int, minRating: Float, maxRating: Float,
  engineVerified: Boolean)

object TacticCapabilities:
  given Encoder[TacticCapabilities] = deriveEncoder
  given Decoder[TacticCapabilities] = deriveDecoder[TacticCapabilities]
