package cobolparity.frontend

import cobolparity.frontend.Src.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Data descriptions outside the subset, and ones GnuCOBOL does not compile either. */
class DataDivisionRejectionTest extends Checks:

  /** A program whose first item stands on line 5. */
  private def described(data: String*): Array[Byte] = withData(data*)("    STOP RUN.")

  private def assertEachRejected(cases: (String, String)*): Unit =
    for (description, construct) <- cases do assertRejected(described(description), construct, 5)

  private def inDataDivision(lines: String*): Array[Byte] =
    Src((header().take(2) ++ lines.map(code) ++ Seq(code("PROCEDURE DIVISION."), code("    STOP RUN.")))*)

  // Headers

  @Test def headers(): Unit =
    assertRejected(inDataDivision("DATA DIVISION"), "DATA DIVISION header without a period", 4)
    assertRejected(inDataDivision("DATA SECTION."), "DATA followed by SECTION", 3)
    assertRejected(
      inDataDivision("DATA DIVISION.", "WORKING-STORAGE SECTION"),
      "WORKING-STORAGE SECTION header without a period",
      5,
    )
    assertRejected(inDataDivision("DATA DIVISION.", "WORKING-STORAGE."), "WORKING-STORAGE followed by period", 4)
    assertRejected(inDataDivision("WORKING-STORAGE SECTION."), "WORKING-STORAGE before PROCEDURE DIVISION", 3)
    assertRejected(inDataDivision("DATA DIVISION.", "DATA DIVISION."), "DATA DIVISION", 4)

  @Test def otherSections(): Unit =
    for section <- Seq("FILE", "LOCAL-STORAGE", "LINKAGE", "SCREEN", "REPORT", "COMMUNICATION") do
      assertRejected(inDataDivision("DATA DIVISION.", s"$section SECTION."), s"$section SECTION", 4)
      assertRejected(
        inDataDivision("DATA DIVISION.", "WORKING-STORAGE SECTION.", s"$section SECTION."),
        s"$section SECTION",
        5,
      )

  // Levels and names

  @Test def levels(): Unit =
    assertEachRejected(
      "05  A PIC X." -> "level 05 without an item at level 01 in front",
      "49  A PIC X." -> "level 49 without an item at level 01 in front",
      "66  A RENAMES B." -> "level 66 (RENAMES)",
      "78  A VALUE 5." -> "level 78 (named constant)",
      "88  A VALUE 5." -> "level 88 without an item in front",
      "00  A PIC X." -> "level number 00",
      "50  A PIC X." -> "level number 50",
      "001 A PIC X." -> "level number 001",
      "+1  A PIC X." -> "numeric literal where a level number is expected",
    )

  @Test def groups(): Unit =
    assertRejected(described("01  A."), "item A without a PICTURE clause or items below it", 5)
    assertRejected(described("01  A.", "01  B PIC X."), "item A without a PICTURE clause or items below it", 5)
    assertRejected(described("01  A PIC X.", "    05  B PIC X."), "item A with a PICTURE clause and items below it", 5)
    assertRejected(described("77  A.", "    05  B PIC X."), "level 05 below an item at level 77", 6)
    // GnuCOBOL: no previous data item of level 07, and of level 03.
    assertRejected(
      described("01  G.", "    05  A.", "        10  B PIC X.", "      07  C PIC X."),
      "level 07, which no item in front of it has",
      8,
    )
    assertRejected(described("01  G.", "    05  A PIC X.", "  03  B PIC X."), "level 03, which no item in front of it has", 7)

  @Test def namesInGroups(): Unit =
    assertRejected(described("01  G.", "    05  A PIC X.", "    05  A PIC 9."), "second item named A", 7)
    // FILLER is left out of the full name, so both are A OF G.
    assertRejected(
      described("01  G.", "    05  A PIC X.", "    05  FILLER.", "        10  A PIC X."),
      "second item named A",
      8,
    )
    assertRejected(
      described("01  G.", "    05  FILLER PIC X.", "        88  F VALUE 'A'."),
      "condition name F for a FILLER item",
      7,
    )
    assertRejected(
      described("01  G.", "    05  A PIC X.", "        88  F VALUE 'A'.", "        88  F VALUE 'B'."),
      "second condition name named F",
      8,
    )

  @Test def valuesOfGroups(): Unit =
    assertRejected(described("01  G VALUE 12.", "    05  A PIC 99."), "numeric VALUE for group item G", 5)
    assertRejected(described("01  G VALUE 'ABC'.", "    05  A PIC XX."), "VALUE longer than group item G", 5)
    assertRejected(
      described("01  G VALUE 'AB'.", "    05  A PIC X VALUE 'A'.", "    05  B PIC X."),
      "VALUE inside group item G, which has a VALUE",
      6,
    )
    assertRejected(
      described("01  G.", "    05  H VALUE SPACE.", "        10  T OCCURS 2.", "            15  A PIC 9 VALUE 1."),
      "VALUE inside group item H, which has a VALUE",
      8,
    )

  @Test def redefinitions(): Unit =
    assertRejected(
      described("01  A PIC X.", "01  B PIC X.", "01  C REDEFINES A PIC X."),
      "REDEFINES of A, with other items between them",
      7,
    )
    assertRejected(
      described("01  A PIC X.", "01  B REDEFINES A PIC X.", "01  C REDEFINES B PIC X."),
      "REDEFINES of B, which redefines another item",
      7,
    )
    assertRejected(described("77  A PIC X.", "01  B REDEFINES A PIC X."), "REDEFINES of A at another level", 6)
    assertRejected(
      described("01  G.", "    05  A PIC X.", "    05  B REDEFINES A PIC X(2)."),
      "REDEFINES of A by a larger item",
      7,
    )
    assertRejected(
      described("01  G.", "    05  A PIC X OCCURS 2.", "    05  B REDEFINES A PIC X(2)."),
      "REDEFINES of A, which has OCCURS",
      7,
    )
    assertRejected(
      described("01  B PIC X(2).", "01  A PIC X(2) REDEFINES B."),
      "REDEFINES clause that does not follow the name",
      6,
    )
    assertRejected(described("01  B PIC X.", "01  A REDEFINES."), "REDEFINES followed by period", 6)

  @Test def tables(): Unit =
    def inGroup(description: String) = described("01  G.", s"    05  $description")
    assertRejected(described("77  A PIC X OCCURS 3."), "OCCURS at level 77", 5)
    assertRejected(described("01  G OCCURS 2.", "    05  A PIC X."), "OCCURS at level 01", 5)
    for (description, construct) <- Seq(
        "A PIC X OCCURS 0." -> "OCCURS 0",
        "A PIC X OCCURS 000." -> "OCCURS 0",
        "A PIC X OCCURS 1 TO 5 DEPENDING ON N." -> "OCCURS ... TO (table of variable size)",
        "A PIC X OCCURS 5 DEPENDING ON N." -> "OCCURS DEPENDING ON",
        "A PIC X OCCURS 5 INDEXED BY I." -> "INDEXED BY",
        "A PIC X OCCURS 5 ASCENDING KEY IS A." -> "KEY phrase of OCCURS",
        "A PIC X OCCURS 5 TIMES OCCURS 2." -> "second OCCURS clause",
        "A PIC X OCCURS B." -> "OCCURS followed by B",
        "A PIC X OCCURS 1.5." -> "OCCURS followed by numeric literal",
        "A PIC X OCCURS -2." -> "OCCURS followed by numeric literal",
        "A PIC X(1000) OCCURS 16778." -> "WORKING-STORAGE larger than 16777216 bytes",
        "A PIC X OCCURS 9999999999." -> "WORKING-STORAGE larger than 16777216 bytes",
      )
    do assertRejected(inGroup(description), construct, 6)
    val nested = (2 to 18).map(level => s"${" " * level}$level  T$level OCCURS 2.") :+ "   19  E PIC X."
    assertRejected(described(("01  G." +: nested)*), "OCCURS nested more than 16 deep", 22)
    assertEquals(1, Frontend.compile(described(("01  G." +: nested.drop(1))*)).workingStorage.size)

  @Test def names(): Unit =
    assertEachRejected(
      "01  PIC X." -> "item without a name",
      "01  VALUE \"A\" PIC X." -> "item without a name",
      "01." -> "item without a name",
      "01  FILLER PIC X." -> "FILLER at level 01",
      "77  FILLER PIC X." -> "FILLER at level 77",
      "01  DATE PIC X." -> "reserved word DATE as data name",
      "01  count PIC X." -> "reserved word COUNT as data name",
      "01  INCLUDE PIC X." -> "reserved word INCLUDE as data name",
      "01  Process PIC X." -> "reserved word PROCESS as data name",
      "01  12 PIC X." -> "numeric literal as data name",
      "01  \"A\" PIC X." -> "alphanumeric literal as data name",
    )
    assertRejected(described("01  A PIC X.", "01  a PIC X."), "second item named A", 6)

  @Test def nameLength(): Unit =
    val name = "N" * 63
    assertEquals(name, Frontend.compile(described("01", name, "    PIC X.")).workingStorage.get(0).name)
    assertRejected(described("01", name + "N", "    PIC X."), "data name longer than 63 characters", 6)

  // Pictures

  @Test def pictures(): Unit =
    def rejected(picture: String, construct: String) = s"01  A PIC $picture." -> construct
    assertEachRejected(
      rejected("A(3)", "alphabetic picture A(3)"),
      rejected("X(3)A", "alphabetic picture X(3)A"),
      rejected("X9", "picture X9, which mixes X and 9"),
      rejected("9(3)X", "picture 9(3)X, which mixes X and 9"),
      rejected("9PP", "scaled picture 9PP (symbol P)"),
      rejected("VPP9", "scaled picture VPP9 (symbol P)"),
      rejected("N(3)", "national picture N(3)"),
      rejected("ZZ9", "edited picture ZZ9"),
      rejected("9.9", "edited picture 9.9"),
      rejected("9,9", "edited picture 9,9"),
      rejected("90", "edited picture 90"),
      rejected("$9", "edited picture $9"),
      rejected("-9(3)", "edited picture -9(3)"),
      rejected("9cr", "edited picture 9CR"),
      rejected("9(3)DB", "edited picture 9(3)DB"),
      rejected("1(8)", "picture 1(8)"),
      rejected("9V9V", "picture 9V9V"),
      rejected("SS9", "picture SS9"),
      rejected("9S", "picture 9S"),
      rejected("SX", "picture SX"),
      rejected("S", "picture S"),
      rejected("V", "picture V"),
      rejected("X(0)", "picture X(0)"),
      rejected("9(0)V9", "picture 9(0)V9"),
      rejected("X()", "picture X()"),
      rejected("X(5", "picture X(5"),
      rejected("X(1)(2)", "picture X(1)(2)"),
      rejected("X(1234567890)", "picture X(1234567890)"),
      rejected("9(3)VALUE", "picture 9(3)VALUE"),
      rejected("IS IS X", "picture IS"),
      rejected("X.", "edited picture X."),
      rejected("9(39)", "numeric item with more than 38 digits"),
      rejected("S9(38)V9", "numeric item with more than 38 digits"),
      "01  A PIC." -> "PICTURE without a picture string",
      "01  A PIC X(3), VALUE \"A\"." -> "separator comma",
    )

  @Test def pictureThatSwallowsTheNextLine(): Unit =
    assertRejected(described("01  A PIC", "01  B PIC X."), "picture 01", 6)

  @Test def size(): Unit =
    val tooLarge = "WORKING-STORAGE larger than 16777216 bytes"
    assertEquals(1, Frontend.compile(described("01  A PIC X(16777216).")).workingStorage.size)
    assertRejected(described("01  A PIC X(16777217)."), tooLarge, 5)
    assertRejected(described("01  A PIC X(999999999)X(999999999)X(999999999)."), tooLarge, 5)
    assertRejected(described("01  A PIC X(16777216).", "01  B PIC X."), tooLarge, 6)
    // A record is as large as the largest of its item and the items that redefine it.
    val larger = "01  B REDEFINES A PIC X(16777215)."
    assertEquals(3, Frontend.compile(described("01  A PIC X.", larger, "01  C PIC X.")).workingStorage.size)
    assertRejected(described("01  A PIC X.", larger, "01  C PIC XX."), tooLarge, 7)

  // Clauses

  @Test def otherClauses(): Unit =
    assertEachRejected(
      "01  A REDEFINES B PIC X." -> "REDEFINES of B, which is no item in front of it",
      "01  A PIC X OCCURS 3." -> "OCCURS at level 01",
      "01  A PIC X(3) JUST." -> "JUST clause",
      "01  A PIC X(3) JUSTIFIED RIGHT." -> "JUSTIFIED clause",
      "01  A PIC S9 SIGN LEADING." -> "SIGN clause",
      "01  A PIC S9 LEADING SEPARATE." -> "LEADING clause",
      "01  A PIC 9 BLANK WHEN ZERO." -> "BLANK clause",
      "01  A PIC 9 SYNC." -> "SYNC clause",
      "01  A GLOBAL PIC X." -> "GLOBAL clause",
      "01  A IS EXTERNAL PIC X." -> "IS EXTERNAL in a data description",
      "01  A PIC X VALUES \"A\"." -> "VALUES clause",
      "01  A PIC X FOO." -> "unknown word FOO in a data description",
      "01  A PIC X \"A\"." -> "alphanumeric literal in a data description",
    )

  @Test def otherUsages(): Unit =
    for usage <- Seq("COMP", "COMP-3", "COMP-5", "COMPUTATIONAL", "COMPUTATIONAL-3", "BINARY", "PACKED-DECIMAL", "INDEX") do
      assertEachRejected(
        s"01  A PIC 9(4) USAGE IS $usage." -> s"USAGE $usage",
        s"01  A PIC 9(4) USAGE $usage." -> s"USAGE $usage",
        s"01  A PIC 9(4) $usage." -> s"USAGE $usage",
      )

  @Test def clausesGivenTwice(): Unit =
    assertEachRejected(
      "01  A PIC X PIC X." -> "second PICTURE clause",
      "01  A PIC X VALUE \"A\" VALUE \"A\"." -> "second VALUE clause",
      "01  A PIC X USAGE DISPLAY DISPLAY." -> "second USAGE clause",
    )

  @Test def missingPeriod(): Unit =
    assertRejected(described("01  A PIC X", "01  B PIC X."), "data description without a closing period", 5)
    assertRejected(described("01  A PIC X"), "data description without a closing period", 6)
    assertRejected(
      Src((header().take(2) ++ Seq("DATA DIVISION.", "WORKING-STORAGE SECTION.", "01  A PIC X").map(code))*),
      "data description without a closing period",
      5,
    )

  // VALUE

  @Test def values(): Unit =
    assertEachRejected(
      "01  A PIC X VALUE ALL \"A\"." -> "ALL literal in VALUE",
      "01  A PIC X VALUE QUOTE." -> "figurative constant QUOTE in VALUE",
      "01  A PIC X VALUE LOW-VALUES." -> "figurative constant LOW-VALUES in VALUE",
      "01  A PIC X VALUE." -> "VALUE followed by period",
      "01  A PIC X VALUE B." -> "VALUE followed by B",
      "01  A PIC 9 VALUE - 5." -> "character '-'",
    )

  @Test def valuesThatGnuCobolRefusesForTheType(): Unit =
    assertEachRejected(
      "01  A PIC 9 VALUE SPACE." -> "VALUE SPACE for numeric item A",
      "01  A VALUE SPACES PIC S9V9." -> "VALUE SPACE for numeric item A",
      "01  A PIC 9 VALUE -5." -> "VALUE with a sign for unsigned item A",
      "01  A PIC 9V9 VALUE +5." -> "VALUE with a sign for unsigned item A",
      "01  A PIC X(3) VALUE 1.5." -> "VALUE with a decimal point for alphanumeric item A",
      "01  A PIC X(3) VALUE 1.0." -> "VALUE with a decimal point for alphanumeric item A",
    )

  /** GnuCOBOL writes these past the end of the item. */
  @Test def valuesThatOverrunTheItem(): Unit =
    val message = "VALUE of one repeated character that is longer than item A"
    assertEachRejected(
      "01  A PIC X(2) VALUE \"   \"." -> message,
      "01  A PIC X VALUE \"AA\"." -> message,
      "01  A PIC 9(2) VALUE \"000\"." -> message,
      "01  A VALUE \"\"\"\"\"\" PIC X." -> message,
    )
    for accepted <- Seq(
      "01  A PIC X(3) VALUE \"   \".",
      "01  A PIC X(2) VALUE \"AAB\".",
      "01  A PIC X(2) VALUE 000.",
      "01  A PIC X VALUE SPACES.",
    )
    do assertEquals(1, Frontend.compile(described(accepted)).workingStorage.size, accepted)

  // Use in DISPLAY

  @Test def operandsOfDisplay(): Unit =
    def display(operands: String) = withData("01  A PIC X(3).", "01  N PIC 9.")(s"    DISPLAY $operands.")
    for
      (operands, construct) <- Seq(
        "B" -> "undefined data name B",
        "A b" -> "undefined data name b",
        "N-5" -> "undefined data name N-5",
        "A OF N" -> "undefined data name A OF N",
        "A IN N" -> "undefined data name A IN N",
        "A (1:2)" -> "parenthesis",
        "A, N" -> "separator comma",
        "A SPACE" -> "figurative constant SPACE in DISPLAY",
        "A UPON CONSOLE" -> "DISPLAY UPON",
        "LENGTH OF A" -> "LENGTH in DISPLAY",
        "A FUNCTION" -> "FUNCTION in DISPLAY",
        "N+5" -> "sign not preceded by a space",
        "N - 5" -> "character '-'",
      )
    do assertRejected(display(operands), construct, 8)
