package services.system

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.Using

/** Disallow foreign tables, private rules and retired world aggregates. */
object BoundaryRegression:
  private val foreign = raw"services\.(\w+)\.(?:tables|utils)\b(?:\.[\w.]+)?".r
  private val wholeWorld = List("CareerState", "CareerChange", "CareerSnapshot", "WorldFrameTable", "WriteMatchFrameMessage")

  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val root = Path.of("src/main/scala/services")
    val current = Using.resource(Files.walk(root)) { stream =>
      stream.iterator.asScala.filter(_.toString.endsWith(".scala")).flatMap { path =>
        val relative = root.relativize(path).iterator.asScala.mkString("/")
        val owner = relative.takeWhile(_ != '/')
        val source = Files.readString(path)
        val privateAccess = foreign.findAllMatchIn(source).filter(m => m.group(1) != owner).map(_.matched)
        val global = wholeWorld.filter(name => source.contains(name))
        (privateAccess ++ global).map(target => s"$relative $target")
      }.toList.sorted
    }
    assert(current.isEmpty, "Dependencies outside service boundaries: " + current.mkString(", "))
    println("Service boundaries checked, no legacy references")
