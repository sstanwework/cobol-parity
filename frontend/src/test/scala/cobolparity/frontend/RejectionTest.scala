package cobolparity.frontend

import cobolparity.frontend.Ir.{display, displayNumber, stopRun}
import cobolparity.frontend.Src.*
import cobolparity.ir.Procedure
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import java.nio.charset.StandardCharsets.ISO_8859_1

/** Every construct outside the subset is rejected, naming the construct and its line. */
class RejectionTest extends Checks:

  private def withDivision(division: String): Array[Byte] =
    Src(
      code("IDENTIFICATION DIVISION."),
      code("PROGRAM-ID. M0-TEST."),
      code(division),
      code("PROCEDURE DIVISION."),
      code("    STOP RUN."),
    )

  @Test def diagnosticMessage(): Unit =
    assertEquals("line 3: unsupported: DATA DIVISION", UnsupportedFeature("DATA DIVISION", 3).message)

  // Divisions and paragraphs

  // Accepted since M1: corpus/m1/accepted/data-division-empty.cbl.
  @Test def dataDivision(): Unit = assertAccepted(withDivision("DATA DIVISION."), stopRun(5))

  @Test def environmentDivision(): Unit =
    assertRejected(withDivision("ENVIRONMENT DIVISION."), "ENVIRONMENT DIVISION", 3)

  @Test def authorParagraph(): Unit =
    assertRejected(withDivision("AUTHOR. AN UNBALANCED ' QUOTE."), "AUTHOR paragraph", 3)

  @Test def abbreviatedIdentificationHeader(): Unit =
    assertRejected(Src(code("ID DIVISION.")), "ID DIVISION (abbreviated header)", 1)

  @Test def missingIdentificationHeader(): Unit =
    assertRejected(
      Src(code("PROGRAM-ID. M0-TEST."), code("PROCEDURE DIVISION.")),
      "PROGRAM-ID without an IDENTIFICATION DIVISION header",
      1,
    )

  @Test def emptySource(): Unit = assertRejected(Src(), "empty source", 1)

  @Test def onlyCommentsIsEmptySource(): Unit =
    assertRejected(Src(ind('*', " nothing here"), ""), "empty source", 2)

  @Test def programNameAsLiteral(): Unit =
    assertRejected(
      Src(code("IDENTIFICATION DIVISION."), code("PROGRAM-ID. \"M0-TEST\".")),
      "program name given as a literal",
      2,
    )

  @Test def programIdClause(): Unit =
    assertRejected(
      Src(code("IDENTIFICATION DIVISION."), code("PROGRAM-ID. M0-TEST IS INITIAL.")),
      "PROGRAM-ID clause IS",
      2,
    )

  @Test def reservedWordAsProgramName(): Unit =
    assertRejected(
      Src(code("IDENTIFICATION DIVISION."), code("PROGRAM-ID. DISPLAY.")),
      "reserved word DISPLAY as program name",
      2,
    )

  private def named(name: String): Array[Byte] = Src((header(name) :+ code("    STOP RUN."))*)

  @Test def wordsGnuCobolRefusesAsProgramName(): Unit =
    val names = "END-OF-PAGE EOP FUNCTION INVALID NULL OVERFLOW PIC PICTURE PROCESS SUPPRESS WHEN"
    for name <- names.split(" ") do
      assertRejected(named(name), s"reserved word $name as program name", 2)
      assertRejected(named(name.toLowerCase), s"reserved word $name as program name", 2)

  @Test def programNameThatIsACName(): Unit =
    for name <- Seq("main", "int", "class", "printf", "EOF", "FILE") do
      assertRejected(named(name), s"program name $name, which clashes with a name in C", 2)

  @Test def programNameThatDiffersFromACName(): Unit =
    for name <- Seq("MAIN", "Main", "main-1", "INT", "PRINTF", "eof", "hello") do
      assertEquals(name, Frontend.compile(named(name)).programId)

  @Test def programNameLength(): Unit =
    assertEquals("X" * 31, Frontend.compile(named("X" * 31)).programId)
    assertRejected(named("X" * 32), "program name longer than 31 characters", 2)

  @Test def procedureDivisionUsing(): Unit =
    assertRejected(
      Src(code("IDENTIFICATION DIVISION."), code("PROGRAM-ID. M0-TEST."), code("PROCEDURE DIVISION USING X.")),
      "PROCEDURE DIVISION USING",
      3,
    )

  @Test def emptyProcedureDivision(): Unit =
    assertRejected(Src(header()*), "PROCEDURE DIVISION with no statements", 3)

  @Test def endProgram(): Unit =
    assertRejected(program(code("    STOP RUN."), code("END PROGRAM M0-TEST.")), "END PROGRAM", 5)

  // Statements and procedure names

  // MOVE is accepted since M1, but its receiver must be defined.
  @Test def moveStatement(): Unit = assertRejected(program(code("    MOVE 1 TO X.")), "undefined data name X", 4)

  // ADD is accepted since M3: corpus/m3/accepted/add-to.cbl. Its receiver must be defined.
  @Test def addStatement(): Unit = assertRejected(program(code("    ADD 1 TO X.")), "undefined data name X", 4)

  @Test def copyStatement(): Unit = assertRejected(program(code("    COPY BOOK.")), "COPY statement", 4)

  // Accepted since M5: corpus/m5/accepted/paragraph.cbl.
  @Test def paragraph(): Unit =
    val compiled = Frontend.compile(program(code("MAIN-PARA."), code("    STOP RUN.")))
    assertEquals(java.util.List.of(Procedure("MAIN-PARA", false, Ir.statements(stopRun(5)), 4)), compiled.procedures)

  // Accepted since M5: corpus/m5/accepted/fall-through.cbl.
  @Test def section(): Unit =
    val compiled = Frontend.compile(program(code("MAIN SECTION."), code("    STOP RUN.")))
    assertEquals(java.util.List.of(Procedure("MAIN", true, Ir.statements(stopRun(5)), 4)), compiled.procedures)

  @Test def stopWithoutRun(): Unit = assertRejected(program(code("    STOP.")), "STOP without RUN", 4)

  @Test def stopWithLiteral(): Unit =
    assertRejected(program(code("    STOP \"PAUSE\".")), "STOP with a literal", 4)

  @Test def stopRunReturning(): Unit =
    assertRejected(program(code("    STOP RUN RETURNING 4.")), "STOP RUN RETURNING", 4)

  @Test def stopWithNumericLiteral(): Unit = assertRejected(program(code("    STOP 5.")), "STOP with a literal", 4)

  @Test def numericLiteralWhereStatementIsExpected(): Unit =
    assertRejected(program(code("    STOP RUN 5.")), "numeric literal where a statement is expected", 4)

  @Test def programNameOfDigits(): Unit =
    assertRejected(named("123"), "program name of digits only", 2)

  @Test def literalWhereStatementIsExpected(): Unit =
    assertRejected(
      program(code("    DISPLAY \"A\" NO ADVANCING \"B\".")),
      "alphanumeric literal where a statement is expected",
      4,
    )

  @Test def lastSentenceWithoutPeriod(): Unit =
    assertRejected(program(code("    DISPLAY \"A\""), code("    STOP RUN")), "last sentence without a closing period", 5)

  @Test def emptySentence(): Unit =
    assertRejected(program(code("    STOP RUN. .")), "empty sentence (period with no statement)", 4)

  // DISPLAY forms outside the subset

  @Test def displayWithoutOperands(): Unit = assertRejected(program(code("    DISPLAY.")), "DISPLAY without operands", 4)

  // Accepted since M1: corpus/m1/accepted/display-numeric-literal-forms.cbl.
  @Test def numericLiteral(): Unit =
    assertAccepted(program(code("    DISPLAY 42.")), displayNumber(4, "42"))

  @Test def signedNumericLiteral(): Unit =
    assertAccepted(program(code("    DISPLAY -1.")), displayNumber(4, "-1"))

  @Test def decimalNumericLiteral(): Unit =
    assertAccepted(program(code("    DISPLAY 1.5.")), displayNumber(4, "1.5"))

  @Test def figurativeConstant(): Unit =
    assertRejected(program(code("    DISPLAY SPACE.")), "figurative constant SPACE in DISPLAY", 4)

  @Test def figurativeConstantAfterLiteral(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" ZEROS.")), "figurative constant ZEROS in DISPLAY", 4)

  @Test def allLiteral(): Unit = assertRejected(program(code("    DISPLAY ALL \"X\".")), "ALL literal in DISPLAY", 4)

  // A data name is an operand since M1, but it must be defined.
  @Test def identifierOperand(): Unit =
    assertRejected(program(code("    DISPLAY WS-NAME.")), "undefined data name WS-NAME", 4)

  @Test def identifierAfterLiteral(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" WS-NAME.")), "undefined data name WS-NAME", 4)

  @Test def displayUpon(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" UPON SYSERR.")), "DISPLAY UPON", 4)

  @Test def endDisplay(): Unit = assertRejected(program(code("    DISPLAY \"A\" END-DISPLAY.")), "END-DISPLAY", 4)

  @Test def displayOnException(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" ON EXCEPTION STOP RUN.")), "DISPLAY ON EXCEPTION", 4)

  @Test def withOtherThanNoAdvancing(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" WITH BLANK SCREEN.")), "DISPLAY ... WITH BLANK", 4)

  @Test def noWithoutAdvancing(): Unit =
    assertRejected(program(code("    DISPLAY \"A\" NO"), code("    STOP RUN.")), "DISPLAY ... NO STOP", 5)

  // Literals

  private def assertRejectedInDisplay(operands: String, construct: String): Unit =
    assertRejected(program(code(s"    DISPLAY $operands.")), construct, 4)

  @Test def numericLiteralRunIntoSomethingElse(): Unit =
    for operands <- Seq("1.5A", "1.5E3", "1\"A\"", "1+2", "-5-6", "-5A", "1.5-") do
      assertRejectedInDisplay(operands, "numeric literal not followed by a space or period")

  @Test def numericLiteralWithTwoPoints(): Unit =
    for operands <- Seq("1.5.5", "1..5") do assertRejectedInDisplay(operands, "period not followed by a space")

  @Test def signThatBelongsToNothing(): Unit =
    assertRejectedInDisplay("- 5", "character '-'")
    assertRejectedInDisplay("\"A\" --5", "character '-'")

  @Test def numericLiteralLength(): Unit =
    assertAccepted(program(code("    DISPLAY " + "1" * 38 + ".")), displayNumber(4, "1" * 38))
    assertRejectedInDisplay("1" * 39, "numeric literal longer than 38 digits")
    assertRejectedInDisplay("1" * 37 + ".23", "numeric literal longer than 38 digits")

  @Test def hexadecimalLiteral(): Unit =
    assertRejected(program(code("    DISPLAY X\"41\".")), "hexadecimal literal (X\"...\")", 4)

  @Test def nationalLiteral(): Unit =
    assertRejected(program(code("    DISPLAY N'A'.")), "national literal (N\"...\")", 4)

  // GnuCOBOL reads it as one space: corpus/m0/accepted/empty-literal.cbl.
  @Test def zeroLengthLiteral(): Unit =
    assertAccepted(program(code("    DISPLAY \"\".")), display(4, true, " "))

  @Test def unterminatedLiteral(): Unit =
    assertRejected(program(code("    DISPLAY \"ABC.")), "unterminated alphanumeric literal", 4)

  @Test def literalFollowedByLiteralWithoutSpace(): Unit =
    assertRejected(
      program(code("    DISPLAY \"A\"'B'.")),
      "alphanumeric literal not followed by a space or period",
      4,
    )

  @Test def literalAtTheLengthLimit(): Unit =
    assertAccepted(longLiteral("X" * 8190 + "\"\""), display(4, true, "X" * 8190 + "\""))

  @Test def literalOverTheLengthLimit(): Unit =
    assertRejected(longLiteral("X" * 8192), "alphanumeric literal longer than 8191 characters", 4)

  /** DISPLAY of a literal written as `body` between its delimiters, over as many lines as it takes. */
  private def longLiteral(body: String): Array[Byte] =
    val start = "    DISPLAY \""
    val (first, rest) = (body + "\".").splitAt(65 - start.length)
    val continued = rest.grouped(50).map(part => ind('-', " " * 14 + "\"" + part)).toSeq
    program((code(start + first) +: continued)*)

  // Continuation lines

  @Test def closingDelimiterInColumn73(): Unit =
    assertRejected(
      program(code("    DISPLAY \"" + "A" * 52) + "\".", code("    STOP RUN.")),
      "unterminated alphanumeric literal",
      4,
    )

  @Test def continuationStartingInColumn72(): Unit =
    assertRejected(
      program(code("    DISPLAY \"AB"), ind('-', " " * 64 + "\""), ind('-', "    \"CD\".")),
      "literal continuation starting in column 72",
      5,
    )

  @Test def continuationStartingInColumn71(): Unit =
    assertAccepted(
      program(code("    DISPLAY \"AB"), ind('-', " " * 63 + "\"Z"), ind('-', "    \"CD\".")),
      display(4, true, "AB" + " " * 50 + "ZCD"),
    )

  // GnuCOBOL fills the short line with spaces: corpus/m0/accepted/continued-short-line.cbl.
  @Test def continuationFromLineShorterThan72(): Unit =
    assertAccepted(
      program(code("    DISPLAY \"AB"), ind('-', "    \"CD\".")),
      display(4, true, "AB" + " " * 50 + "CD"),
    )

  // GnuCOBOL accepts it: corpus/m0/accepted/continuation-in-area-a.cbl.
  @Test def continuationInAreaA(): Unit =
    assertAccepted(
      program(toColumn72("    DISPLAY \"AB"), ind('-', "\"CD\".")),
      display(4, true, "AB" + " " * 50 + "CD"),
    )

  @Test def continuationWithOtherDelimiter(): Unit =
    assertRejected(
      program(toColumn72("    DISPLAY \"AB"), ind('-', "    'CD'.")),
      "continuation line not starting with \"",
      5,
    )

  @Test def blankContinuationLine(): Unit =
    assertRejected(
      program(toColumn72("    DISPLAY \"AB"), ind('-', "")),
      "continuation line with no continued literal",
      5,
    )

  @Test def commentInsideContinuedLiteral(): Unit =
    assertRejected(
      program(toColumn72("    DISPLAY \"AB"), ind('*', " comment"), ind('-', "    \"CD\".")),
      "unterminated alphanumeric literal",
      4,
    )

  @Test def continuationOfSomethingOtherThanALiteral(): Unit =
    assertRejected(
      program(code("    DISPLAY \"A\""), ind('-', "    \"B\".")),
      "continuation line that does not continue an alphanumeric literal",
      5,
    )

  // Indicators and characters

  @Test def debuggingLine(): Unit =
    assertRejected(program(ind('D', "    DISPLAY \"DEBUG\".")), "debugging line (D in column 7)", 4)

  @Test def lowercaseDebuggingLine(): Unit =
    assertRejected(program(ind('d', "    DISPLAY \"DEBUG\".")), "debugging line (D in column 7)", 4)

  @Test def otherIndicator(): Unit =
    assertRejected(program(ind('$', "SET SOURCEFORMAT")), "indicator '$' in column 7", 4)

  @Test def tabCharacter(): Unit = assertRejected(program(code("\tDISPLAY \"A\".")), "tab character", 4)

  @Test def carriageReturn(): Unit =
    val crlf = "       IDENTIFICATION DIVISION.\r\n".getBytes(ISO_8859_1)
    assertRejected(crlf, "carriage return (CRLF line ending)", 1)

  @Test def nonAsciiByte(): Unit =
    assertRejected(program(code("    DISPLAY \"\u00c3\".")), "non-ASCII byte 0xC3", 4)

  @Test def controlCharacter(): Unit =
    assertRejected(program(code("    DISPLAY \"\u0001\".")), "control character 0x01", 4)

  @Test def inlineComment(): Unit =
    assertRejected(program(code("    STOP RUN. *> done")), "inline comment (*>)", 4)

  @Test def compilerDirective(): Unit =
    assertRejected(program(code(">>SOURCE FORMAT FREE")), "compiler directive (>>)", 4)

  @Test def separatorComma(): Unit =
    assertRejected(program(code("    DISPLAY \"A\", \"B\".")), "separator comma", 4)

  @Test def periodNotFollowedBySpace(): Unit =
    assertRejected(program(code("    DISPLAY \"A\".STOP RUN.")), "period not followed by a space", 4)

  // Order

  private def twoConstructs(division: String): Array[Byte] =
    Src(
      code("IDENTIFICATION DIVISION."),
      code("PROGRAM-ID. M0-TEST."),
      code(division),
      code("PROCEDURE DIVISION."),
      code("\tDISPLAY \"A\"."),
    )

  // The DATA DIVISION is accepted since M1, so the tab character comes first.
  @Test def firstConstructInSourceOrderIsReported(): Unit =
    assertRejected(twoConstructs("DATA DIVISION."), "tab character", 5)

  @Test def firstOfTwoConstructsIsReported(): Unit =
    assertRejected(twoConstructs("ENVIRONMENT DIVISION."), "ENVIRONMENT DIVISION", 3)
