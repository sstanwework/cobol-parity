package cobolparity.frontend

import cobolparity.frontend.Src.withData
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Which calculations with numbers of 20 or more digits are rejected, and which are not. */
class UnreadableNumbersTest extends Checks:

  private val hyphen = "1234567890-123456789"

  /** Four items, then `statements` from source line 10. */
  private def source(value: String, statements: String*): Array[Byte] =
    withData(s"01  A PIC 9(20)$value.", "01  B PIC S9(21).", "01  C PIC 9(19).", "01  X PIC X(20).")(statements*)

  private def assertFine(value: String, statements: String*): Unit =
    assertTrue(!Frontend.compile(source(value, statements*)).statements.isEmpty)

  private def assertRejects(item: String, line: Int, value: String, statements: String*): Unit =
    assertRejected(
      source(value, statements*),
      s"calculation with item $item of 20 or more digits, which can hold text",
      line,
    )

  /** A part of an item is text, whatever the item is. A literal lands in it from the left, not by its last digits. */
  @Test def textIntoAPartOfANumber(): Unit =
    assertRejects("A", 11, "", "MOVE \":00000000000000000000\" TO A(1:1).", "ADD 1 TO A.")
    assertRejects("A", 11, "", "MOVE X TO A(1:20).", "ADD 1 TO A.", "MOVE \":\" TO X.")
    assertFine("", "MOVE \":00000000000000000000\" TO A.", "ADD 1 TO A.")

  @Test def textAsValue(): Unit =
    val value = s" VALUE \"$hyphen\""
    assertRejects("A", 10, value, "ADD A TO C.")
    assertRejects("A", 11, value, "ADD 1 TO C.", "ADD 1 TO A.")
    assertRejects("A", 10, value, "ADD 1 A 2 GIVING C.")
    assertRejects("A", 10, value, "SUBTRACT 1 FROM C A.")
    assertFine(value, "ADD 1 GIVING A.")
    assertFine(value, "ADD 1 TO C.", "DISPLAY A.", "MOVE A TO C.")

  @Test def onlyBytesThatAreRefused(): Unit =
    for text <- Seq("1234567890", "ABCDEFGHI", "PQRSTUVWXY", "abcdefghi", "pqrstuvwxy", "@ !#$%&'() 0") do
      assertFine(s" VALUE \"$text\"", "ADD A TO C.")
    for c <- "*+,-./:;<=>?JKLMNOZ[\\]^_jklmnoz{|}~" do
      assertRejects("A", 10, s" VALUE \"1$c\"", "ADD A TO C.")

  @Test def bytesThatAreCutOff(): Unit =
    assertFine(" VALUE \"12345678901234567890-\"", "ADD A TO C.")
    assertFine("", "MOVE \"-12345678901234567890\" TO A.", "ADD A TO C.")
    assertRejects("A", 11, "", "MOVE \"-1234567890123456789\" TO A.", "ADD A TO C.")

  @Test def textThatIsMoved(): Unit =
    assertRejects("A", 10, "", "ADD A TO C.", s"MOVE \"$hyphen\" TO C A.")
    // The text of an item moves as a number.
    assertFine("", s"MOVE \"$hyphen\" TO X.", "MOVE X TO A.", "ADD A TO C.")

  @Test def fromItemToItem(): Unit =
    assertRejects("A", 10, "", "ADD A TO C.", "MOVE B TO A.", "MOVE C TO B.", "MOVE \"-\" TO C.")
    assertRejects("B", 12, "", "MOVE \"-\" TO C.", "MOVE C TO B.", "ADD B TO C.")
    assertFine("", "MOVE A TO C.", "MOVE \"-\" TO C.", "ADD A TO C.")

  @Test def textInANumberWithDecimalPlaces(): Unit =
    val data = withData("01  A PIC 9(18)V99.")("MOVE \"1-\" TO A.", "ADD A GIVING A.")
    assertTrue(Frontend.compile(data).statements.size == 2)

  @Test def inSizeErrorPhrases(): Unit =
    assertRejects("A", 11, "", s"ADD 1 TO C SIZE ERROR MOVE \"$hyphen\" TO A.", "ADD A TO C.")
    val inner = Seq("ADD 1 TO C NOT SIZE ERROR DISPLAY A SIZE ERROR", "ADD 1 TO C SIZE ERROR ADD A TO C.")
    assertRejects("A", 11, s" VALUE \"$hyphen\"", inner*)

  @Test def everyStatementThatCalculates(): Unit =
    val value = s" VALUE \"$hyphen\""
    for statement <- Seq(
        "MULTIPLY A BY C.", "MULTIPLY 2 BY A.", "MULTIPLY A BY 2 GIVING C.", "DIVIDE A INTO C.", "DIVIDE 2 INTO A.",
        "DIVIDE 2 INTO A GIVING C.", "DIVIDE A BY 2 GIVING C REMAINDER B.", "DIVIDE A INTO 2 GIVING C REMAINDER B.",
      )
    do assertRejects("A", 10, value, statement)
    assertFine(value, "DIVIDE 7 BY 2 GIVING A REMAINDER A.", "MULTIPLY 7 BY 2 GIVING A.")

  /** Where a record holds more than one item, text in one of them can be read by a number in another. */
  @Test def textInTheSameRecord(): Unit =
    def rejected(data: Seq[String], statements: Seq[String], item: String, line: Int) =
      assertRejected(
        withData((data :+ "01  C PIC 9.")*)(statements*),
        s"calculation with item $item of 20 or more digits, which can hold text",
        line,
      )
    val group = Seq("01  G.", "    05  N PIC 9(20).", "    05  X PIC X(3).")
    rejected(group, Seq("MOVE \"J\" TO X.", "ADD N TO C."), "N OF G", 11)
    rejected(group, Seq("MOVE \"J\" TO G.", "ADD N TO C."), "N OF G", 11)
    rejected(Seq("01  G VALUE \"J\".", "    05  N PIC 9(20).", "01  X PIC X."), Seq("ADD N TO C."), "N OF G", 10)
    val redefined = Seq("01  X PIC X(20) VALUE \"J\".", "01  N REDEFINES X PIC 9(20).")
    rejected(redefined, Seq("ADD N TO C."), "N", 9)
    rejected(Seq("01  G.", "    05  FILLER PIC X VALUE \"J\".", "01  N REDEFINES G PIC 9(20)."), Seq("ADD N TO C."), "N", 10)
    // A group is moved as it is, but text that is moved to a number is converted.
    val moved = Seq("01  G.", "    05  X PIC X(20) VALUE \"J\".", "01  N PIC 9(20).")
    rejected(moved, Seq("MOVE G TO N.", "ADD N TO C."), "N", 11)
    assertTrue(Frontend.compile(withData((moved :+ "01  C PIC 9.")*)("MOVE X TO N.", "ADD N TO C.")).statements.size == 2)
    // No byte that GnuCOBOL refuses.
    val fine = withData((group :+ "01  C PIC 9.")*)("MOVE \"ABC\" TO X.", "MOVE ZERO TO G.", "ADD N TO C.")
    assertTrue(Frontend.compile(fine).statements.size == 3)

  @Test def upTo19DigitsEveryByteCounts(): Unit =
    assertFine("", "MOVE \"1-2\" TO C.", "ADD C TO C.")
