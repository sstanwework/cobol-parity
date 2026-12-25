package cobolparity.frontend

import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import java.util.Optional
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/**
 * Subscripts and reference modifications: the references they make, and what is rejected. ADR-0008 says how they are
 * read, and the corpus programs in corpus/m6 show what GnuCOBOL makes of them.
 */
class ReferencesTest extends Checks:

  private val data = Seq(
    "01  G.",
    "    05  T PIC 9(2) OCCURS 5.",
    "    05  U OCCURS 3.",
    "        10  C PIC X OCCURS 2.",
    "        10  D PIC 9.",
    "            88  ONE VALUE 1.",
    "01  X PIC X(6).",
    "01  R REDEFINES X PIC 9(4).",
    "01  I PIC 9.",
    "01  S PIC S9.",
    "01  V PIC 9V9.",
    "01  A PIC X.",
  )

  /** The line of the first statement. */
  private val line = 5 + data.size + 1

  private def statements(lines: String*): List[Statement] =
    Frontend.compile(withData(data*)(lines.map("    " + _)*)).statements.asScala.toList

  private def displayed(operands: String): List[Operand] = statements(s"DISPLAY $operands.") match
    case List(display: Display) => display.operands.asScala.toList
    case other                  => throw AssertionError(s"no DISPLAY: $other")

  private def ref(name: String, subscripts: Index*): DataReference =
    DataReference(name, subscripts.asJava, Optional.empty())

  private def part(name: String, subscripts: Seq[Index], start: Index, length: Option[Index]): DataReference =
    DataReference(name, subscripts.asJava, Optional.of(ReferenceModification(start, length.toJava)))

  private def lit(value: Int): Index = Index.Literal(value)

  private def item(name: String): Index = Index.Item(DataReference(name))

  private def sum(name: String, addend: Int): Index = Index.Sum(DataReference(name), addend)

  private def assertNot(statement: String, construct: String): Unit =
    assertRejected(withData(data*)(s"    $statement"), construct, line)

  @Test def subscriptsOfEveryForm(): Unit =
    assertEquals(
      List(ref("T OF G", lit(1)), ref("T OF G", item("I")), ref("T OF G", sum("I", 1)), ref("T OF G", sum("I", -1))),
      displayed("T(1) T(I) T(I + 1) T(I - 1)"),
    )
    assertEquals(
      List(
        ref("T OF G", lit(5)),
        ref("T OF G", Index.Item(ref("T OF G", lit(2)))),
        ref("T OF G", Index.Sum(ref("T OF G", item("S")), 3)),
        ref("T OF G", sum("S", 0)),
      ),
      displayed("T(+5) T(T(2)) T(T(S) + 3) T(S + 0)"),
    )

  /** A sign without a space in front starts a literal, so `I+1` is two subscripts, as in GnuCOBOL. */
  @Test def subscriptsOfTablesInTables(): Unit =
    assertEquals(
      List(
        ref("C OF U OF G", item("I"), lit(2)),
        ref("C OF U OF G", item("I"), lit(1)),
        ref("C OF U OF G", item("I"), lit(1)),
        ref("D OF U OF G", item("S")),
        ref("U OF G", lit(3)),
      ),
      displayed("C(I 2) C OF U(I +1) C(I+1) D IN U OF G(S) U(3)"),
    )

  @Test def aReferenceGoesOnBehindTheEndOfTheLine(): Unit =
    assertEquals(
      List(Display(List[Operand](ref("C OF U OF G", item("I"), lit(1))).asJava, true, line)),
      statements("DISPLAY C OF U(I", "+1)."),
    )

  @Test def referenceModificationOfEveryForm(): Unit =
    assertEquals(
      List(
        part("X", Nil, lit(2), Some(lit(3))),
        part("X", Nil, item("I"), None),
        part("X", Nil, sum("I", 1), Some(item("I"))),
        part("X", Nil, lit(1), Some(sum("I", -1))),
      ),
      displayed("X(2:3) X(I:) X(I + 1:I) X(+1:I - 1)"),
    )
    assertEquals(
      List(
        part("T OF G", Seq(lit(2)), lit(1), Some(lit(1))),
        part("G", Nil, Index.Item(ref("T OF G", lit(1))), Some(lit(4))),
        part("R", Nil, lit(4), None),
        part("V", Nil, lit(1), Some(lit(2))),
      ),
      displayed("T(2)(1:1) G(T(1):4) R(4:) V(1:2)"),
    )

  @Test def conditionNamesTakeTheSubscriptsOfTheirItem(): Unit =
    val one = Ir.number("1")
    statements("IF ONE OF U(I) CONTINUE.", "SET ONE(2) TO TRUE.") match
      case List(choice: Choice, set) =>
        assertEquals(
          Relation(ref("D OF U OF G", item("I")), RelationalOperator.EQUAL, one),
          choice.branches.get(0).condition,
        )
        assertEquals(Move(one, List(ref("D OF U OF G", lit(2))).asJava, line + 1), set)
      case other => throw AssertionError(s"not an IF and a SET: $other")

  @Test def initialize(): Unit =
    assertEquals(
      List(
        Initialize(
          List(ref("G"), ref("T OF G", item("I")), part("X", Nil, lit(2), Some(lit(2))), ref("I")).asJava,
          line,
        )
      ),
      statements("INITIALIZE G T(I) X(2:2) I."),
    )

  /** GnuCOBOL's compiler knows the length of such a part, and turns a literal into text for it as for an item. */
  @Test def aPartWithAFixedLengthIsComparedAsAnItemOfThatLength(): Unit =
    def condition(text: String) = statements(s"IF $text CONTINUE.") match
      case List(c: Choice) => c.branches.get(0).condition
      case other           => throw AssertionError(s"no IF: $other")
    assertEquals(Relation(part("X", Nil, lit(3), Some(lit(2))), RelationalOperator.EQUAL, AlphanumericLiteral("-1")),
      condition("X(3:2) = -12"))
    assertEquals(Relation(part("X", Nil, item("I"), Some(lit(2))), RelationalOperator.EQUAL, AlphanumericLiteral("-1")),
      condition("X(I:2) = -12"))
    assertEquals(Relation(part("X", Nil, lit(5), None), RelationalOperator.EQUAL, AlphanumericLiteral("00")),
      condition("X(5:) = ZERO"))
    assertEquals(Relation(part("X", Nil, lit(5), Some(item("I"))), RelationalOperator.EQUAL, FigurativeConstant.ZERO),
      condition("X(5:I) = ZERO"))

  @Test def subscriptsThatAreWrong(): Unit =
    for (statement, construct) <- Seq(
        "DISPLAY T." -> "table element T without subscripts",
        "DISPLAY T(1 2)." -> "2 subscripts for T, which lies in 1 table",
        "DISPLAY C(1)." -> "1 subscript for C, which lies in 2 tables",
        "DISPLAY X(1)." -> "subscripts for X, which lies in no table",
        "DISPLAY T(0)." -> "subscript 0 of T outside 1 to 5",
        "DISPLAY T(6)." -> "subscript 6 of T outside 1 to 5",
        "DISPLAY T(-1)." -> "subscript -1 of T outside 1 to 5",
        "DISPLAY C(4 1)." -> "subscript 4 of C outside 1 to 3",
        "DISPLAY C(1 3)." -> "subscript 3 of C outside 1 to 2",
        "DISPLAY T(1.0)." -> "literal with decimal places as subscript of T",
        "DISPLAY T(A)." -> "alphanumeric item A as subscript of T",
        "DISPLAY T(G)." -> "group item G as subscript of T",
        "DISPLAY T(V)." -> "item V with decimal places as subscript of T",
        "DISPLAY T(X(1:1))." -> "reference modification of X as subscript of T",
        "DISPLAY T(ONE(1))." -> "condition name ONE as a data name",
        "DISPLAY T(I + -1)." -> "numeric literal behind + in subscript of T",
        "DISPLAY T(I + I)." -> "I behind + in subscript of T",
        "DISPLAY T(I * 2)." -> "'*' as subscript of T",
        "DISPLAY T(I + 2147483648)." -> "literal 2147483648 behind + in subscript of T",
        "DISPLAY T(I+1)." -> "2 subscripts for T, which lies in 1 table",
        "DISPLAY T(I-1)." -> "undefined data name I-1",
        "DISPLAY T (1)." -> "parenthesis",
        "DISPLAY T(1) (1:1)." -> "parenthesis",
        "IF ONE(1)(1:1) CONTINUE." -> "parenthesis behind condition name ONE",
        "IF ONE CONTINUE." -> "table element ONE without subscripts",
        "IF I (1) = 1 CONTINUE." -> "parenthesis behind an operand (subscript or reference modification)",
        "COMPUTE I = I (1)." -> "parenthesis where an operator is expected",
      )
    do assertNot(statement, construct)

  @Test def partsThatAreWrong(): Unit =
    for (statement, construct) <- Seq(
        "DISPLAY X(0:1)." -> "start 0 of a reference modification of X outside 1 to 6",
        "DISPLAY X(7:)." -> "start 7 of a reference modification of X outside 1 to 6",
        "DISPLAY X(2:6)." -> "length 6 of a reference modification of X outside 1 to 5",
        "DISPLAY X(I:7)." -> "length 7 of a reference modification of X outside 1 to 6",
        "DISPLAY X(1:0)." -> "length 0 of a reference modification of X outside 1 to 6",
        "DISPLAY X(V:1)." -> "item V with decimal places as start of a reference modification of X",
        "DISPLAY X(1:V)." -> "item V with decimal places as length of a reference modification of X",
        "DISPLAY X(1:2:3)." -> "':' where ) is expected in a reference modification of X",
        "DISPLAY X(I+1:1)." -> "numeric literal where : is expected in a reference modification of X",
        "DISPLAY T(1)(2)." -> "parenthesis where : is expected in a reference modification of T",
        "DISPLAY T(2:1)." -> "table element T without subscripts",
        "ADD 1 TO X(1:1)." -> "reference modification of X as receiver of ADD",
        "ADD R(1:1) TO I." -> "reference modification of R as operand of ADD",
        "COMPUTE I = R(1:1) + 1." -> "reference modification of R as operand of COMPUTE",
        "PERFORM R(1:1) TIMES CONTINUE END-PERFORM." -> "reference modification of R as the count of PERFORM ... TIMES",
        "GO TO P DEPENDING ON R(1:1)." -> "reference modification of R as the number of GO TO ... DEPENDING ON",
        "IF X(1:2) = I + 1 CONTINUE." -> "reference modification of X compared with an expression",
        "IF X(I:I) = 12 CONTINUE." -> "numeric literal compared with a part of X whose length is an item",
        "IF X(I:) = 12 CONTINUE." -> "numeric literal compared with a part of X whose length is an item",
        "MOVE V TO X(1:2)." -> "MOVE of a number with decimal places to alphanumeric item X",
        "MOVE 1.5 TO G(1:2)." -> "MOVE of a number with decimal places to alphanumeric item G",
      )
    do assertNot(statement, construct)

  /**
   * GnuCOBOL's compiler takes a part with a literal start and a length from an item to end with its item at the latest,
   * and settles = and NOT = with a longer text, even if the part reaches behind the item when the program runs. See
   * corpus/m6/rejected/compare-part-with-longer-text.cbl.
   */
  @Test def aTextLongerThanThePartCanBeAtCompileTime(): Unit =
    val longer =
      "alphanumeric literal longer than the rest of X compared for equality with a part whose length is an item"
    for (statement, construct) <- Seq(
        "IF X(5:I) = 'ABC' CONTINUE." -> longer,
        "IF 'ABC' NOT = X(5:I) CONTINUE." -> longer,
        "IF X(6:I + 1) = ' B' CONTINUE." -> longer,
        "IF X(5:I) = 'A' OR 'ABC' CONTINUE." -> longer,
        "IF NOT X(5:I) = 'ABC' CONTINUE." -> longer,
        "EVALUATE (X(5:I)) WHEN 'ABC' CONTINUE END-EVALUATE." -> longer,
        "EVALUATE X(5:I) WHEN NOT 'ABC' CONTINUE END-EVALUATE." -> longer,
        "IF T(1)(2:I) = 'AB' CONTINUE." -> longer.replace("of X", "of T OF G"),
      )
    do assertNot(statement, construct)
    val accepted = statements(
      "IF X(5:I) = 'AB  ' CONTINUE.",
      "IF X(5:I) < 'ABC' CONTINUE.",
      "IF (X(5:I)) = 'ABC' CONTINUE.",
      "IF X(5:I) = ('ABC') CONTINUE.",
      "IF X(I:I) = 'ABCDEFG' CONTINUE.",
      "IF X(5:) = 'ABC' CONTINUE.",
      "EVALUATE X(5:I) WHEN 'A' THRU 'ABC' CONTINUE END-EVALUATE.",
    )
    assertEquals(7, accepted.size)

  /** Places known at compile time: literal subscripts, and parts with a literal start and length. */
  @Test def aNumberMovedOntoBytesItShares(): Unit =
    for (statement, construct) <- Seq(
        "MOVE R TO X(2:4)." -> "MOVE between R and X, which share bytes, one of them a number",
        "MOVE X(2:4) TO R." -> "MOVE between X and R, which share bytes, one of them a number",
        "MOVE T(2) TO G(3:3)." -> "MOVE between T OF G and G, which share bytes, one of them a number",
      )
    do assertNot(statement, construct)
    val accepted = statements("MOVE T(2) TO T(2).", "MOVE R TO X(5:2).", "MOVE R TO X(I:4).", "MOVE X(I:2) TO R.")
    assertEquals(4, accepted.size)

  @Test def initializeWithAPhrase(): Unit =
    for (statement, construct) <- Seq(
        "INITIALIZE X REPLACING ALPHANUMERIC BY 'A'." -> "INITIALIZE ... REPLACING",
        "INITIALIZE X WITH FILLER." -> "INITIALIZE ... WITH",
        "INITIALIZE X ALL TO VALUE." -> "INITIALIZE ... ALL",
        "INITIALIZE X NUMERIC TO VALUE." -> "INITIALIZE ... NUMERIC",
        "INITIALIZE X THEN TO DEFAULT." -> "INITIALIZE ... THEN",
        "INITIALIZE X DEFAULT." -> "INITIALIZE ... DEFAULT",
        "INITIALIZE." -> "period as operand of INITIALIZE",
        "INITIALIZE X 'A'." -> "alphanumeric literal where a statement is expected",
        "INITIALIZE ONE(1)." -> "condition name ONE as a data name",
        "INITIALIZE T." -> "table element T without subscripts",
      )
    do assertNot(statement, construct)

  @Test def aCountOfPerformWithSubscripts(): Unit =
    assertEquals(
      List(InlinePerform(List[Statement](Continue(line)).asJava, Times(ref("T OF G", item("I"))), line)),
      statements("PERFORM T(I) TIMES CONTINUE END-PERFORM."),
    )
