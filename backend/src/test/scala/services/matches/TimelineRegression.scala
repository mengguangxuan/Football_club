package services.matches

import services.matches.objects.TimelineFactCodec.given

import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.matches.utils.BallContacts
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object TimelineRegression:
  def verify(frame: MatchFrame, team: TeamId, athlete: AthleteId): Unit =
    verifyLegacyFacts(team, athlete)
    val point = PitchPoint(12, 34)
    val clock = MatchClock(12, 1, Some(4))
    val oldFrame = frame.asJson.mapObject(_.remove("motion").remove("control").remove("phase")
      .remove("engineStep").remove("intermediate").add("ball", point.asJson))
    assert(oldFrame.as[MatchFrame] == Right(MatchFrame(frame.clock, frame.homePlan, frame.awayPlan,
      BallMotion(point, None, None, None), frame.players)))
    val oldPass = Json.obj("clock" -> clock.asJson, "action" -> Json.obj("Pass" -> Json.obj(
      "teamId" -> team.asJson, "passer" -> athlete.asJson, "target" -> point.asJson)))
    val legacy = oldPass.as[Timed[TimelineFact]].fold(throw _, identity)
    assert(legacy.fact == Pass(Touch(athlete, None, TouchKind.Unverified), None, Some(point)))
    val kick = Touch(athlete, Some(point), TouchKind.IntentionalKick)
    val shot = Shot(kick, None)
    val facts: Vector[TimelineFact] = Vector(Pass(kick, None, None), kick, Clearance(kick), shot, shot,
      Foul(team, Some(athlete), None, Some(point)), AdvantagePlayed(team), CardShown(athlete, CardColor.Yellow),
      RestartTaken(RestartKind.FreeKick, team, None, None), Goal(team, Some(GoalCredit.OwnGoalBy(athlete))),
      Recovery(team, athlete), PlanApplied(team, 0), Substitution(team, Vector(athlete), Vector.empty),
      HalfTime, FullTime)
    assert(Json.obj("Carry" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("Unknown" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("HalfTime" -> Json.obj(), "FullTime" -> Json.obj()).as[TimelineFact].isLeft)
    facts.foreach { fact =>
      val tag = fact.productPrefix
      assert(fact.asJson.asObject.exists(_.keys.toList == List(tag)))
    }
    assert((HalfTime: TimelineFact).asJson == Json.obj("HalfTime" -> Json.obj()))
    assert((shot: TimelineFact).asJson == Json.obj("Shot" -> shot.asJson))
    assert(Json.obj("Unknown" -> Json.obj()).as[TimelineFact].isLeft)
    assert(Json.obj("HalfTime" -> Json.obj(), "FullTime" -> Json.obj()).as[TimelineFact].isLeft)
    val timeline = legacy +: facts.map(fact => Timed(clock, fact, Some(7)))
    assert(timeline.asJson.as[Vector[Timed[TimelineFact]]] == Right(timeline))
    assert(BallContacts.verified(timeline) == Vector.fill(5)(Timed(clock, kick, Some(7))))
    assert(BallContacts.shots(timeline) == Vector.fill(2)(Timed(clock, shot, Some(7))))
    assert(Json.fromString("Invalid").as[TouchKind].isLeft)
    assert(BallControl(None).asJson.as[BallControl] == Right(BallControl(None)))

  private def verifyLegacyFacts(home: TeamId, player: AthleteId): Unit =
    val teamOnly = Json.obj("teamId" -> home.asJson)
    val withPlayer = teamOnly.mapObject(_.add("athleteId", player.asJson))
    val target = ShotTarget(100, 51, 1.2)
    val withTarget = withPlayer.mapObject(_.add("target", target.asJson))
    val legacy: Vector[(Json, TimelineFact)] = Vector(
      Json.obj("TeamGoal" -> teamOnly) -> Goal(home, None),
      Json.obj("Goal" -> withPlayer) -> Goal(home, Some(GoalCredit.ScoredBy(player))),
      Json.obj("Shot" -> withPlayer) -> Shot(Touch(player, None, TouchKind.Unverified), None),
      Json.obj("Shoot" -> withTarget) -> Shot(Touch(player, None, TouchKind.Unverified), Some(target))
    )
    legacy.foreach { (old, expected) =>
      assert(old.as[TimelineFact] == Right(expected))
      val clock = MatchClock(5, 1)
      assert(Json.obj("clock" -> clock.asJson, "action" -> old).as[Timed[TimelineFact]] == Right(Timed(clock, expected)))
      val current = expected.asJson
      assert(current.as[TimelineFact] == Right(expected))
      assert(current.asObject.exists(fields => !fields.contains("TeamGoal") && !fields.contains("Shoot")))
    }
