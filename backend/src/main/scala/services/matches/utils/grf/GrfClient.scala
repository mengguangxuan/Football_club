package services.matches.utils.grf

import io.circe.{Decoder, Json}
import io.circe.parser.decode
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.util.concurrent.TimeUnit
import scala.jdk.CollectionConverters.*
import scala.util.Using
import services.matches.utils.grf.protocol.{GrfRequest, GrfResponse}

private[matches] object GrfClient:
  def invoke(request: GrfRequest): GrfResponse =
    run[GrfResponse]("grf_manager.py", request.asJson)

  def run[A: Decoder](script: String, request: Json, interpreter: Option[String] = None): A =
    val directory = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "grf-match-")
    try
      val input = Files.writeString(directory.resolve("request.json"), request.noSpaces)
      val output = directory.resolve("result.json")
      val log = directory.resolve("worker.log")
      val distro = sys.env.get("FOOTBALL_GRF_WSL_DISTRO").filter(_.nonEmpty)
      val python = interpreter.orElse(sys.env.get("FOOTBALL_GRF_PYTHON")).getOrElse(if distro.isDefined then "python3" else "python")
      val prefix = distro.toVector.flatMap(value => Vector("wsl.exe", "--distribution", value, "--exec"))
      val paths = Vector(Path.of("tools", script), input, output).map(_.toString.replace('\\', '/'))
      val worker = new ProcessBuilder((prefix ++ Vector(python) ++ paths).asJava)
        .redirectErrorStream(true).redirectOutput(log.toFile).start()
      try
        if !worker.waitFor(120, TimeUnit.SECONDS) then throw new IllegalStateException("GRF worker timed out")
        if worker.exitValue() != 0 then throw new IllegalStateException(Files.readString(log).takeRight(2000))
      finally
        if worker.isAlive then worker.destroyForcibly()
      decode[A](Files.readString(output)).fold(throw _, identity)
    finally
      Using.resource(Files.walk(directory)) { paths =>
        paths.iterator().asScala.toVector.reverseIterator.foreach(Files.deleteIfExists)
      }
