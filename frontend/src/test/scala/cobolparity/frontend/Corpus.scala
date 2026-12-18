package cobolparity.frontend

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*
import scala.util.Using

/** The COBOL programs under corpus/, located through a system property the build sets. */
object Corpus:
  def dir: Path =
    val p = System.getProperty("cobolparity.corpus")
    require(p != null, "system property cobolparity.corpus is not set; run the tests through Gradle")
    Path.of(p)

  /** The .cbl files directly under corpus/(milestone)/`kind` for every milestone, sorted by name. */
  def programs(kind: String): Seq[Path] =
    entries(dir)
      .map(_.resolve(kind))
      .filter(Files.isDirectory(_))
      .flatMap(entries)
      .filter(_.getFileName.toString.endsWith(".cbl"))
      .sortBy(name)

  /** A program's path below corpus/, such as `m0/accepted/hello.cbl`. */
  def name(path: Path): String = dir.relativize(path).toString.replace('\\', '/')

  /** Every .cbl file anywhere under corpus/. */
  def everything: Seq[Path] =
    Using.resource(Files.walk(dir))(_.iterator.asScala.filter(_.toString.endsWith(".cbl")).toSeq).sortBy(name)

  private def entries(directory: Path): Seq[Path] =
    Using.resource(Files.list(directory))(_.iterator.asScala.toSeq)
