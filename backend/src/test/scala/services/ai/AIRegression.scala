package services.ai

import cats.effect.{Deferred, IO, IOApp, Ref}
import io.circe.{Json, JsonObject}
import scala.concurrent.duration.*
import services.ai.api.{AIService, GenerateStructuredMessage, GenerateTextMessage}
import services.ai.objects.{AIError, AIRequest, AITask, DialogueTurn}
import services.ai.utils.AIConfig
import CodexLiveSmoke.{Reply, connection, schema, given}

object AIRegression extends IOApp.Simple:
  private val req = AIRequest("coach", "hello")
  private val config = AIConfig(parallelism = 1, waiting = 0)
  private val structured = GenerateStructuredMessage[Reply](req, schema)

  private def first[A](message: GenerateStructuredMessage[A], service: AIService) =
    message.planWith(IO.pure(service)).flatMap(_(JsonObject.empty))

  private def response(text: String) =
    AIService.create(config, (_, _, _) => IO.pure(Right(text))).flatMap(first(structured, _))

  private def deferred = for
    // Invalid inputs exercise both public plans without ever contacting a live model.
    text <- connection.use(GenerateTextMessage(req.copy(instructions = "")).plan)
    invalid <- connection.use(GenerateStructuredMessage[Json](req, Json.obj()).plan)
    rejected <- text
    badSchema <- invalid(JsonObject.empty)
    _ <- IO(assert((rejected == Left(AIError.InvalidRequest) || rejected == Left(AIError.Disabled)) &&
      badSchema == Left(AIError.InvalidRequest)))
    calls <- Ref.of[IO, Vector[String]](Vector.empty)
    fake <- AIService.create(config, (_, prompt, _) =>
      calls.update(_ :+ prompt).as(Right("""{"action":"offer","fee":12}""")))
    request = req.copy(context = Json.obj("club" -> Json.fromString("home")))
    turn <- structured.copy(request = request).planWith(IO.pure(fake))
    _ <- calls.get.map(log => assert(log.isEmpty))
    initial <- turn(JsonObject.empty)
    reviewed <- turn(JsonObject("review" -> Json.True, "club" -> Json.fromString("away")))
    prompts <- calls.get
    _ <- IO {
      assert(initial.contains(Reply("offer", 12L)) && reviewed == initial)
      assert(prompts.size == 2 && !prompts.head.contains("review") && prompts.last.contains("review"))
      assert(prompts.forall(p => p.contains("home") && !p.contains("away")))
    }
    failed <- AIService.create(config, (_, _, _) => IO.raiseError(new IllegalStateException("offline")))
    error <- first(structured, failed)
    _ <- IO(assert(error == Left(AIError.Failed)))
  yield ()

  private def validation = for
    _ <- IO {
      assert(AIConfig.load(Map.empty).model == "gpt-6-luna")
      assert(AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "  ")).model == "gpt-6-luna")
      assert(AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "gpt-6.3-astra")).model == "gpt-6.3-astra")
    }
    routed <- Ref.of[IO, Vector[String]](Vector.empty)
    router <- AIService.create(config, (model, _, _) =>
      routed.update(_ :+ model).as(Right("""{"action":"offer","fee":12}""")))
    _ <- first(structured, router)
    _ <- first(structured.copy(request = req.copy(task = AITask.TacticTranslation)), router)
    _ <- first(structured, router)
    models <- routed.get
    _ <- IO {
      assert(models == Vector("gpt-6-luna", "gpt-6.3-astra", "gpt-6-luna"))
      val custom = AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "general", "FOOTBALL_AI_TACTICS_MODEL" -> "tactics"))
      assert(custom.modelFor(AITask.General) == "general" && custom.modelFor(AITask.TacticTranslation) == "tactics")
      assert(AIConfig.load(Map("FOOTBALL_AI_MODEL" -> "general", "FOOTBALL_AI_TACTICS_MODEL" -> " "))
        .modelFor(AITask.TacticTranslation) == "gpt-6.3-astra")
    }
    valid <- response("""{"action":"offer","fee":12}""")
    _ <- IO(assert(valid.contains(Reply("offer", 12L))))
    _ <- List("not json", "{}", """{"action":"buy","fee":12}""",
      """{"action":"offer","fee":"12"}""", """{"action":"offer","fee":12,"extra":true}""")
      .foldLeft(IO.unit)((prev, text) => prev *> response(text).map(r => assert(r == Left(AIError.InvalidOutput))))
    disabled <- AIService.create(config.copy(enabled = false), (_, _, _) => IO.never)
    off <- disabled.generate(req, None)
    invalid <- first(GenerateStructuredMessage[Json](req, Json.obj()), disabled)
    _ <- IO(assert(off == Left(AIError.Disabled) && invalid == Left(AIError.InvalidRequest)))
    seen <- Ref.of[IO, Vector[String]](Vector.empty)
    client <- AIService.create(config, (_, prompt, _) => seen.update(_ :+ prompt).as(Right("ok")))
    _ <- client.generate(req.copy(history = Vector(DialogueTurn("other-team", "previous"))), None)
    _ <- client.generate(req, None)
    blocked <- client.generate(req.copy(input = "a" * 65537), None)
    prompts <- seen.get
    _ <- IO(assert(prompts.size == 2 && prompts.head.contains("other-team") &&
      !prompts.last.contains("other-team") && blocked == Left(AIError.InvalidRequest)))
  yield ()

  private def limits = for
    started <- Deferred[IO, Unit]
    service <- AIService.create(config, (_, s, _) =>
      if s.contains("suspend-turn") then started.complete(()) *> IO.never else IO.pure(Right("ok")))
    fiber <- service.generate(req.copy(input = "suspend-turn"), None).start
    _ <- started.get
    full <- service.generate(req, None)
    _ <- fiber.cancel
    freed <- service.generate(req, None)
    _ <- IO(assert(full == Left(AIError.Busy) && freed.contains("ok")))
    slow <- AIService.create(config.copy(timeout = 80.millis), (_, _, _) => IO.never)
    timed <- first(structured, slow)
    _ <- IO(assert(timed == Left(AIError.Timeout)))
    attempts <- Ref.of[IO, Int](0)
    flaky <- AIService.create(config, (_, _, _) => attempts.getAndUpdate(_ + 1).map { i =>
      if i == 0 then Left(AIError.Transient) else Right("ok")
    })
    result <- flaky.generate(req, None)
    count <- attempts.get
    _ <- IO(assert(result.contains("ok") && count == 2))
    _ <- attempts.set(0)
    single <- first(structured.copy(retryTransient = false), flaky)
    used <- attempts.get
    _ <- IO(assert(single == Left(AIError.Transient) && used == 1))
  yield ()

  private def queued = for
    release <- Deferred[IO, Unit]
    started <- Deferred[IO, Unit]
    active <- Ref.of[IO, Int](0)
    peak <- Ref.of[IO, Int](0)
    service <- AIService.create(config.copy(waiting = 2), (_, _, _) =>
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

  def run: IO[Unit] = (deferred *> validation *> limits *> queued).timeout(10.seconds)
