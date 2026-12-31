package services.system

import cats.effect.{IO, IOApp}
import io.circe.syntax.*
import services.athlete.objects.AthleteId
import services.career.api.CreateWorldMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldUpdate
import services.dressingroom.api.*
import services.dressingroom.objects.*
import services.matches.RequestMatch
import services.squad.api.AppointCoachMessage
import services.squad.objects.{Coach, CoachControl, CoachId, SquadMembership}
import services.system.api.APIMessage
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

object PlayerRequestTest extends IOApp.Simple:
  def run: IO[Unit] = branch(true) *> branch(false)

  private def branch(keep: Boolean): IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]) =
      db.runTransaction(message.plan).map(_.fold(e => throw new AssertionError(e), identity))
    def read = ok(ResolveRevisionMessage(world))
    def inbox = read.flatMap(at => ok(GetPlayerRequestsMessage(at, home)))
    val reserve = homeRoster.last.copy(id = AthleteId("not-registered"))
    val injured = reserve.copy(id = AthleteId("injured"),
      condition = reserve.condition.copy(unavailableUntil = Some(start.plusSeconds(50000))))
    val replacement = CoachId("replacement")
    val opening = setup.copy(athletes = athletes ++ Vector(reserve, injured),
      coaches = setup.coaches :+ Coach(replacement, "Replacement"),
      squads = setup.squads ++ Vector(reserve, injured).map(p => SquadMembership(p.id, home, start, None)))
    for
      opened <- ok(CreateWorldMessage(world, "open", opening))
      one <- ok(RequestMatch(write(opened, "one"), None))
      empty <- inbox
      two <- ok(RequestMatch(write(one, "two"), Some(0)))
      old <- read
      letters <- inbox
      _ <- IO {
        assert(empty.isEmpty && letters.map(_.athleteId).toSet == Set(substitute, reserve.id))
        assert(letters.forall(r => r.missed.size == 2 && r.status == RequestStatus.Waiting))
        assert(letters.asJson.as[Vector[PlayerRequest]].contains(letters))
      }
      three <- ok(RequestMatch(write(two, "three"), None))
      pending <- inbox
      _ <- IO(assert(pending.size == 2 && pending.forall(_.missed.size == 3)))
      letter = pending.find(_.athleteId == substitute).get
      reply = RespondToPlayerRequestMessage(write(three, "answer"), world.value, home, letter.id, RequestReply.Promise)
      denied <- db.runTransaction(reply.copy(actor = "other").plan)
      failed <- db.runTransaction(c => reply.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("rollback")): Either[CareerError, Unit])))
      rolledBack <- inbox
      answered <- ok(reply)
      replay <- ok(reply)
      duplicate <- db.runTransaction(reply.copy(write = write(answered, "again")).plan)
      promisedAt <- read
      talks <- ok(GetConversationsMessage(promisedAt, home))
      promised <- inbox
      _ <- IO {
        assert(denied.isLeft && failed.isLeft && rolledBack == pending && answered == replay && duplicate.isLeft)
        assert(talks.size == 1 && talks.head.initiatedBy.contains(ConversationSpeaker.Player))
        assert(promised.exists(r => r.id == letter.id && r.status == RequestStatus.Promised && r.scoreChange == 0))
      }
      another = pending.find(_.athleteId == reserve.id).get
      explained <- ok(reply.copy(write = write(answered, "other"), requestId = another.id,
        reply = if keep then RequestReply.Explain else RequestReply.Decline))
      four <- ok(RequestMatch(write(explained, "four"), Some(1799999)))
      halfway <- inbox
      five = RequestMatch(write(four, "five"), Some(if keep then 1800000 else 1))
      result <- ok(five)
      retry <- ok(five)
      latest <- read
      after <- inbox
      previous <- ok(GetPlayerRequestsMessage(old, home))
      edges <- ok(GetRelationshipsMessage(latest, home))
      _ <- IO {
        assert(halfway.find(_.id == letter.id).exists(r => r.status == RequestStatus.Promised && r.checked.size == 1))
        val r = after.find(_.id == letter.id).get
        val expected = if keep then 10 else -15
        assert(previous == letters && result == retry && result.asJson.as[WorldUpdate].contains(result))
        assert(r.checked.size == 2 && r.scoreChange == expected)
        assert(r.status == (if keep then RequestStatus.Fulfilled else RequestStatus.Broken))
        assert(after.size == 2 && after.find(_.id == another.id).exists(_.scoreChange == (if keep then 5 else -5)))
        assert(edges.contains(Relationship(home, RelationshipPerson.Player(substitute),
          RelationshipPerson.Coach(coach), expected)))
        assert(edges.distinctBy(r => (r.from, r.to)) == edges)
      }
      six <- ok(RequestMatch(write(result, "six"), None))
      seven <- ok(RequestMatch(write(six, "seven"), None))
      again <- inbox
      eight <- ok(RequestMatch(write(seven, "eight"), None))
      nine <- ok(RequestMatch(write(eight, "nine"), None))
      ten <- ok(RequestMatch(write(nine, "ten"), None))
      last = RequestMatch(write(ten, "eleven"), None)
      eleven <- ok(last)
      repeated <- ok(last)
      ignored <- inbox
      opinions <- read.flatMap(at => ok(GetRelationshipsMessage(at, home)))
      _ <- IO {
        assert(repeated == eleven)
        assert(ignored.exists(r => r.athleteId == substitute && r.missed.size == 6 && r.scoreChange == -10))
        assert(opinions.contains(Relationship(home, RelationshipPerson.Player(substitute),
          RelationshipPerson.Coach(coach), if keep then 0 else -25)))
      }
      changed <- ok(AppointCoachMessage(write(eleven, "replace"), world.value, home, replacement, CoachControl.Player))
      hidden <- inbox
      privateTalks <- read.flatMap(at => ok(GetConversationsMessage(at, home)))
      _ <- IO {
        assert(again.exists(_.status == RequestStatus.Waiting))
        assert(changed.events.collect {
          case CareerEvent.PlayerRequestChanged(_, id, _, RequestStatus.Cancelled, delta) => id -> delta
        }.contains(substitute -> 0))
        assert(hidden.isEmpty && privateTalks.isEmpty)
      }
    yield ()
  }
