package services.system

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.Using

/** Track legacy dependencies by caller and target. Delete entries as the services migrate. */
object BoundaryRegression:
  private val foreign = raw"services\.(\w+)\.(?:tables|utils)\b(?:\.[\w.]+)?".r
  private val wholeWorld = List("CareerState", "CareerChange", "CareerSnapshot", "WorldFrameTable.write")

  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val root = Path.of("src/main/scala/services")
    val current = Using.resource(Files.walk(root)) { stream =>
      stream.iterator.asScala.filter(_.toString.endsWith(".scala")).flatMap { path =>
        val relative = root.relativize(path).iterator.asScala.mkString("/")
        val owner = relative.takeWhile(_ != '/')
        val source = Files.readString(path)
        val privateAccess = foreign.findAllMatchIn(source).filter(m => m.group(1) != owner).map(_.matched)
        val global = wholeWorld.filter(name => owner != "career" && source.contains(name))
        (privateAccess ++ global).map(target => s"$relative $target")
      }.toList.sorted
    }
    val legacy = Files.readAllLines(Path.of("src/test/resources/legacy-boundaries.txt")).asScala.toList
    val added = current.diff(legacy)
    val removed = legacy.diff(current)
    assert(added.isEmpty, "New dependencies outside service boundaries: " + added.mkString(", "))
    assert(removed.isEmpty, "Remove obsolete legacy entries: " + removed.mkString(", "))
    println(s"Service boundaries checked, ${legacy.size} legacy references left")
