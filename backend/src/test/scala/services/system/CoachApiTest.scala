package services.system

import cats.effect.{IO, IOApp}
import io.circe.syntax.*
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.PreviewMatchPlanMessage
import services.system.api.APIMessage
import services.tactics.api.*
import services.tactics.objects.apiTypes.*
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

/** A read must not reserve a revision, even when a preview is rejected or prepares an AI job. */
object CoachApiTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    def ok[A](query: APIMessage[Either[CareerError,A]]) =
      db.runTransaction(query.plan).map(_.fold(e => throw new AssertionError(e), identity))
    for
      _ <- db.initialize(VersionedStore.initialize)
      _ <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, SeasonData.opening))
      at <- ok(ResolveRevisionMessage(world))
      caps <- ok(GetTacticCapabilitiesMessage(at, home))
      _ <- IO(assert(caps.withBall.size + caps.support.size + caps.defend.size == 9 && caps.runKinds.size == 3))
      _ <- db.runTransaction(GetTacticCapabilitiesMessage(at, away).plan).map(r => assert(r.isLeft))
      sample = CoachPlanFixture.revised.copy(version = 1)
      proposal = proposalFor(sample)
      valid <- ok(PreviewTacticMessage(at, home, proposal))
      _ <- IO(assert(valid.review.asInstanceOf[TacticReview.Ready].candidate == sample))
      invalid = proposalFor(sample.copy(entries = sample.entries ++ sample.entries))
      rejected <- ok(PreviewTacticMessage(at, home, invalid))
      _ <- IO(assert(rejected.review.isInstanceOf[TacticReview.Rejected]))
      draft = TacticDraft(sample.formation, sample.instructions, sample.entries)
      _ <- IO(assert(draft.asJson.mapObject(_.remove("entries")).as[TacticDraft].isLeft))
      _ <- IO(assert(draft.asJson.mapObject(_.add("instructions",
        draft.instructions.asJson.mapObject(_.remove("offenseWidth")))).as[TacticDraft].isLeft))
      scene = Scene(None, PossessionCase.Disputed, None, Vector.empty)
      simulation <- ok(PreviewBoardSituationMessage(at, home, Board(draft, a.lineup.starters), scene))
      _ <- IO(assert(simulation.evaluations.nonEmpty && simulation.evaluations.forall(_.status == EvaluationStatus.Missed)))
      board = Board(draft, a.lineup.starters)
      find = FindTriggerExampleMessage(at, home, board)
      example <- ok(find)
      _ <- IO(assert(example.scene.isDefined && example.matched.nonEmpty))
      _ <- db.runTransaction(find.copy(teamId = away).plan).map(r => assert(r.isLeft))
      wrong = Some(example.matched.head.copy(index = 999))
      _ <- db.runTransaction(find.copy(focus = wrong).plan).map(r => assert(r.isLeft))
      play = PreviewTacticRehearsalMessage(at, home, board, example.scene.get)
      preview <- ok(play)
      original <- ok(PreviewBoardSituationMessage(at, home, board, example.scene.get))
      _ <- IO(assert(preview.situation == original && preview.asJson.as[TacticRehearsal] == Right(preview)))
      ball = services.tactics.objects.FormationPoint(41, 12)
      defend = play.copy(scene = scene.copy(possession = PossessionCase.Theirs(None,Some(true)),
        ballLane = Some(BallLane.Left)), opponentBall = Some(ball))
      moved <- ok(defend)
      _ <- IO(assert(moved.ball.contains(ball)))
      _ <- db.runTransaction(defend.copy(opponentBall = Some(ball.copy(y = 80))).plan).map(r => assert(r.isLeft))
      _ <- db.runTransaction(defend.copy(opponentBall = Some(ball.copy(x = -1))).plan).map(r => assert(r.isLeft))
      _ <- db.runTransaction(defend.copy(scene = scene).plan).map(r => assert(r.isLeft))
      _ <- db.runTransaction(play.copy(focus = wrong).plan).map(r => assert(r.isLeft))
      _ <- db.runTransaction(play.copy(board = board.copy(assignments = board.assignments ++ board.assignments)).plan)
        .map(r => assert(r.isLeft))
      translate = TranslateCoachTacticMessage(at, home, Some(fixture), sample.formation, Some(a.lineup), None, "中场多直塞")
      _ <- ok(translate)
      _ <- db.runTransaction(translate.copy(instruction = " ").plan).map(r => assert(r.isLeft))
      save = SaveTacticMessage(WorldWrite(world, at.revision, "proposal"), world.value, home, proposal)
      _ <- db.runTransaction(save.copy(proposal = invalid).plan).map(r => assert(r.isLeft))
      unchanged <- ok(ResolveRevisionMessage(world))
      _ <- IO(assert(unchanged == at))
      _ <- ok(save)
      current <- ok(ResolveRevisionMessage(world))
      _ <- db.runTransaction(PreviewTacticMessage(current, home, proposal).plan).map(r => assert(r.isLeft))
      plan <- ok(PreviewMatchPlanMessage(current, fixture, home, a))
      _ <- IO(assert(plan.assignments.size == 5))
      _ <- db.runTransaction(PreviewMatchPlanMessage(current,fixture,home,
        a.copy(lineup = a.lineup.copy(starters = a.lineup.starters.tail))).plan).map(r => assert(r.isLeft))
      after <- ok(ResolveRevisionMessage(world))
      _ <- IO(assert(after == current && current.revision == at.revision + 1))
    yield ()
  }
