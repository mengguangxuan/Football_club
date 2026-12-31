package services.dressingroom

import cats.effect.{IO, IOApp, Resource}
import io.circe.Json
import io.circe.syntax.*
import java.sql.DriverManager
import scala.util.{Try, Using}
import services.dressingroom.api.EvaluateConversationImpactMessage
import services.dressingroom.objects.*
import services.dressingroom.objects.RelationshipPerson.{Coach, Player}
import services.dressingroom.tables.RelationshipTable.{RelationshipTable, RelationshipTableInitializer}
import services.dressingroom.utils.{PlayerRequests, RelationshipRules}
import services.matches.objects.MatchId
import services.system.SmokeData.*
import services.timeline.objects.ReadAt
import services.training.objects.*

object RelationshipScoreTest extends IOApp.Simple:
  private val x = homeRoster(5)
  private val y = homeRoster(6)
  private val pair = Relationship(home, Player(x.id), Player(y.id), -20)
  private val back = Relationship(home, Player(y.id), Player(x.id), 10)
  private val at = ReadAt(world, 0L, start)
  private val appointment = setup.appointments.head

  def run: IO[Unit] = Resource.fromAutoCloseable(IO.blocking {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite::memory:")
  }).use { c =>
    val matches = (1 to 6).map(n => MatchId(s"m$n")).toVector
    val r = PlayerRequests.open(at, appointment, x.id, matches.init)
    val ignored = PlayerRequests.review(r, matches.last, 0)
    val answer = PlayerRequests.answer(r, RequestReply.Explain)
    val edge = Relationship(home, Player(x.id), Coach(coach), -5)
    def legacy(item: Relationship, kind: String, fields: Json = Json.obj()) =
      item.asJson.mapObject(_.remove("score").add("kind", Json.obj(kind -> fields)))
    val tags = Vector(legacy(pair, "Rivalry"), legacy(back, "Following"),
      legacy(edge, "PlayingTimeGrievance"), legacy(edge, "Distrust"))
    for
      _ <- IO {
        assert(pair.asJson.as[Relationship].contains(pair) && pair.asJson.hcursor.downField("kind").failed)
        assert(pair.copy(score = -101).asJson.as[Relationship].isLeft)
        assert(pair.copy(score = 101).asJson.as[Relationship].isLeft)
        assert(Try(RelationshipTable.validate(home, Vector(pair, pair))).isFailure)
        val session = TrainingSession(TrainingId("test"), home, appointment, start, kickoff,
          TrainingContent.Foundation(FoundationExercise.Recovery), Set(x.id, y.id), TrainingState.Scheduled)
        def leave(items: Relationship*) = RelationshipRules.onTraining(items.toVector, session, Vector(x, y))
        assert(leave(back, pair).exists(_.athleteId == x.id))
        assert(leave(back, pair.copy(score = -19)).isEmpty && leave(edge.copy(score = -90)).isEmpty)
        val zero = PlayerRequests.applyChange(Vector(pair, edge, back), answer.copy(scoreChange = 5))
        assert(zero == Vector(pair, edge.copy(score = 0), back))
      }
      loss <- EvaluateConversationImpactMessage(r, ignored, -96).plan(c)
      repeated <- EvaluateConversationImpactMessage(ignored, ignored, -96).plan(c)
      gain <- EvaluateConversationImpactMessage(r, answer, 98).plan(c)
      _ <- IO(assert(loss == -4 && repeated == 0 && gain == 2))
      _ <- IO.blocking {
        Using.resource(c.createStatement())(_.executeUpdate(
          "CREATE TABLE relationship_versions(world_id TEXT,team_id TEXT,revision INTEGER,payload TEXT)"))
        Using.resource(c.prepareStatement("INSERT INTO relationship_versions VALUES(?,?,?,?)")) { stmt =>
          val score = legacy(edge, "Score", Json.obj("value" -> 0.asJson))
          Vector(tags, tags :+ score).zipWithIndex.foreach { (items, i) =>
            stmt.setString(1, world.value)
            stmt.setString(2, home.value)
            stmt.setInt(3, i)
            stmt.setString(4, items.asJson.noSpaces)
            stmt.executeUpdate()
          }
        }
      }
      _ <- RelationshipTableInitializer.initialize(c)
      _ <- RelationshipTableInitializer.initialize(c)
      first <- RelationshipTable.read(c, at, home)
      second <- RelationshipTable.read(c, at.copy(revision = 1), home)
      _ <- IO {
        assert(first.toSet == Set(pair, back, edge.copy(score = -10)))
        assert(second.toSet == Set(pair, back, edge.copy(score = 0)))
      }
    yield ()
  }
