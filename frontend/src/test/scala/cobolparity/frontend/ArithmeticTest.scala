package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.frontend.Src.withData
import cobolparity.ir.*
import cobolparity.ir.SizeErrorPhrases.NONE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*

/** The arithmetic statements: their grammar, their IR, and what is rejected in them. */
class ArithmeticTest extends Checks:

  /** Four numeric items and an alphanumeric one, then `statements` from source line 11. */
  private def source(statements: String*): Array[Byte] =
    withData("01  A PIC 9(3).", "01  B PIC S9(3)V9.", "01  C PIC 9(3).", "01  D PIC 9(5).", "01  X PIC X(3).")(
      statements*
    )

  private def a = DataReference("A")
  private def b = DataReference("B")
  private def c = DataReference("C")
  private def d = DataReference("D")

  private def plus(left: Expression, right: Expression) = Operation(Operator.ADD, left, right)
  private def minus(left: Expression, right: Expression) = Operation(Operator.SUBTRACT, left, right)

  /** The receivers named in `names`, where a name with an R behind it is rounded: `A BR`. */
  private def receivers(names: String): java.util.List[Receiver] =
    names.split(' ').map(n => Receiver(DataReference(n.take(1)), n.endsWith("R"))).toSeq.asJava

  private def assertUpdates(statement: String, operator: Operator, operand: Expression, names: String): Unit =
    assertAccepted(source(statement), Update(operator, operand, receivers(names), NONE, 11))

  private def assertComputes(statement: String, expression: Expression, names: String): Unit =
    assertAccepted(source(statement), Compute(expression, receivers(names), NONE, 11))

  private def assertNot(statement: String, construct: String): Unit = assertRejected(source(statement), construct, 11)

  // ADD and SUBTRACT

  @Test def addTo(): Unit =
    assertUpdates("ADD A TO B.", Operator.ADD, a, "B")
    assertUpdates("ADD 1.50 TO B.", Operator.ADD, number("1.50"), "B")
    assertUpdates("ADD A B C TO D.", Operator.ADD, plus(plus(a, b), c), "D")
    assertUpdates("ADD A TO A B ROUNDED C D ROUNDED.", Operator.ADD, a, "A BR C DR")

  @Test def addGiving(): Unit =
    assertComputes("ADD A B GIVING C.", plus(a, b), "C")
    assertComputes("ADD A TO B GIVING C.", plus(b, a), "C")
    assertComputes("ADD A B TO C GIVING D ROUNDED A.", plus(c, plus(a, b)), "DR A")
    assertComputes("ADD A GIVING C.", a, "C")
    assertComputes("ADD A TO 5 GIVING C.", plus(number("5"), a), "C")

  @Test def subtractFrom(): Unit =
    assertUpdates("SUBTRACT A FROM B.", Operator.SUBTRACT, a, "B")
    assertUpdates("SUBTRACT A -2 FROM B C ROUNDED.", Operator.SUBTRACT, plus(a, number("-2")), "B CR")

  @Test def subtractGiving(): Unit =
    assertComputes("SUBTRACT A FROM B GIVING C.", minus(b, a), "C")
    assertComputes("SUBTRACT A B FROM C GIVING D ROUNDED.", minus(minus(c, a), b), "DR")
    assertComputes("SUBTRACT A FROM 5 GIVING C.", minus(number("5"), a), "C")

  @Test def constantsAreAddedUpFromTheLeft(): Unit =
    assertUpdates("ADD 1 2 A TO B.", Operator.ADD, plus(number("3"), a), "B")
    assertUpdates("ADD A 1 2 TO B.", Operator.ADD, plus(plus(a, number("1")), number("2")), "B")
    assertUpdates("SUBTRACT 1.5 0.5 FROM B.", Operator.SUBTRACT, number("2"), "B")
    assertComputes("ADD 1.5 TO 2 GIVING B.", number("3.5"), "B")
    assertComputes("SUBTRACT 1 2 FROM 10 GIVING B.", number("7"), "B")
    // With GIVING the operands are subtracted one by one, so only literals directly behind FROM meet its literal.
    assertComputes("SUBTRACT 1 A 2 FROM 10 GIVING B.", minus(minus(number("9"), a), number("2")), "B")
    assertComputes("SUBTRACT 1 2 FROM A GIVING B.", minus(minus(a, number("1")), number("2")), "B")

  @Test def overSeveralLinesAndInTheMiddleOfASentence(): Unit =
    assertAccepted(
      source("    ADD", "      A", "      TO B", "      C SUBTRACT A FROM", "      B ROUNDED STOP RUN."),
      Update(Operator.ADD, a, receivers("B C"), NONE, 11),
      Update(Operator.SUBTRACT, a, receivers("BR"), NONE, 14),
      StopRun(15),
    )

  @Test def operandsOutsideTheSubset(): Unit =
    assertNot("ADD X TO A.", "alphanumeric item X as operand of ADD")
    assertNot("ADD \"1\" TO A.", "alphanumeric literal as operand of ADD")
    assertNot("ADD A \"1\" TO A.", "alphanumeric literal as operand of ADD")
    assertNot("ADD ZERO TO A.", "figurative constant ZERO in ADD")
    assertNot("ADD A ZEROS TO A.", "figurative constant ZEROS in ADD")
    assertNot("SUBTRACT SPACE FROM A.", "figurative constant SPACE in SUBTRACT")
    assertNot("ADD CORRESPONDING A TO B.", "ADD CORRESPONDING")
    assertNot("SUBTRACT CORR A FROM B.", "SUBTRACT CORRESPONDING")
    assertNot("ADD TO A.", "TO as operand of ADD")
    assertNot("ADD.", "period as operand of ADD")
    assertNot("ADD FUNCTION PI TO A.", "FUNCTION as operand of ADD")
    assertNot("ADD LENGTH OF A TO A.", "LENGTH as operand of ADD")
    assertNot("ADD RETURN-CODE TO A.", "RETURN-CODE as operand of ADD")
    assertNot("ADD E TO A.", "undefined data name E")
    assertNot("ADD A OF B TO B.", "undefined data name A OF B")
    assertNot("ADD A, B TO C.", "separator comma")

  @Test def receiversOutsideTheSubset(): Unit =
    assertNot("ADD A TO X.", "alphanumeric item X as receiver of ADD")
    assertNot("ADD A B GIVING X.", "alphanumeric item X as receiver of ADD")
    assertNot("ADD A TO 5.", "numeric literal as receiver of ADD")
    assertNot("SUBTRACT A FROM 5 B.", "numeric literal as receiver of SUBTRACT")
    assertNot("ADD A TO.", "period as receiver of ADD")
    assertNot("ADD A B GIVING.", "period as receiver of ADD")
    assertNot("ADD A TO B GIVING 5.", "numeric literal as receiver of ADD")
    assertNot("ADD A TO RETURN-CODE.", "RETURN-CODE as receiver of ADD")
    assertNot("ADD A TO B ROUNDED MODE IS TRUNCATION.", "ROUNDED MODE")
    assertNot("ADD A TO B ROUNDED ROUNDED.", "unknown word ROUNDED")

  @Test def formsGnuCobolRefuses(): Unit =
    assertNot("ADD A TO B C GIVING D.", "GIVING after the receivers of ADD")
    assertNot("ADD A TO B ROUNDED GIVING D.", "GIVING after the receivers of ADD")
    assertNot("SUBTRACT A FROM B C GIVING D.", "GIVING after the receivers of SUBTRACT")
    assertNot("SUBTRACT A B GIVING C.", "SUBTRACT with GIVING where FROM is expected")
    assertNot("ADD A B.", "ADD with period where TO is expected")
    assertNot("ADD A FROM B.", "ADD with FROM where TO is expected")
    assertNot("SUBTRACT A TO B.", "SUBTRACT with TO where FROM is expected")

  // MULTIPLY and DIVIDE

  private def times(left: Expression, right: Expression) = Operation(Operator.MULTIPLY, left, right)
  private def over(left: Expression, right: Expression) = Operation(Operator.DIVIDE, left, right)

  @Test def multiplyBy(): Unit =
    assertUpdates("MULTIPLY A BY B.", Operator.MULTIPLY, a, "B")
    assertUpdates("MULTIPLY 1.5 BY B ROUNDED C A.", Operator.MULTIPLY, number("1.5"), "BR C A")

  @Test def multiplyGiving(): Unit =
    assertComputes("MULTIPLY A BY B GIVING C ROUNDED D.", times(b, a), "CR D")
    assertComputes("MULTIPLY A BY 5 GIVING C.", times(number("5"), a), "C")
    assertComputes("MULTIPLY 5 BY 0.2 GIVING C.", number("1"), "C")

  @Test def divideInto(): Unit =
    assertUpdates("DIVIDE A INTO B.", Operator.DIVIDE, a, "B")
    assertUpdates("DIVIDE 2 INTO B ROUNDED C A.", Operator.DIVIDE, number("2"), "BR C A")

  @Test def divideGiving(): Unit =
    assertComputes("DIVIDE A INTO B GIVING C D ROUNDED.", over(b, a), "C DR")
    assertComputes("DIVIDE A BY B GIVING C D ROUNDED.", over(a, b), "C DR")
    assertComputes("DIVIDE 2 INTO A GIVING C.", over(a, number("2")), "C")
    assertComputes("DIVIDE A INTO 2 GIVING C.", over(number("2"), a), "C")
    assertComputes("DIVIDE 2 INTO 6 GIVING C.", number("3"), "C")
    assertComputes("DIVIDE 6 BY 2 GIVING C.", number("3"), "C")
    assertComputes("DIVIDE 6 BY 4 GIVING C.", over(number("6"), number("4")), "C")

  private def assertDivides(statement: String, dividend: Expression, divisor: Expression, quotient: String): Unit =
    assertAccepted(
      source(statement),
      DivideWithRemainder(dividend, divisor, receivers(quotient).get(0), d, NONE, 11),
    )

  @Test def divideWithRemainder(): Unit =
    assertDivides("DIVIDE A BY B GIVING C REMAINDER D.", a, b, "C")
    assertDivides("DIVIDE A INTO B GIVING C ROUNDED REMAINDER D.", b, a, "CR")
    // Literals are not folded here, so they can be as long as they like.
    assertDivides("DIVIDE 6 BY 2 GIVING C REMAINDER D.", number("6"), number("2"), "C")
    assertDivides(s"DIVIDE 2 INTO ${"9" * 20} GIVING C REMAINDER D.", number("9" * 20), number("2"), "C")
    // corpus/m3/accepted/remainder-not-rounded.cbl
    assertDivides("DIVIDE A BY B GIVING C REMAINDER D ROUNDED.", a, b, "C")

  @Test def multiplyAndDivideFormsGnuCobolRefuses(): Unit =
    assertNot("MULTIPLY A B BY C.", "MULTIPLY with B where BY is expected")
    assertNot("MULTIPLY A INTO B.", "MULTIPLY with INTO where BY is expected")
    assertNot("MULTIPLY A BY B C GIVING D.", "GIVING after the receivers of MULTIPLY")
    assertNot("MULTIPLY 2 BY 3.", "numeric literal as receiver of MULTIPLY")
    assertNot("DIVIDE A BY B.", "DIVIDE ... BY without GIVING")
    assertNot("DIVIDE A BY B C GIVING D.", "DIVIDE ... BY without GIVING")
    assertNot("DIVIDE A TO B.", "DIVIDE with TO where INTO is expected")
    assertNot("DIVIDE A INTO B C GIVING D.", "GIVING after the receivers of DIVIDE")
    assertNot("DIVIDE A INTO B REMAINDER D.", "REMAINDER without GIVING")
    assertNot("DIVIDE A BY B GIVING C D REMAINDER A.", "REMAINDER after several receivers")
    assertNot("DIVIDE A BY B GIVING C REMAINDER 5.", "numeric literal as receiver of REMAINDER")
    assertNot("DIVIDE A BY B GIVING C REMAINDER D A.", "unknown word A")
    assertNot("MULTIPLY A BY B GIVING C REMAINDER D.", "unknown word REMAINDER")

  @Test def multiplyAndDivideFormsOutsideTheSubset(): Unit =
    assertNot("MULTIPLY ZERO BY A.", "figurative constant ZERO in MULTIPLY")
    assertNot("DIVIDE A BY ZERO GIVING B.", "figurative constant ZERO in DIVIDE")
    assertNot("MULTIPLY X BY A.", "alphanumeric item X as operand of MULTIPLY")
    assertNot("DIVIDE A INTO X.", "alphanumeric item X as receiver of DIVIDE")
    assertNot("DIVIDE A BY B GIVING C ROUNDED MODE IS TRUNCATION.", "ROUNDED MODE")
    assertNot("DIVIDE A BY B GIVING C REMAINDER D ROUNDED MODE IS TRUNCATION.", "ROUNDED MODE")
    val long = "9" * 10
    assertNot(s"MULTIPLY $long BY $long GIVING A.", "operation on two literals that takes more than 18 digits")

  // SIZE ERROR phrases and END- words

  private def show(text: String, line: Int = 11) = Ir.display(line, true, text)

  private def phrases(onError: Statement*)(notOnError: Statement*) = SizeErrorPhrases(onError.asJava, notOnError.asJava)

  /** ADD A TO the item called `to`, with these phrases. */
  private def add(to: String, phrases: SizeErrorPhrases) = Update(Operator.ADD, a, receivers(to), phrases, 11)

  /** Compiles `text`, broken into lines that end before column 72, and compares it without the line numbers. */
  private def assertReads(text: String, statements: Statement*): Unit =
    val lines = text.split(" (?=SIZE|ON SIZE|NOT|DISPLAY|END)").toSeq
    assertEquals(statements, Frontend.compile(source(lines*)).statements.asScala.map(onLine11).toSeq)

  private def onLine11(statement: Statement): Statement =
    def all(statements: java.util.List[Statement]) = statements.asScala.map(onLine11).asJava
    def both(phrases: SizeErrorPhrases) = SizeErrorPhrases(all(phrases.onSizeError), all(phrases.notOnSizeError))
    statement match
      case d: Display  => Display(d.operands, d.advancing, 11)
      case m: Move     => Move(m.sender, m.receivers, 11)
      case i: Initialize => Initialize(i.items, 11)
      case c: ControlStatement => c
      case _: Continue => Continue(11)
      case _: StopRun  => StopRun(11)
      case u: Update   => Update(u.operator, u.operand, u.receivers, both(u.phrases), 11)
      case c: Compute  => Compute(c.expression, c.receivers, both(c.phrases), 11)
      case d: DivideWithRemainder =>
        DivideWithRemainder(d.dividend, d.divisor, d.quotient, d.remainder, both(d.phrases), 11)
      case c: Choice =>
        Choice(c.branches.asScala.map(b => Branch(b.condition, all(b.statements))).asJava, all(c.otherwise), 11)

  @Test def sizeErrorPhrases(): Unit =
    for words <- Seq("ON SIZE ERROR", "SIZE ERROR") do
      assertReads(s"ADD A TO B $words DISPLAY 'E'.", add("B", phrases(show("E"))()))
      assertReads(s"ADD A TO B NOT $words DISPLAY 'N'.", add("B", phrases()(show("N"))))
      val both = add("B", phrases(show("E"))(show("N")))
      assertReads(s"ADD A TO B $words DISPLAY 'E' NOT $words DISPLAY 'N'.", both)
      assertReads(s"ADD A TO B NOT $words DISPLAY 'N' $words DISPLAY 'E'.", both)

  @Test def phrasesOfEveryForm(): Unit =
    val stop = phrases(StopRun(11))()
    assertReads("ADD A TO B ROUNDED ON SIZE ERROR STOP RUN.", add("BR", stop))
    assertReads("ADD A GIVING C ON SIZE ERROR STOP RUN.", Compute(a, receivers("C"), stop, 11))
    assertReads(
      "SUBTRACT A FROM B SIZE ERROR STOP RUN.",
      Update(Operator.SUBTRACT, a, receivers("B"), stop, 11),
    )
    assertReads(
      "SUBTRACT A FROM 5 GIVING C SIZE ERROR STOP RUN.",
      Compute(minus(number("5"), a), receivers("C"), stop, 11),
    )

  @Test def aPhraseGoesOnToThePeriod(): Unit =
    assertReads(
      "ADD A TO B ON SIZE ERROR DISPLAY 'E' MOVE A TO C STOP RUN. DISPLAY 'Z'.",
      add("B", phrases(show("E"), Move(a, Seq(c).asJava, 11), StopRun(11))()),
      show("Z"),
    )

  @Test def endWords(): Unit =
    assertReads("ADD A TO B END-ADD DISPLAY 'Z'.", add("B", NONE), show("Z"))
    assertReads("ADD A TO B ON SIZE ERROR DISPLAY 'E' END-ADD DISPLAY 'Z'.", add("B", phrases(show("E"))()), show("Z"))
    assertReads("SUBTRACT A FROM B END-SUBTRACT.", Update(Operator.SUBTRACT, a, receivers("B"), NONE, 11))
    assertReads("SUBTRACT A FROM B GIVING C END-SUBTRACT.", Compute(minus(b, a), receivers("C"), NONE, 11))
    assertReads("MULTIPLY A BY B END-MULTIPLY.", Update(Operator.MULTIPLY, a, receivers("B"), NONE, 11))
    assertReads("DIVIDE A INTO B END-DIVIDE.", Update(Operator.DIVIDE, a, receivers("B"), NONE, 11))
    val remainder = DivideWithRemainder(a, b, receivers("C").get(0), d, phrases(show("E"))(), 11)
    assertReads("DIVIDE A BY B GIVING C REMAINDER D SIZE ERROR DISPLAY 'E' END-DIVIDE.", remainder)

  @Test def theInnermostStatementTakesWhatItCan(): Unit =
    val inner = add("C", NONE)
    assertReads("ADD A TO B ON SIZE ERROR ADD A TO C END-ADD.", add("B", phrases(inner)()))
    assertReads("ADD A TO B ON SIZE ERROR ADD A TO C END-ADD END-ADD.", add("B", phrases(inner)()))
    assertReads(
      "ADD A TO B ON SIZE ERROR ADD A TO C NOT ON SIZE ERROR DISPLAY 'N'.",
      add("B", phrases(add("C", phrases()(show("N"))))()),
    )
    assertReads(
      "ADD A TO B ON SIZE ERROR ADD A TO C END-ADD NOT ON SIZE ERROR DISPLAY 'N'.",
      add("B", phrases(inner)(show("N"))),
    )

  @Test def otherwiseAnOuterStatementTakesIt(): Unit =
    // Another statement in between ends the inner ADD.
    assertReads(
      "ADD A TO B ON SIZE ERROR ADD A TO C DISPLAY 'K' NOT ON SIZE ERROR DISPLAY 'N'.",
      add("B", phrases(add("C", NONE), show("K"))(show("N"))),
    )
    // END-ADD does not fit SUBTRACT.
    assertReads(
      "ADD A TO B ON SIZE ERROR SUBTRACT A FROM C END-ADD DISPLAY 'Z'.",
      add("B", phrases(Update(Operator.SUBTRACT, a, receivers("C"), NONE, 11))()),
      show("Z"),
    )
    // The inner ADD has its NOT phrase already.
    assertReads(
      "ADD A TO B ON SIZE ERROR ADD A TO C NOT SIZE ERROR DISPLAY 'I' NOT SIZE ERROR DISPLAY 'O'.",
      add("B", phrases(add("C", phrases()(show("I"))))(show("O"))),
    )

  @Test def wordsOfAPhraseOnSeveralLines(): Unit =
    assertAccepted(
      source("ADD A TO B NOT", "ON", "SIZE", "ERROR", "DISPLAY 'N'."),
      add("B", phrases()(show("N", 15))),
    )

  @Test def sizeErrorFormsGnuCobolRefuses(): Unit =
    val alone = "SIZE ERROR phrase without an arithmetic statement"
    assertNot("DISPLAY 'X' ON SIZE ERROR DISPLAY 'E'.", alone)
    assertNot("MOVE A TO B SIZE ERROR DISPLAY 'E'.", alone)
    assertNot("ADD A TO B. NOT ON SIZE ERROR DISPLAY 'E'.", alone)
    assertNot("ADD A TO B ON SIZE ERROR DISPLAY 'E' ON SIZE ERROR DISPLAY 'E'.", alone)
    assertNot("ADD A TO B ON SIZE DISPLAY 'E'.", "unknown word ON")
    assertNot("ADD A TO B END-ADD END-ADD.", "END-ADD")
    assertNot("ADD A TO B END-SUBTRACT.", "END-SUBTRACT")
    val nothing = "where a statement is expected"
    assertNot("ADD A TO B ON SIZE ERROR.", s"SIZE ERROR phrase with period $nothing")
    assertNot("ADD A TO B ON SIZE ERROR END-ADD.", s"SIZE ERROR phrase with END-ADD $nothing")
    assertNot("ADD A TO B ON SIZE ERROR NOT ON SIZE ERROR STOP RUN.", s"SIZE ERROR phrase with NOT $nothing")

  @Test def statementsInAPhraseOutsideTheSubset(): Unit =
    // Accepted since M4: corpus/m4/accepted/continue.cbl and corpus/m4/accepted/if-in-size-error.cbl.
    assertReads("ADD A TO B ON SIZE ERROR CONTINUE.", add("B", phrases(Continue(11))()))
    val same = Choice(
      Seq(Branch(Relation(a, RelationalOperator.EQUAL, b), Seq[Statement](StopRun(11)).asJava)).asJava,
      java.util.List.of(),
      11,
    )
    assertReads("ADD A TO B ON SIZE ERROR DISPLAY 'E' IF A = B STOP RUN.", add("B", phrases(show("E"), same)()))
    assertNot("ADD A TO B ON SIZE ERROR PERFORM P END-ADD.", "undefined paragraph P")
    assertNot("ADD A TO B ON SIZE ERROR ANYTHING.", "unknown word ANYTHING")

  @Test def deepNesting(): Unit =
    def nested(depth: Int) = source((Seq.fill(depth)("ADD A TO B ON SIZE ERROR") :+ "STOP RUN.")*)
    assertEquals(1, Frontend.compile(nested(100)).statements.size)
    assertRejected(nested(101), "SIZE ERROR phrases nested more than 100 deep", 111)
