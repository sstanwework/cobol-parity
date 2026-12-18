package cobolparity.frontend

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.{DynamicTest, Test, TestFactory}

import java.nio.file.Files
import scala.jdk.CollectionConverters.*

/** Every program in corpus/m0/accepted is inside the subset, so the front end compiles it. */
class AcceptedCorpusTest:

  @Test def corpusIsNotEmpty(): Unit =
    assertTrue(Corpus.programs("m0/accepted").nonEmpty, "no programs in corpus/m0/accepted")

  @TestFactory def acceptedPrograms(): java.util.List[DynamicTest] =
    Corpus.programs("m0/accepted").map { path =>
      dynamicTest(Corpus.name(path), () => {
        val program = Frontend.compile(Files.readAllBytes(path))
        assertTrue(!program.statements.isEmpty)
      })
    }.asJava
