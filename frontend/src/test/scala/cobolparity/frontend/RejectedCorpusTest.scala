package cobolparity.frontend

import org.junit.jupiter.api.Assertions.{assertEquals, assertThrows}
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.{DynamicTest, Test, TestFactory}

import java.nio.file.Files
import scala.jdk.CollectionConverters.*

/** Each program in corpus/m0/rejected is valid COBOL outside the subset, rejected exactly as listed. */
class RejectedCorpusTest:

  private val expected: Map[String, UnsupportedFeature] = Map(
    "data-division.cbl" -> UnsupportedFeature("DATA DIVISION", 4),
    "debugging-line.cbl" -> UnsupportedFeature("debugging line (D in column 7)", 6),
    "display-figurative-constant.cbl" -> UnsupportedFeature("figurative constant SPACE in DISPLAY", 6),
    "display-numeric-literal.cbl" -> UnsupportedFeature("numeric literal", 5),
    "display-upon.cbl" -> UnsupportedFeature("DISPLAY UPON", 6),
    "hexadecimal-literal.cbl" -> UnsupportedFeature("hexadecimal literal (X\"...\")", 5),
    "paragraph.cbl" -> UnsupportedFeature("paragraph MAIN-PARAGRAPH", 5),
  )

  @Test def everyRejectedProgramHasAnExpectation(): Unit =
    assertEquals(expected.keySet, Corpus.programs("m0/rejected").map(Corpus.name).toSet)

  @TestFactory def rejectedPrograms(): java.util.List[DynamicTest] =
    Corpus.programs("m0/rejected").map { path =>
      dynamicTest(Corpus.name(path), () => {
        val source = Files.readAllBytes(path)
        val e = assertThrows(
          classOf[UnsupportedFeatureException],
          () => { Frontend.compile(source); () },
        )
        assertEquals(expected(Corpus.name(path)), e.diagnostic)
      })
    }.asJava
