package services.ai.utils

import cats.effect.{IO, Resource}
import io.circe.Json
import io.circe.parser.parse
import io.circe.syntax.*
import java.nio.charset.StandardCharsets.UTF_8
import java.util.concurrent.TimeUnit
import services.ai.objects.AIError

private[ai] object CodexClient:
  private def worker(config: AIConfig): Resource[IO, Process] =
    val prefix = config.distro.toList.flatMap(d => List("wsl.exe", "--distribution", d, "--exec"))
    val command = prefix ++ List(config.python, "tools/codex_bridge.py")
    Resource.make(IO.blocking {
      new ProcessBuilder(command*).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    })(process => IO.blocking {
      // EOF tells the bridge to terminate the Codex process group before we release the slot.
      try process.getOutputStream.close() catch case _: java.io.IOException => ()
      if !process.waitFor(3, TimeUnit.SECONDS) then process.destroyForcibly().waitFor()
      process.getInputStream.close()
    })

  def run(config: AIConfig, model: String, prompt: String, schema: Option[Json]): IO[Either[AIError, String]] =
    val body = Json.obj("prompt" -> prompt.asJson, "schema" -> schema.asJson,
      "model" -> model.asJson, "executable" -> config.executable.asJson)
    worker(config).use { process =>
      val exchange = IO.blocking {
        process.getOutputStream.write((body.noSpaces + "\n").getBytes(UTF_8))
        process.getOutputStream.flush()
        val bytes = process.getInputStream.readNBytes(400000)
        if process.waitFor() != 0 then Left(AIError.Failed)
        else response(new String(bytes, UTF_8))
      }
      // Blocking pipe reads finish on EOF. Let the resource finalizer signal cancellation first.
      exchange.start.flatMap(_.joinWithNever)
    }.handleError {
      case _: java.io.IOException => Left(AIError.Unavailable)
      case _ => Left(AIError.Failed)
    }

  private def response(raw: String): Either[AIError, String] =
    parse(raw).left.map(_ => AIError.InvalidOutput).flatMap { json =>
      val cursor = json.hcursor
      cursor.get[String]("text").left.map { _ =>
        cursor.get[String]("error").toOption.flatMap(name => AIError.values.find(_.toString == name))
          .getOrElse(AIError.Failed)
      }
    }
