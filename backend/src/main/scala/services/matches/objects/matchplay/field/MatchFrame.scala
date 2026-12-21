package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchFrame(
  clock: MatchClock,
  ball: PitchPoint,
  ballHeight: Option[Double],
  players: Vector[PlayerPosition]
)

object MatchFrame:
  given Encoder[MatchFrame] = deriveEncoder
  // Older archives put the coordinates and height under ball, alongside velocity.
  given Decoder[MatchFrame] = deriveDecoder[MatchFrame].prepare { cursor =>
    val ball = cursor.downField("ball")
    ball.downField("position").focus.fold(cursor) { point =>
      cursor.withFocus(_.mapObject { fields =>
        val flat = fields.add("ball", point)
        ball.downField("height").focus.fold(flat)(height => flat.add("ballHeight", height))
      })
    }
  }
