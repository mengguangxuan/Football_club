package services.matches

import services.matches.objects.TimelineFactCodec.given

import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object TimelineRegression:
  def verify(frame: MatchFrame, team: TeamId, athlete: AthleteId): Unit =
    verifyLegacyFacts(team, athlete)
    val point = PitchPoint(12, 34)
    val clock = MatchClock(12, 1, Some(4))
    assert(frame.asJson.as[MatchFrame] == Right(frame))
    assert(frame.asJson.asObject.get.keys.toSet == Set("clock", "ball", "ballHeight", "players"))
    val oldFrame = frame.asJson.mapObject(_.remove("ballHeight").add("homePlan", 0.asJson)
      .add("ball", Json.obj("position" -> point.asJson, "height" -> 2.5.asJson, "displacement" -> point.asJson))
      .add("control", Json.obj()).add("phase", Json.obj()))
    assert(oldFrame.as[MatchFrame] == Right(frame.copy(ball = point, ballHeight = Some(2.5))))
    assert(oldFrame.mapObject(_.add("ball", point.asJson)).as[MatchFrame] ==
      Right(frame.copy(ball = point, ballHeight = None)))
    val facts: Vector[TimelineFact] = Vector(
      Foul(team, Some(athlete), None, Some(point)), CardShown(athlete, CardColor.Yellow),
      Goal(team, Some(GoalCredit.OwnGoalBy(athlete))), PlanApplied(team, 0),
      Substitution(team, Vector(athlete), Vector.empty), HalfTime, FullTime)
    facts.foreach { fact =>
      assert(fact.asJson.asObject.exists(_.keys.toList == List(fact.productPrefix)))
    }
    val timeline = facts.map(fact => Timed(clock, fact, Some(7)))
    assert(timeline.asJson.as[Vector[Timed[TimelineFact]]] == Right(timeline))
    assert(Json.obj("Carry" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("Unknown" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("Shot" -> Json.Null).as[TimelineFact].isLeft)
    assert(Json.obj("HalfTime" -> Json.obj(), "FullTime" -> Json.obj()).as[TimelineFact].isLeft)

  private def verifyLegacyFacts(home: TeamId, player: AthleteId): Unit =
    val teamOnly = Json.obj("teamId" -> home.asJson)
    val withPlayer = teamOnly.mapObject(_.add("athleteId", player.asJson))
    assert(Json.obj("TeamGoal" -> teamOnly).as[TimelineFact] == Right(Goal(home, None)))
    assert(Json.obj("Goal" -> withPlayer).as[TimelineFact] == Right(Goal(home, Some(GoalCredit.ScoredBy(player)))))
    val clock = MatchClock(5, 1)
    Vector("Pass", "Shot", "Shoot", "Touch", "Clearance", "Recovery", "AdvantagePlayed", "RestartTaken").foreach { tag =>
      val old = Json.obj(tag -> withPlayer)
      val event = Json.obj("clock" -> clock.asJson, "action" -> old).as[Timed[TimelineFact]].fold(throw _, identity)
      assert(event.clock == clock && event.fact.isInstanceOf[ArchivedFact])
      assert(event.fact.asJson == old)
    }
