package services.dressingroom.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.dressingroom.objects.Relationship
import services.dressingroom.tables.RelationshipTable.RelationshipTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRelationshipsMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[Relationship]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[Relationship]]] =
    RelationshipTable.read(c, at, teamId).map(items => Right(items))

object GetRelationshipsMessage:
  given Encoder[GetRelationshipsMessage] = deriveEncoder
  given Decoder[GetRelationshipsMessage] = deriveDecoder
