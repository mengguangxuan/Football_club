package services.athlete

import cats.effect.{IO, IOApp, Resource}
import io.circe.syntax.*
import java.sql.DriverManager
import services.athlete.api.EvaluatePositionSuitabilityMessage
import services.athlete.objects.{Attribute, Position, PositionProficiency}
import services.athlete.objects.apiTypes.PositionSuitability
import services.system.SmokeData.homeRoster

object PositionSuitabilityTest extends IOApp.Simple:
  def run: IO[Unit] = Resource.fromAutoCloseable(IO.blocking {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite::memory:")
  }).use { connection =>
    val base = homeRoster.head
    val winger = base.copy(profile = base.profile.copy(positions = Vector(
      PositionProficiency(Position.Winger, 80), PositionProficiency(Position.Striker, 0))))
    val fast = winger.copy(id = homeRoster(1).id, attributes = base.attributes.copy(physicalAcceleration = 1f))
    val query = EvaluatePositionSuitabilityMessage(Vector(fast, winger), Position.values.toSet)
    for
      rows <- query.plan(connection)
      reverse <- query.copy(players = query.players.reverse).plan(connection)
      empty <- query.copy(positions = Set.empty).plan(connection)
      _ <- IO {
        assert(rows == reverse && rows.size == 16 && empty.isEmpty)
        assert(query.asJson.as[EvaluatePositionSuitabilityMessage].contains(query))
        assert(rows.asJson.as[Vector[PositionSuitability]].contains(rows))
        val wide = rows.filter(_.position == Position.Winger)
        assert(wide.map(_.score) == Vector(Some(79), Some(81)))
        assert(wide.head.attributes.map(_._1) == Vector(Attribute.Acceleration, Attribute.Dribbling, Attribute.HighPass))
        assert(rows.exists(r => r.position == Position.Striker && r.proficiency.contains(0) && r.score.contains(0)))
        assert(rows.exists(r => r.position == Position.Goalkeeper && r.proficiency.isEmpty && r.score.isEmpty))
      }
    yield ()
  }
