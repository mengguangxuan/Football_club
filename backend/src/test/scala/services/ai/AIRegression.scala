package services.ai

import cats.effect.{Deferred, IO, IOApp, Ref}
import io.circe.Json
import scala.concurrent.duration.*
import services.ai.api.{AIService, GenerateStructuredMessage}
import services.ai.objects.{AIError, AIRequest, DialogueTurn}
import services.ai.utils.AIConfig
import CodexLiveSmoke.{Reply, schema, given}

object AIRegression extends IOApp.Simple:
  private val req = AIRequest("coach", "hello")
  private val config = AIConfig(parallelism = 1, waiting = 0)
  private val structured = GenerateStructuredMessage[Reply](req, schema)

  private def response(text: String) =
    AIService.create(config, (_, _) => IO.pure(Right(text))).flatMap(structured.planWith)

  private def validation = for
    _ <- IO {
      assert(AIConfig.load(Map.empty).model == "gpt-6-luna")
      assert(AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "  ")).model == "gpt-6-luna")
      assert(AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "gpt-6.3-astra")).model == "gpt-6.3-astra")
    }
    valid <- response("""{"action":"offer","fee":12}""")
    _ <- IO(assert(valid.contains(Reply("offer", 12L))))
    _ <- List("not json", "{}", """{"action":"buy","fee":12}""",
      """{"action":"offer","fee":"12"}""", """{"action":"offer","fee":12,"extra":true}""")
      .foldLeft(IO.unit)((prev, text) => prev *> response(text).map(r => assert(r == Left(AIError.InvalidOutput))))
    disabled <- AIService.create(config.copy(enabled = false), (_, _) => IO.never)
    off <- disabled.generate(req, None)
    invalid <- GenerateStructuredMessage[Json](req, Json.obj()).planWith(disabled)
    _ <- IO(assert(off == Left(AIError.Disabled) && invalid == Left(AIError.InvalidRequest)))
    seen <- Ref.of[IO, Vector[String]](Vector.empty)
    client <- AIService.create(config, (prompt, _) => seen.update(_ :+ prompt).as(Right("ok")))
    _ <- client.generate(req.copy(history = Vector(DialogueTurn("other-team", "previous"))), None)
    _ <- client.generate(req, None)
    blocked <- client.generate(req.copy(input = "a" * 65537), None)
    prompts <- seen.get
    _ <- IO(assert(prompts.size == 2 && prompts.head.contains("other-team") &&
      !prompts.last.contains("other-team") && blocked == Left(AIError.InvalidRequest)))
  yield ()

  private def limits = for
    started <- Deferred[IO, Unit]
    service <- AIService.create(config, (s, _) =>
      if s.contains("suspend-turn") then started.complete(()) *> IO.never else IO.pure(Right("ok")))
    fiber <- service.generate(req.copy(input = "suspend-turn"), None).start
    _ <- started.get
    full <- service.generate(req, None)
    _ <- fiber.cancel
    freed <- service.generate(req, None)
    _ <- IO(assert(full == Left(AIError.Busy) && freed.contains("ok")))
    slow <- AIService.create(config.copy(timeout = 80.millis), (_, _) => IO.never)
    timed <- slow.generate(req, None)
    _ <- IO(assert(timed == Left(AIError.Timeout)))
    attempts <- Ref.of[IO, Int](0)
    flaky <- AIService.create(config, (_, _) => attempts.getAndUpdate(_ + 1).map { i =>
      if i == 0 then Left(AIError.Transient) else Right("ok")
    })
    result <- flaky.generate(req, None)
    count <- attempts.get
    _ <- IO(assert(result.contains("ok") && count == 2))
    _ <- attempts.set(0)
    single <- GenerateStructuredMessage[Reply](req, schema, retryTransient = false).planWith(flaky)
    used <- attempts.get
    _ <- IO(assert(single == Left(AIError.Transient) && used == 1))
  yield ()

  private def queued = for
    release <- Deferred[IO, Unit]
    started <- Deferred[IO, Unit]
    active <- Ref.of[IO, Int](0)
    peak <- Ref.of[IO, Int](0)
    service <- AIService.create(config.copy(waiting = 2), (_, _) =>
      active.updateAndGet(_ + 1).bracket { n =>
        peak.update(_.max(n)) *> started.complete(()) *> release.get.as(Right("ok"))
      }(_ => active.update(_ - 1)))
    first <- service.generate(req, None).start
    _ <- started.get
    second <- service.generate(req, None).start
    third <- service.generate(req, None).start
    _ <- release.complete(())
    a <- first.joinWithNever
    b <- second.joinWithNever
    c <- third.joinWithNever
    max <- peak.get
    _ <- IO(assert(max == 1 && List(a,b,c).forall(_.contains("ok"))))
  yield ()

  def run: IO[Unit] = (validation *> limits *> queued).timeout(10.seconds)
