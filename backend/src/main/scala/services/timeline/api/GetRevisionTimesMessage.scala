package services.timeline.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.system.api.APIMessage
import services.timeline.objects.ReadAt
import services.timeline.tables.RevisionTable.RevisionTable

/** Resolve a sparse group of revisions without reading unrelated events or later commits. */
final case class GetRevisionTimesMessage(at: ReadAt, revisions: Set[Long]) extends APIMessage[Vector[ReadAt]]:
  def plan(c: Connection): IO[Vector[ReadAt]] =
    RevisionTable.selected(c, at, revisions)

object GetRevisionTimesMessage:
  given Encoder[GetRevisionTimesMessage] = deriveEncoder
  given Decoder[GetRevisionTimesMessage] = deriveDecoder
