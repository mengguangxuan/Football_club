package services.dressingroom

import cats.effect.IO
import services.dressingroom.utils.RelationshipRules
import java.time.Instant
import services.dressingroom.objects.{AthleteActionKind, PublicStatementChannel, PublicStatementStance, Relationship, RelationshipKind, RelationshipPerson}
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.{MatchAppearances, PlayingTime}
import services.athlete.objects.AthleteId
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}

object TacticalRegression:
  def verify: IO[Unit] =
    val home = TeamId("home")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val unused = PlayingTime(athleteId, false, None)
    val state = Vector.empty[Relationship]
    val extended = (1 to 9).map(i => MatchAppearances(MatchId(s"match-$i"), Vector(unused))).toVector
    val matches = extended.take(3)
    def review(current: Vector[Relationship], games: Vector[MatchAppearances]) = IO {
      val (next, actions) = RelationshipRules.afterMatch(current, at, appointment, games.reverse)
      next -> actions.map(_.kind)
    }
    def entry(ms: Int) = MatchAppearances(MatchId("match-4"), Vector(unused.copy(durationMs = Some(ms))))
    for
      second <- review(state, matches.take(2))
      third <- review(state, matches)
      (after, actions) = third
      zero <- review(after, matches :+ entry(0))
      brief <- review(after, matches :+ entry(1))
      fourth <- review(after, matches :+ entry(2700000))
      sixth <- review(after, extended.take(6))
      (escalated, publicActions) = sixth
      ninth <- review(escalated, extended)
    yield
      assert(second._2 == Vector(AthleteActionKind.RequestMeeting(coachId)))
      assert(actions == Vector(AthleteActionKind.RaisePlayingTimeConcern(coachId, matches.map(_.matchId))))
      assert(after == Vector(Relationship(home, RelationshipPerson.Player(athleteId), RelationshipPerson.Coach(coachId),
        RelationshipKind.PlayingTimeGrievance)))
      assert(zero._1 == after)
      assert(brief._1.isEmpty)
      assert(fourth._1.isEmpty && fourth._2.isEmpty)
      val statement = publicActions.collectFirst { case AthleteActionKind.SpeakPublicly(value) => value }.get
      assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
      assert(statement.matchId.contains(extended(5).matchId) && statement.about.contains(RelationshipPerson.Coach(coachId)))
      assert(escalated.exists(_.kind == RelationshipKind.Distrust))
      assert(ninth._2 == Vector(AthleteActionKind.RequestTransfer(home)))
