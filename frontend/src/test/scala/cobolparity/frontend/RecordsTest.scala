package cobolparity.frontend

import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/** Groups, FILLER, REDEFINES, OCCURS and qualified names: the items they make, and the names that find them. */
class RecordsTest extends Checks:

  private def records(data: String*): Seq[DataItem] =
    Frontend.compile(withData(data*)("    STOP RUN.")).workingStorage.asScala.toSeq

  /** An item as `level name offset+length`, with its kind, its OCCURS, REDEFINES and the items below it. */
  private def layout(item: DataItem): String =
    val kind = item.`type` match
      case _: AlphanumericType => "X"
      case _: NumericType      => "9"
      case _: GroupType        => "G"
    val occurs = if item.occurs.isPresent then s" x${item.occurs.getAsInt}" else ""
    val redefines = if item.redefines then " R" else ""
    val below = if item.items.isEmpty then "" else item.items.asScala.map(layout).mkString(" (", ", ", ")")
    s"${item.level} ${item.name} $kind ${item.offset}+${item.`type`.length}$occurs$redefines$below"

  @Test def itemsLieInTheirGroupsOneBehindTheOther(): Unit =
    assertEquals(
      Seq(
        "1 G G 0+9 (5 A X 0+2, 5 FILLER X 2+1, 5 W G 3+6 (10 T G 3+2 x3 (15 N 9 3+1, 15 FILLER X 4+1)), 5 R X 3+6 R)",
        "1 H X 0+20 R",
        "77 S 9 0+1",
        "1 L G 0+3 (2 M G 0+2 (49 M1 X 0+1, 49 M2 X 1+1), 2 M3 X 2+1)",
      ),
      records(
        "01  G.",
        "    05  A PIC X(2).",
        "    05  FILLER PIC X.",
        "    05  W.",
        "        10  T OCCURS 3 TIMES.",
        "            15  N PIC 9.",
        "            15  PIC X.",
        "    05  R REDEFINES W PIC X(6).",
        "01  H REDEFINES G PIC X(20).",
        "77  S PIC S9.",
        "1 L.",
        "  2 M.",
        "    49 M1 PIC X.",
        "    49 M2 PIC X.",
        "  2 M3 PIC X.",
      ).map(layout),
    )

  @Test def severalRedefinitionsOfOneItem(): Unit =
    assertEquals(
      Seq("1 A X 0+3", "1 B X 0+2 R", "1 C X 0+5 R", "1 D G 0+4 R (5 D1 9 0+4)", "1 E X 0+1"),
      records(
        "01  A PIC X(3).",
        "01  B REDEFINES A PIC X(2).",
        "01  C REDEFINES A PIC X(5).",
        "01  D REDEFINES A.",
        "    05  D1 PIC 9(4).",
        "01  E PIC X.",
      ).map(layout),
    )
    assertEquals(
      Seq("1 G G 0+8 (5 A X 0+4, 5 B G 0+2 R (10 B1 X 0+1 x2), 5 C X 0+3 R, 5 E X 4+4)"),
      records(
        "01  G.",
        "    05  A PIC X(4).",
        "    05  B REDEFINES A.",
        "        10  B1 PIC X OCCURS 2.",
        "    05  C REDEFINES A PIC X(3).",
        "    05  E PIC X(4).",
      ).map(layout),
    )

  @Test def valuesOfGroupsAndTables(): Unit =
    val items = records(
      "01  G VALUE 'AB'.",
      "    05  T PIC X OCCURS 4.",
      "01  H.",
      "    05  U OCCURS 2 VALUE ZERO.",
      "        10  U1 PIC X.",
      "    05  V PIC 9 OCCURS 3 VALUE 7.",
    )
    assertEquals(Some(AlphanumericLiteral("AB")), items.head.value.toScala)
    assertEquals(Some(FigurativeConstant.ZERO), items(1).items.get(0).value.toScala)
    assertEquals(Some(Ir.number("7")), items(1).items.get(1).value.toScala)

  // Names

  private val data = Seq(
    "01  R.",
    "    05  G.",
    "        10  A PIC X.",
    "        10  B PIC X.",
    "    05  H.",
    "        10  A PIC X.",
    "    05  B PIC X.",
    "01  S.",
    "    05  A PIC X.",
    "        88  F VALUE 'F'.",
    "01  FS.",
    "    05  FILLER.",
    "        10  C PIC X.",
  )

  /** The full names of the items that DISPLAY shows, with each operand on a line of its own. */
  private def displayed(operands: String*): Seq[String] =
    val lines = ("    DISPLAY" +: operands.map("        " + _)) :+ "        ."
    Frontend.compile(withData(data*)(lines*)).statements.get(0) match
      case d: Display => d.operands.asScala.toSeq.collect { case r: DataReference => r.name }
      case other      => Seq(s"no DISPLAY: $other")

  @Test def aNameIsQualifiedByTheGroupsAroundIt(): Unit =
    assertEquals(
      Seq("A OF G OF R", "A OF H OF R", "A OF S", "A OF G OF R", "A OF H OF R", "B OF G OF R", "G OF R", "R", "C OF FS"),
      displayed("A OF G", "A IN H", "A OF S", "A IN G IN R", "a of h of r", "B OF G", "G", "R", "C"),
    )
    assertEquals("A OF S = 'F'", Meaning.ofFirstIf(withData(data*)("    IF F DISPLAY 'Y'.")))
    assertEquals("A OF S = 'F'", Meaning.ofFirstIf(withData(data*)("    IF F OF S DISPLAY 'Y'.")))

  /** GnuCOBOL does not prefer the item that the qualifiers fit most closely. */
  @Test def aNameMustFitOneItemOnly(): Unit =
    val line = 5 + data.size + 1
    for (operands, construct) <- Seq(
        "A" -> "ambiguous data name A",
        "A OF R" -> "ambiguous data name A OF R",
        "B OF R" -> "ambiguous data name B OF R",
        "A OF R OF G" -> "undefined data name A OF R OF G",
        "G OF A" -> "undefined data name G OF A",
        "A OF X" -> "undefined data name A OF X",
        "C OF FILLER" -> "undefined data name C OF FILLER",
        "A OF" -> "OF followed by period",
        "F OF G" -> "undefined data name F OF G",
      )
    do assertRejected(withData(data*)(s"    DISPLAY $operands."), construct, line)

  @Test def aTableElementNeedsSubscripts(): Unit =
    assertRejected(
      withData("01  G.", "    05  T OCCURS 2.", "        10  A PIC X.")("    DISPLAY A."),
      "table element A without subscripts",
      9,
    )
    assertRejected(
      withData("01  G.", "    05  FILLER OCCURS 2.", "        10  A PIC 9.", "            88  F VALUE 1.")(
        "    IF F DISPLAY 'Y'."
      ),
      "table element F without subscripts",
      10,
    )

  // MOVE

  @Test def aGroupMovesItsBytes(): Unit =
    val source = withData("01  G.", "    05  A PIC X.", "01  N PIC 9V9.")(
      "    MOVE 12 TO G.",
      "    MOVE N TO G.",
      "    MOVE G TO N.",
      "    MOVE SPACE TO G.",
    )
    assertEquals(4, Frontend.compile(source).statements.size)
    assertRejected(
      withData("01  G.", "    05  A PIC X.")("    MOVE 1.5 TO G."),
      "MOVE of a literal with decimal places to group item G",
      8,
    )
    assertRejected(
      withData("01  G.", "    05  A PIC X.")("    ADD 1 TO G."),
      "group item G as receiver of ADD",
      8,
    )

  /** GnuCOBOL does not compile these. With an expression its compiler even crashes. */
  @Test def aGroupIsNoNumber(): Unit =
    for (statement, construct) <- Seq(
        "PERFORM P G TIMES." -> "group item G as the count of PERFORM ... TIMES",
        "GO TO P DEPENDING ON G." -> "group item G as the number of GO TO ... DEPENDING ON",
        "PERFORM P VARYING G FROM 1 BY 1 UNTIL G > 2." -> "group item G as the item of PERFORM VARYING",
        "PERFORM P VARYING N FROM G BY 1 UNTIL N > 2." -> "group item G as the start of PERFORM VARYING",
        "ADD G TO N." -> "group item G as operand of ADD",
        "COMPUTE N = G + 1." -> "group item G as operand of COMPUTE",
        "IF G = N + 1 DISPLAY 'Y'." -> "group item G compared with an expression",
      )
    do
      val source = withData("01  G.", "    05  A PIC 9.", "01  N PIC 9.")(s"    $statement", "P.", "    DISPLAY 'P'.")
      assertRejected(source, construct, 9)

  /** TIMES stands behind the whole name of the count, with its qualifiers. In front of TIMES it is no paragraph. */
  @Test def aQualifiedCountOfPerform(): Unit =
    val source = withData("01  G.", "    05  N PIC 9.", "01  H.", "    05  N PIC 9.")(
      "    PERFORM N OF G TIMES DISPLAY 'X' END-PERFORM.",
      "    PERFORM P N IN H TIMES.",
      "    STOP RUN.",
      "P.",
      "    DISPLAY 'P'.",
    )
    assertEquals(
      List(
        InlinePerform(List[Statement](Ir.display(10, true, "X")).asJava, Times(DataReference("N OF G")), 10),
        Perform(ProcedureReference(0), ProcedureReference(0), Times(DataReference("N OF H")), 11),
        StopRun(12),
      ),
      Frontend.compile(source).statements.asScala.toList,
    )

  /** Places that are known when the program is compiled. ADR-0008 says why a number makes a difference. */
  @Test def aMoveBetweenItemsThatShareBytes(): Unit =
    def shared(statements: String*) = withData(
      "01  G.",
      "    05  A PIC X.",
      "    05  N4 PIC 9(4).",
      "01  G2 REDEFINES G.",
      "    05  M5 PIC 9(5).",
      "01  G3 REDEFINES G.",
      "    05  X5 PIC X(5).",
      "    05  N0 PIC 9(5).",
    )(statements*)
    for (statement, construct) <- Seq(
        "MOVE N4 TO M5." -> "MOVE between N4 OF G and M5 OF G2, which share bytes, one of them a number",
        "MOVE M5 TO X5." -> "MOVE between M5 OF G2 and X5 OF G3, which share bytes, one of them a number",
        "MOVE G TO N4." -> "MOVE between G and N4 OF G, which share bytes, one of them a number",
        "MOVE A TO A M5." -> "MOVE between A OF G and M5 OF G2, which share bytes, one of them a number",
      )
    do assertRejected(shared(s"    $statement"), construct, 14)
    // An item to itself, text to text, and numbers that do not share bytes.
    assertEquals(
      4,
      Frontend.compile(shared("    MOVE M5 TO M5.", "    MOVE X5 TO G.", "    MOVE A TO X5.", "    MOVE N0 TO M5."))
        .statements.size,
    )
