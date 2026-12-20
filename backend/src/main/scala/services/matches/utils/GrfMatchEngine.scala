package services.matches.utils

import services.career.objects.CareerError
import services.matches.objects.*
import services.squad.objects.Position
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.parser.decode
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.util.concurrent.TimeUnit
import scala.jdk.CollectionConverters.*
import scala.util.Using

private[matches] object GrfMatchEngine:
  private enum EventKind:
    case Goal, OwnGoal, Recovery, Touch, Pass, Shot, Foul, Yellow, Red, AdvantagePlayed

  private final case class Slot(x: Double, y: Double, role: String)
  private final case class Request(seed: Int, startSecond: Int, endSecond: Int, teams: Vector[Vector[Slot]], snapshot: Option[String])
  private final case class Sample(point: PitchPoint, movement: PitchDirection)
  private final case class Reading(ownerSide: Int, ownerSlot: Int, phase: PlayPhase)
  private final case class Observation(
    second: Int, step: Int, ball: BallMotion, teams: Vector[Vector[Sample]],
    ownerSide: Int, ownerSlot: Int, phase: PlayPhase, intermediate: Vector[Reading]
  )
  private final case class Event(kind: EventKind, second: Int, step: Int, side: Int, player: Option[Int],
    other: Option[Int], point: Option[PitchPoint], touch: Option[TouchKind])
  private final case class Response(
    score: MatchResult,
    snapshot: Option[String],
    frames: Vector[Observation],
    events: Vector[Event],
    tracksShots: Boolean,
    tracksContacts: Boolean
  )
  private given Encoder[Slot] = deriveEncoder
  private given Encoder[Request] = deriveEncoder
  private given Decoder[Sample] = deriveDecoder
  private given Decoder[Reading] = deriveDecoder
  private given Decoder[Observation] = deriveDecoder
  private given Decoder[EventKind] = Decoder.decodeString.emap { name =>
    EventKind.values.find(_.toString == name).toRight(s"Unknown GRF event: $name")
  }
  private given Decoder[Event] = deriveDecoder
  private given Decoder[Response] = deriveDecoder

  def advance(seed: Long, fixture: Match, detail: DetailedMatch, snapshot: Option[String]):
    IO[Either[CareerError, (DetailedMatch, Vector[MatchFrame], Option[String])]] =
    val start = detail.clock.minute * 60
    val end = if start < 45 * 60 then 45 * 60 else 90 * 60
    if start > 0 && snapshot.isEmpty then IO.pure(Left(CareerError.InvalidState("缺少这场比赛的 GRF 续跑状态。")))
    else
      val teams = Vector(fixture.home, fixture.away)
      val indices = teams.map(team => detail.plans.lastIndexWhere(_.teamId == team))
      val initialSlots = teams.map(team => detail.plans.find(_.teamId == team).get.tactic.formation.slots)
      val players = indices.zip(initialSlots).map { (index, slots) =>
        val bySlot = detail.plans(index).lineup.starters.map(entry => entry.slotId -> entry.athleteId).toMap
        slots.map(slot => bySlot(slot.id))
      }
      val request = Request(((seed ^ fixture.id.value.hashCode.toLong) & 0x7fffffffL).toInt, start, end,
        initialSlots.map(_.map(slot => Slot(slot.inPossession.x, slot.inPossession.y, role(slot)))), snapshot)
      IO.blocking(run(request)).attempt.map {
        case Left(error) =>
          System.err.println(s"GRF match ${fixture.id.value} at minute ${detail.clock.minute}: ${error.getMessage}")
          Left(CareerError.InvalidState("GRF 暂时无法推进比赛，请检查后端的引擎配置和日志。比赛进度已保留。"))
        case Right(result) =>
          val seconds = ((if start == 0 then 0 else start + 5) to end by 5).toVector
          def validOwner(side: Int, slot: Int): Boolean =
            (side == -1 && slot == -1) || players.lift(side).exists(_.indices.contains(slot))
          val validFrames = result.frames.map(_.second) == seconds && result.frames.forall { frame =>
            frame.teams.map(_.size) == players.map(_.size) &&
              validOwner(frame.ownerSide, frame.ownerSlot) &&
              frame.intermediate.forall(r => validOwner(r.ownerSide, r.ownerSlot))
          }
          val validEvents = result.events.forall { event =>
            seconds.contains(event.second) && players.lift(event.side).exists { lineup =>
              event.kind match
                case EventKind.Goal => event.player.forall(lineup.indices.contains)
                case EventKind.OwnGoal => event.player.exists(players(1 - event.side).indices.contains)
                case kind => event.player.exists(lineup.indices.contains) && (kind match
                  case EventKind.Pass => event.other.forall(lineup.indices.contains) && event.touch.isDefined
                  case EventKind.Touch => event.touch.isDefined
                  case EventKind.Foul => event.other.forall(players(1 - event.side).indices.contains)
                  case _ => true)
            }
          }
          val valid = validFrames && validEvents && (result.snapshot.isDefined == (end < 90 * 60))
          if !valid then Left(CareerError.InvalidState("GRF 返回的比赛片段不完整。比赛进度已保留。"))
          else
            val timeline = result.events.groupBy(_.second)
            val events = Vector.newBuilder[Timed[TimelineFact]]
            val keyframes = Vector.newBuilder[MatchFrame]
            val playback = result.frames.map { observation =>
              val second = observation.second
              val observed = timeline.getOrElse(second, Vector.empty)
              val facts = observed.map[TimelineFact] { event =>
                val team = teams(event.side)
                val lineup = players(event.side)
                val opponents = players(1 - event.side)
                def actor = lineup(event.player.get)
                def contact = Touch(actor, event.point, event.touch.getOrElse(TouchKind.Unknown))
                event.kind match
                  case EventKind.Goal => Goal(team, event.player.map(i => GoalCredit.ScoredBy(lineup(i))))
                  case EventKind.OwnGoal => Goal(team, Some(GoalCredit.OwnGoalBy(opponents(event.player.get))))
                  case EventKind.Recovery => Recovery(team, actor)
                  case EventKind.Touch => contact
                  case EventKind.Pass => Pass(contact, event.other.map(lineup), None)
                  case EventKind.Shot => Shot(contact, None)
                  case EventKind.Foul => Foul(team, Some(actor), event.other.map(opponents), event.point)
                  case EventKind.Yellow => CardShown(actor, CardColor.Yellow)
                  case EventKind.Red => CardShown(actor, CardColor.Red)
                  case EventKind.AdvantagePlayed => AdvantagePlayed(team)
              } ++ Option.when(second == 45 * 60)(HalfTime) ++ Option.when(second == 90 * 60)(FullTime)
              facts.zipWithIndex.foreach { (fact, index) =>
                events += Timed(clock(second, index + 1), fact, observed.lift(index).map(_.step))
              }
              val samples = players.zip(observation.teams).flatMap { (ids, points) => ids.zip(points) }
              val positions = samples.map((id, sample) => PlayerPosition(id, sample.point))
              val motion = samples.map((id, sample) => PlayerMotion(id, sample.movement))
              val controller = players.lift(observation.ownerSide).flatMap(_.lift(observation.ownerSlot))
              val readings = observation.intermediate.map { r =>
                ControlReading(BallControl(players.lift(r.ownerSide).flatMap(_.lift(r.ownerSlot))), r.phase)
              }
              val frame = MatchFrame(clock(second, facts.size), indices(0), indices(1), observation.ball,
                positions, Some(motion), Some(BallControl(controller)), Some(observation.phase), Some(observation.step),
                Some(readings))
              if second % 60 == 0 || facts.exists {
                case _: Goal | _: Shot | _: Foul | _: CardShown => true
                case _ => false
              } then keyframes += frame.copy(intermediate = None)
              frame
            }
            val tracksWholeMatch = result.tracksShots && (start == 0 || detail.shotTrackingComplete.contains(true))
            val allContacts = result.tracksContacts && (start == 0 || detail.contactTrackingComplete.contains(true))
            Right((detail.copy(clock = playback.last.clock, score = result.score,
              events = detail.events ++ events.result(), frames = detail.frames ++ keyframes.result(),
              shotTrackingComplete = Some(tracksWholeMatch), contactTrackingComplete = Some(allContacts)), playback, result.snapshot))
      }

  private def clock(second: Int, sequence: Int): MatchClock = MatchClock(second / 60, sequence, Some(second % 60))

  private[matches] def role(slot: FormationSlot): String = slot.position match
    case Position.Goalkeeper => "GK"
    case Position.CentreBack => "CB"
    case Position.FullBack => if slot.inPossession.y < 50 then "LB" else "RB"
    case Position.DefensiveMidfield => "DM"
    case Position.CentralMidfield => "CM"
    case Position.AttackingMidfield => "AM"
    case Position.Winger => if slot.inPossession.y < 50 then "LM" else "RM"
    case Position.Striker => "CF"

  private def run(request: Request): Response =
    decode[Response](invoke("grf_match.py", request.asJson)).fold(throw _, identity)

  private[matches] def invoke(workerFile: String, request: io.circe.Json): String =
    val directory = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "grf-match-")
    try
      val input = Files.writeString(directory.resolve("request.json"), request.noSpaces)
      val output = directory.resolve("result.json")
      val log = directory.resolve("worker.log")
      val distro = sys.env.get("FOOTBALL_GRF_WSL_DISTRO").filter(_.nonEmpty)
      val python = sys.env.getOrElse("FOOTBALL_GRF_PYTHON", if distro.isDefined then "python3" else "python")
      val prefix = distro.toVector.flatMap(value => Vector("wsl.exe", "--distribution", value, "--exec"))
      val paths = Vector(Path.of("tools", workerFile), input, output).map(_.toString.replace('\\', '/'))
      val worker = new ProcessBuilder((prefix ++ Vector(python) ++ paths).asJava)
        .redirectErrorStream(true).redirectOutput(log.toFile).start()
      try
        if !worker.waitFor(45, TimeUnit.SECONDS) then throw new IllegalStateException("GRF worker timed out")
        if worker.exitValue() != 0 then throw new IllegalStateException(Files.readString(log).takeRight(2000))
      finally
        if worker.isAlive then worker.destroyForcibly()
      Files.readString(output)
    finally
      Using.resource(Files.walk(directory)) { paths =>
        paths.iterator().asScala.toVector.reverseIterator.foreach(Files.deleteIfExists)
      }
