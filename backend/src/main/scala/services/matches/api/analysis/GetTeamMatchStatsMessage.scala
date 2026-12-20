package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.matches.objects.apiTypes.TeamAnalysis
import services.squad.objects.TeamId

final case class GetTeamMatchStatsMessage(worldId: CareerId, matchId: MatchId, teamId: Option[TeamId] = None) extends MatchQuery[Vector[TeamAnalysis]]:
  override protected def fromReport(report: services.matches.objects.apiTypes.MatchReport) = Some(report.teams.filter(t => teamId.forall(_ == t.teamId)))
  override protected def summaryOnly: Vector[TeamAnalysis] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[TeamAnalysis]] =
    val fixture = recording.fixture
    val detail = recording.detail
    GetTurnoversMessage(worldId, matchId, teamId).plan(connection, recording).map { losses =>
      val impacts = Option.when(recording.tracked)(losses)
      val goalsByTeam = detail.events.collect { case Timed(_, Goal(team, _), _) => team }
      val breakIndex = detail.events.indexWhere(_.fact == HalfTime)
      recording.sides.filter(t => teamId.forall(_ == t)).map { team =>
        val home = team == fixture.home
        val ids = recording.teams.collect { case (id, t) if t == team => id }.toSet
        val expected = if home then detail.score.homeGoals else detail.score.awayGoals
        val half = Option.when(breakIndex >= 0 && goalsByTeam.count(_ == team) == expected) {
          detail.events.take(breakIndex).count(_.fact match
            case Goal(t, _) => t == team
            case _ => false)
        }
        TeamAnalysis(team, half, recording.pitch.field(team, ids), recording.pitch.corners(team),
          recording.pitch.highPress(team, recording.changes), recording.movement.line(home),
          recording.pitch.regainPoints(team), impacts.map(_.filter(_.turnover.before.teamId == team)))
      }
    }

object GetTeamMatchStatsMessage:
  given Encoder[GetTeamMatchStatsMessage] = deriveEncoder
  given Decoder[GetTeamMatchStatsMessage] = deriveDecoder
