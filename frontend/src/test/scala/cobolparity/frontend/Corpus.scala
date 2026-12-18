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

  /** The .cbl files directly under corpus/`sub`, sorted by file name. */
  def programs(sub: String): Seq[Path] =
    Using.resource(Files.list(dir.resolve(sub))) { files =>
      files.iterator.asScala
        .filter(_.getFileName.toString.endsWith(".cbl"))
        .toSeq
        .sortBy(_.getFileName.toString)
    }

  def name(path: Path): String = path.getFileName.toString
