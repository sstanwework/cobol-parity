package cobolparity.frontend

import org.junit.jupiter.api.Assertions.{assertEquals, assertTrue}
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.{DynamicTest, Test, TestFactory}

import java.nio.file.Files
import scala.jdk.CollectionConverters.*

/** Every program in an `accepted` corpus folder is inside the subset, so the front end compiles it. */
class AcceptedCorpusTest:

  @Test def corpusIsNotEmpty(): Unit =
    assertTrue(Corpus.programs("accepted").nonEmpty, "no accepted programs in corpus/")

  /** A program in a folder with another name would never run. */
  @Test def everyProgramIsInAnAcceptedRejectedOrStoppedFolder(): Unit =
    val listed = Corpus.programs("accepted") ++ Corpus.programs("rejected") ++ Corpus.programs("stopped")
    assertEquals(listed.toSet, Corpus.everything.toSet)

  @TestFactory def acceptedPrograms(): java.util.List[DynamicTest] =
    Corpus.programs("accepted").map { path =>
      dynamicTest(Corpus.name(path), () => {
        val program = Frontend.compile(Files.readAllBytes(path))
        val statements = program.statements.asScala ++ program.procedures.asScala.flatMap(_.statements.asScala)
        assertTrue(statements.nonEmpty)
      })
    }.asJava
