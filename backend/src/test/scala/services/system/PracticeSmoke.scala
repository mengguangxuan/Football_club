package services.system

import cats.effect.{IO, IOApp}
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.apiTypes.WorldWrite
import services.tactics.api.PreviewTacticRehearsalMessage
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

object PracticeSmoke extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val t = CoachPlanFixture.revised
    val board = Board(TacticDraft(t.formation,t.instructions,t.entries),a.lineup.starters)
    val spots = slots.map(s => RehearsalSpot(s.point))
    val opponents = slots.map(s => RehearsalSpot(FormationPoint(100-s.point.x,100-s.point.y)))
    val setup = RehearsalSetup(spots, opponents, None, 42, true)
    val scene = Scene(Some(ScoreState.Level), PossessionCase.Ours(Some(AttackPhase.Transition),
      OwnHolder.Player(homeRoster(5).id)), None, Vector.empty)
    for
      _ <- db.initialize(VersionedStore.initialize)
      _ <- db.runTransaction(CreateVersionedCareerMessage(WorldWrite(world,-1,"practice"),world.value,SeasonData.opening).plan)
      before <- db.runTransaction(ResolveRevisionMessage(world).plan)
      run <- db.runTransaction(PreviewTacticRehearsalMessage(before.toOption.get,home,board,scene,setup).plan)
      answer <- run.fold(err => IO.raiseError(new AssertionError(err)), identity)
      _ <- IO {
        val playback = answer.fold(err => throw new AssertionError(err), _.replay)
        assert(playback.frames.head.holder == 5 && playback.frames.last.ms > 0)
        assert(playback.frames.last.players != playback.frames.head.players)
        assert(playback.frames.last.opponents != playback.frames.head.opponents)
      }
      after <- db.runTransaction(ResolveRevisionMessage(world).plan)
      _ <- IO(assert(after == before))
    yield ()
  }
