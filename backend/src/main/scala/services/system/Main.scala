package services.system

import cats.effect.{ExitCode, IO, IOApp, Resource}
import cats.effect.unsafe.implicits.global
import com.sun.net.httpserver.{HttpExchange, HttpServer}
import io.circe.Json
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Path
import java.util.Locale
import services.football.routes.FootballRoutes
import services.football.tables.WorldFrameTable.WorldFrameTableInitializer
import services.system.api.APIRoute

object Main extends IOApp:
  private val maxBodyBytes = 1024 * 1024

  def run(args: List[String]): IO[ExitCode] =
    val port = args.headOption.fold(8080)(_.toInt)
    val database = new Database(Path.of(sys.env.getOrElse("FOOTBALL_DB_PATH", "data/football.sqlite3")))
    for
      _ <- database.initialize(WorldFrameTableInitializer.initialize)
      _ <- server(port, database).use { http =>
        IO.println(s"Football backend listening on http://127.0.0.1:${http.getAddress.getPort}") *> IO.never[Unit]
      }
    yield ExitCode.Success

  private def server(port: Int, database: Database): Resource[IO, HttpServer] =
    val routes = FootballRoutes.apiMessages.map(route => route.name -> route).toMap
    Resource.make(IO.blocking {
      val http = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0)
      http.createContext("/", exchange => handle(exchange, routes, database).unsafeRunSync())
      http.start()
      http
    })(server => IO.blocking(server.stop(0)))

  private def handle(exchange: HttpExchange, routes: Map[String, APIRoute], database: Database): IO[Unit] =
    dispatch(exchange, routes, database).attempt.flatMap {
      case Right((status, json)) => send(exchange, status, json)
      case Left(error) =>
        IO(System.err.println(error.toString)) *>
          send(exchange, 500, APIRoute.errorBody("ServerError", "Request could not be completed"))
    }.guarantee(IO.blocking(exchange.close()))

  private def dispatch(exchange: HttpExchange, routes: Map[String, APIRoute], database: Database): IO[(Int, Json)] =
    val path = exchange.getRequestURI.getPath
    if path == "/health" && exchange.getRequestMethod == "GET" then
      IO.pure(200 -> Json.obj("status" -> Json.fromString("ok")))
    else if !path.startsWith("/api/") then
      IO.pure(404 -> APIRoute.errorBody("Missing", "Route not found"))
    else if exchange.getRequestMethod != "POST" then
      IO.pure(405 -> APIRoute.errorBody("Method", "Use POST"))
    else if !Option(exchange.getRequestHeaders.getFirst("Content-Type")).exists(
      _.takeWhile(_ != ';').trim.toLowerCase(Locale.ROOT) == "application/json"
    ) then IO.pure(415 -> APIRoute.errorBody("ContentType", "Use application/json"))
    else routes.get(path.stripPrefix("/api/")) match
      case None => IO.pure(404 -> APIRoute.errorBody("Missing", "Unknown API message"))
      case Some(route) =>
        IO.blocking(exchange.getRequestBody.readNBytes(maxBodyBytes + 1)).flatMap { bytes =>
          if bytes.length > maxBodyBytes then IO.pure(413 -> APIRoute.errorBody("BodySize", "Request body is too large"))
          else database.run(connection => route.run(new String(bytes, UTF_8), connection))
        }

  private def send(exchange: HttpExchange, status: Int, json: Json): IO[Unit] = IO.blocking {
    val bytes = json.noSpaces.getBytes(UTF_8)
    exchange.getResponseHeaders.set("Content-Type", "application/json; charset=utf-8")
    exchange.sendResponseHeaders(status, bytes.length.toLong)
    exchange.getResponseBody.write(bytes)
  }
