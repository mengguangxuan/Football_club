package services.matches.utils.grf.protocol

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.parser.decode
import io.circe.syntax.*

/** The native cursor counts all events, including those absent from the public timeline. */
private[matches] final case class GrfContinuation(physicsTick: Int, nextEvent: Int, snapshot: GrfSnapshot)

private[matches] object GrfContinuation:
  given Encoder[GrfContinuation] = deriveEncoder
  given Decoder[GrfContinuation] = deriveDecoder[GrfContinuation].ensure(
    c => c.physicsTick >= 0 && c.nextEvent >= 0, "Invalid GRF cursor")

  def read(saved: String): GrfContinuation = decode[GrfContinuation](saved).fold(throw _, identity)

  def save(response: GrfResponse, nextEvent: Int): Option[String] =
    response.snapshot.map { snapshot =>
      GrfContinuation(response.status.physicsTick, nextEvent + response.events.size, snapshot).asJson.noSpaces
    }
