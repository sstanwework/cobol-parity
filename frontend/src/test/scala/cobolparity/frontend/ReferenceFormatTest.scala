package cobolparity.frontend

import cobolparity.frontend.Ir.*
import cobolparity.frontend.Src.*
import cobolparity.ir.{AlphanumericLiteral, Display}
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import java.nio.charset.StandardCharsets.ISO_8859_1

/** Columns, indicators and continuation in fixed-format reference source. */
class ReferenceFormatTest:

  private def compiled(source: Array[Byte]) = Frontend.compile(source).statements

  /** The first operand of the first statement, which must be a DISPLAY. */
  private def literal(source: Array[Byte]): String =
    compiled(source).get(0) match
      case d: Display => d.operands.get(0).asInstanceOf[AlphanumericLiteral].value
      case other      => throw AssertionError(s"expected DISPLAY, got $other")

  @Test def sequenceAreaIsIgnored(): Unit =
    val src = Src(
      "000100 IDENTIFICATION DIVISION.",
      "000200 PROGRAM-ID. M0-SEQ.",
      "ABCDEF PROCEDURE DIVISION.",
      "'\"*-.D     DISPLAY \"A\".",
    )
    assertEquals(statements(display(4, true, "A")), compiled(src))

  @Test def textFromColumn73IsIgnored(): Unit =
    val src = program(
      toColumn72("    DISPLAY \"A\".") + "\"UNCLOSED",
      toColumn72("    STOP RUN.") + " MOVE 1 TO X.",
    )
    assertEquals(statements(display(4, true, "A"), stopRun(5)), compiled(src))

  @Test def tokenEndingInColumn72NeedsNoSpaceAfterIt(): Unit =
    val body = "    DISPLAY \""
    val content = "X" * (65 - body.length - 1)
    val quoteInColumn72 = code(body + content + "\"")
    val periodInColumn72 = toColumn72("    STOP RUN").dropRight(1) + "."
    assertEquals(72, quoteInColumn72.length)
    assertEquals(72, periodInColumn72.length)
    val src = program(quoteInColumn72 + "Y", periodInColumn72 + "Z")
    assertEquals(statements(display(4, true, content), stopRun(5)), compiled(src))

  @Test def commentLinesAndBlankLinesAreSkipped(): Unit =
    val src = Src(
      ind('*', " a comment with an unbalanced quote: DON'T"),
      code("IDENTIFICATION DIVISION."),
      ind('/', " page-eject comment"),
      code("PROGRAM-ID. M0-COMMENTS."),
      "",
      "000600",
      "      ",
      code("PROCEDURE DIVISION."),
      ind('*', "    DISPLAY \"NOT A STATEMENT\"."),
      code("    DISPLAY \"A\""),
      ind('*', " between two statements of one sentence"),
      code("    STOP RUN."),
      ind('*', " after the last statement"),
    )
    assertEquals(statements(display(10, true, "A"), stopRun(12)), compiled(src))

  @Test def literalContinuedOnTheNextLine(): Unit =
    val first = "    DISPLAY \"FIRST PART"
    val src = program(toColumn72(first), ind('-', "    \"SECOND PART\"."))
    assertEquals("FIRST PART" + " " * (65 - first.length) + "SECOND PART", literal(src))

  @Test def literalContinuedOverThreeLines(): Unit =
    val text = "    DISPLAY '"
    val a = "A" * (65 - text.length)
    val b = "B" * (65 - 5)
    val src = program(code(text + a), ind('-', "    '" + b), ind('-', "    'C'."))
    assertEquals(a + b + "C", literal(src))

  @Test def continuationMayStartAnywhereInAreaB(): Unit =
    val first = "    DISPLAY \"AB"
    val src = program(toColumn72(first), ind('-', "                    \"CD\"."))
    assertEquals("AB" + " " * (65 - first.length) + "CD", literal(src))

  @Test def continuedLiteralIgnoresColumn73On(): Unit =
    val first = "    DISPLAY \"AB"
    val src = program(toColumn72(first) + "IGNORED!", ind('-', "    \"CD\"."))
    assertEquals("AB" + " " * (65 - first.length) + "CD", literal(src))

  @Test def literalBytesArePreserved(): Unit =
    val content = "~!@#$%^&*()_+{}|:<>?`-=[]\\;,/"
    assertEquals(content, literal(program(code("    DISPLAY \"" + content + "\"."))))

  @Test def sourceWithoutFinalLineFeed(): Unit =
    val text = new String(program(code("    STOP RUN.")), ISO_8859_1).stripSuffix("\n")
    assertEquals(statements(stopRun(4)), compiled(text.getBytes(ISO_8859_1)))
