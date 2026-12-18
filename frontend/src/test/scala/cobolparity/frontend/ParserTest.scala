package cobolparity.frontend

import cobolparity.frontend.Ir.*
import cobolparity.frontend.Src.*
import cobolparity.ir.{NumericLiteral, Program}
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The subset's grammar, and the IR it produces. */
class ParserTest:

  private def compile(source: Array[Byte]): Program = Frontend.compile(source)

  @Test def minimalProgram(): Unit =
    val p = compile(program(code("    DISPLAY \"HELLO\"."), code("    STOP RUN.")))
    assertEquals(Program("M0-TEST", statements(display(4, true, "HELLO"), stopRun(5))), p)

  @Test def programIdKeepsItsSpelling(): Unit =
    val p = compile(Src((header("m0-Mixed-Case") :+ code("    STOP RUN."))*))
    assertEquals("m0-Mixed-Case", p.programId)

  @Test def apostropheDelimitedLiteral(): Unit =
    val p = compile(program(code("    DISPLAY 'SINGLE'.")))
    assertEquals(display(4, true, "SINGLE"), p.statements.get(0))

  @Test def doubledDelimiterStandsForOneDelimiter(): Unit =
    // DISPLAY "SAY ""HI""" 'IT''S' """" ''''.
    val p = compile(program(code("    DISPLAY \"SAY \"\"HI\"\"\" 'IT''S' \"\"\"\" ''''.")))
    assertEquals(display(4, true, "SAY \"HI\"", "IT'S", "\"", "'"), p.statements.get(0))

  @Test def otherDelimiterInsideLiteralIsOrdinary(): Unit =
    val p = compile(program(code("    DISPLAY \"IT'S\" 'A \"Q\"'.")))
    assertEquals(display(4, true, "IT'S", "A \"Q\""), p.statements.get(0))

  @Test def spacesInsideLiteralAreKept(): Unit =
    val p = compile(program(code("    DISPLAY \"  A  B  \".")))
    assertEquals(display(4, true, "  A  B  "), p.statements.get(0))

  @Test def numericLiteralsKeepEveryDigitAndTheSign(): Unit =
    val p = compile(program(code("    DISPLAY 007 -5 +5 1.50 .5 -.5.")))
    assertEquals(displayNumber(4, "007", "-5", "+5", "1.50", ".5", "-.5"), p.statements.get(0))
    assertEquals(NumericLiteral(NumericLiteral.Sign.MINUS, "0150", 2), number("-01.50"))

  @Test def aPeriodAfterANumericLiteralEndsTheSentence(): Unit =
    val p = compile(program(code("    DISPLAY 1. DISPLAY 1.5. DISPLAY 2 ."), code("    STOP RUN.")))
    assertEquals(statements(displayNumber(4, "1"), displayNumber(4, "1.5"), displayNumber(4, "2"), stopRun(5)), p.statements)

  @Test def aNumericLiteralEndsAtColumn72(): Unit =
    val p = compile(program(code(" " * 55 + "DISPLAY 12345"), code(".")))
    assertEquals(displayNumber(4, "12"), p.statements.get(0))

  @Test def severalOperandsAcrossLines(): Unit =
    val p = compile(program(code("    DISPLAY \"A\" 'B'"), code("            \"C\".")))
    assertEquals(display(4, true, "A", "B", "C"), p.statements.get(0))

  @Test def severalStatementsInOneSentence(): Unit =
    val p = compile(program(code("    DISPLAY \"A\" DISPLAY \"B\""), code("    STOP RUN.")))
    assertEquals(statements(display(4, true, "A"), display(4, true, "B"), stopRun(5)), p.statements)

  @Test def noAdvancingWithAndWithoutWith(): Unit =
    val p = compile(program(
      code("    DISPLAY \"A\" WITH NO ADVANCING."),
      code("    DISPLAY \"B\" NO ADVANCING."),
      code("    DISPLAY \"C\" WITH NO"),
      code("        ADVANCING."),
    ))
    assertEquals(
      statements(display(4, false, "A"), display(5, false, "B"), display(6, false, "C")),
      p.statements,
    )

  @Test def keywordsAreCaseInsensitive(): Unit =
    val p = compile(Src(
      code("identification division."),
      code("Program-Id. m0-lower."),
      code("procedure DIVISION."),
      code("    display 'x' With No Advancing."),
      code("    Stop Run."),
    ))
    assertEquals(Program("m0-lower", statements(display(4, false, "x"), stopRun(5))), p)

  @Test def programWithoutStopRunParses(): Unit =
    val p = compile(program(code("    DISPLAY \"A\".")))
    assertEquals(statements(display(4, true, "A")), p.statements)

  @Test def statementsAfterStopRunAreKept(): Unit =
    val p = compile(program(code("    STOP RUN."), code("    DISPLAY \"LATER\".")))
    assertEquals(statements(stopRun(4), display(5, true, "LATER")), p.statements)
