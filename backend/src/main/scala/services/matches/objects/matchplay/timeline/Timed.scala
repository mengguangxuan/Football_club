package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Timed[+A](clock: MatchClock, fact: A, engineStep: Option[Int] = None)

object Timed:
  given [A: Encoder]: Encoder[Timed[A]] = deriveEncoder
  given [A: Decoder]: Decoder[Timed[A]] = deriveDecoder[Timed[A]].prepare { cursor =>
    cursor.withFocus(_.mapObject { fields =>
      fields("action").filter(_ => !fields.contains("fact"))
        .fold(fields)(old => fields.remove("action").add("fact", old))
    })
  }
