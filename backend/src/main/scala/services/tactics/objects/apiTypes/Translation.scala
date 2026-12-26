package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import cats.data.NonEmptyVector

enum Translation:
  case Proposed(name: String, explanation: String, rules: Vector[Rule], runLimits: Vector[RunLimit])
  case NeedsClarification(question: String)
  case Unsupported(requirements: NonEmptyVector[String])
  /** Only the server can mark a group as unverified after an unsuccessful repair. */
  case Unverified

object Translation:
  given Encoder[Translation] = deriveEncoder
  given Decoder[Translation] = deriveDecoder[Translation]
