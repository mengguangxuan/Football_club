package services.ai.api

import cats.effect.IO
import cats.effect.std.Semaphore
import io.circe.Json
import java.nio.charset.StandardCharsets.UTF_8
import java.util.concurrent.atomic.AtomicReference
import scala.concurrent.duration.*
import services.ai.objects.{AIError, AIRequest}
import services.ai.utils.{AIConfig, CodexClient, Prompt}

private[ai] final class AIService private (
    config: AIConfig, admission: Semaphore[IO], slots: Semaphore[IO], send: AIService.Transport):
  private def attempt(model: String, prompt: String, schema: Option[Json], left: Int): IO[Either[AIError, String]] =
    IO.defer(send(model, prompt, schema)).flatMap {
      case Left(AIError.Transient) if left > 0 =>
        IO.sleep(250.millis * (config.retries - left + 1)) *> attempt(model, prompt, schema, left - 1)
      case Right(text) if text.trim.isEmpty || text.getBytes(UTF_8).length > 65536 =>
        IO.pure(Left(AIError.InvalidOutput))
      case result => IO.pure(result.map(_.trim))
    }

  def generate(request: AIRequest, schema: Option[Json]): IO[Either[AIError, String]] =
    execute[String](request, schema)(Right(_))

  def execute[A](request: AIRequest, schema: Option[Json], retryTransient: Boolean = true)(
      decode: String => Either[AIError, A]): IO[Either[AIError, A]] =
    val kind = if schema.isDefined then "structured" else "text"
    val model = config.modelFor(request.task)
    val job: IO[Either[AIError, String]] = IO.defer {
      val prompt = Prompt.render(request)
      if !config.enabled then IO.pure(Left(AIError.Disabled))
      else if request.instructions.isBlank || request.history.size > 32 ||
          prompt.getBytes(UTF_8).length > 65536 then IO.pure(Left(AIError.InvalidRequest))
      else admission.tryAcquire.bracket {
        case false => IO.pure(Left(AIError.Busy): Either[AIError, String])
        case true => slots.permit.use(_ => attempt(model, prompt, schema, if retryTransient then config.retries else 0))
      }(taken => if taken then admission.release else IO.unit)
    }
    job.map(_.flatMap(decode)).timeoutTo(config.timeout, IO.pure(Left(AIError.Timeout)))
      .handleError(_ => Left(AIError.Failed)).timed.flatMap { (elapsed, result) =>
        val status = result.fold(_.toString, _ => "OK")
        IO.println(s"AI task=${request.task} model=$model mode=$kind status=$status elapsedMs=${elapsed.toMillis}").as(result)
      }

private[ai] object AIService:
  type Transport = (String, String, Option[Json]) => IO[Either[AIError, String]]
  private val instance = new AtomicReference[AIService]()
  def shared: IO[AIService] = IO.defer {
    Option(instance.get()).fold {
      val config = AIConfig.load(sys.env)
      create(config, CodexClient.run(config, _, _, _)).map { service =>
        instance.compareAndSet(null, service)
        instance.get()
      }
    }(IO.pure)
  }

  def create(config: AIConfig, send: Transport): IO[AIService] =
    for
      admission <- Semaphore[IO](config.parallelism + config.waiting)
      slots <- Semaphore[IO](config.parallelism)
    yield new AIService(config, admission, slots, send)
