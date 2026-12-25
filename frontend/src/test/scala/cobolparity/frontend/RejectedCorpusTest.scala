package cobolparity.frontend

import org.junit.jupiter.api.Assertions.{assertEquals, assertThrows}
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.{DynamicTest, Test, TestFactory}

import java.nio.file.Files
import scala.jdk.CollectionConverters.*

/** Each program in a `rejected` corpus folder is valid COBOL outside the subset, rejected exactly as listed. */
class RejectedCorpusTest:

  private val expected: Map[String, UnsupportedFeature] = Map(
    "m0/rejected/debugging-line.cbl" -> UnsupportedFeature("debugging line (D in column 7)", 6),
    "m0/rejected/display-figurative-constant.cbl" -> UnsupportedFeature("figurative constant SPACE in DISPLAY", 6),
    "m0/rejected/display-upon.cbl" -> UnsupportedFeature("DISPLAY UPON", 6),
    "m0/rejected/hexadecimal-literal.cbl" -> UnsupportedFeature("hexadecimal literal (X\"...\")", 5),
    "m1/rejected/alphabetic-picture.cbl" -> UnsupportedFeature("alphabetic picture A(3)", 6),
    "m1/rejected/duplicate-name.cbl" -> UnsupportedFeature("second item named B", 8),
    "m1/rejected/edited-picture.cbl" -> UnsupportedFeature("edited picture Z(3)9.99", 6),
    "m1/rejected/filler.cbl" -> UnsupportedFeature("FILLER at level 01", 6),
    "m1/rejected/justified.cbl" -> UnsupportedFeature("JUSTIFIED clause", 6),
    "m1/rejected/local-storage.cbl" -> UnsupportedFeature("LOCAL-STORAGE SECTION", 7),
    "m1/rejected/mixed-picture.cbl" -> UnsupportedFeature("picture X(3)9, which mixes X and 9", 6),
    "m1/rejected/move-all-literal.cbl" -> UnsupportedFeature("ALL literal in MOVE", 8),
    "m1/rejected/move-comma.cbl" -> UnsupportedFeature("separator comma", 9),
    "m1/rejected/move-function.cbl" -> UnsupportedFeature("FUNCTION as sender of MOVE", 8),
    "m1/rejected/move-length-of.cbl" -> UnsupportedFeature("LENGTH as sender of MOVE", 8),
    "m1/rejected/move-quote.cbl" -> UnsupportedFeature("figurative constant QUOTE in MOVE", 8),
    "m1/rejected/move-to-return-code.cbl" -> UnsupportedFeature("RETURN-CODE as receiver of MOVE", 8),
    "m1/rejected/occurs.cbl" -> UnsupportedFeature("OCCURS at level 01", 7),
    "m1/rejected/scaled-picture.cbl" -> UnsupportedFeature("scaled picture 9(3)PP (symbol P)", 6),
    "m1/rejected/separator-comma.cbl" -> UnsupportedFeature("separator comma", 6),
    "m1/rejected/sign-clause.cbl" -> UnsupportedFeature("SIGN clause", 6),
    "m1/rejected/unnamed-item.cbl" -> UnsupportedFeature("item without a name", 6),
    "m1/rejected/usage-comp.cbl" -> UnsupportedFeature("USAGE COMP", 6),
    "m1/rejected/usage-without-the-word.cbl" -> UnsupportedFeature("USAGE PACKED-DECIMAL", 6),
    "m1/rejected/value-all.cbl" -> UnsupportedFeature("ALL literal in VALUE", 6),
    "m1/rejected/value-overrun.cbl" ->
      UnsupportedFeature("VALUE of one repeated character that is longer than item A", 8),
    "m1/rejected/value-quote.cbl" -> UnsupportedFeature("figurative constant QUOTE in VALUE", 6),
    "m3/rejected/add-zero-constant.cbl" -> UnsupportedFeature("figurative constant ZERO in ADD", 9),
    "m3/rejected/compute-equal.cbl" -> UnsupportedFeature("COMPUTE with EQUAL where = is expected", 8),
    "m3/rejected/compute-exponentiation.cbl" -> UnsupportedFeature("exponentiation (**)", 8),
    "m3/rejected/compute-function.cbl" -> UnsupportedFeature("FUNCTION as operand of COMPUTE", 8),
    "m3/rejected/compute-hyphen-behind-name.cbl" -> UnsupportedFeature("word ending in a hyphen (A-)", 9),
    "m3/rejected/constants-too-long.cbl" ->
      UnsupportedFeature("operation on two literals that takes more than 18 digits", 10),
    "m3/rejected/constants-too-long-divided.cbl" ->
      UnsupportedFeature("operation on two literals that takes more than 18 digits", 11),
    "m3/rejected/constants-too-long-subtracted.cbl" ->
      UnsupportedFeature("operation on two literals that takes more than 18 digits", 10),
    "m3/rejected/rounded-mode.cbl" -> UnsupportedFeature("ROUNDED MODE", 9),
    "m3/rejected/unreadable-number.cbl" ->
      UnsupportedFeature("calculation with item A of 20 or more digits, which can hold text", 13),
    "m3/rejected/unreadable-number-moved.cbl" ->
      UnsupportedFeature("calculation with item C of 20 or more digits, which can hold text", 14),
    "m4/rejected/class-in-parentheses.cbl" -> UnsupportedFeature("class condition for an item in parentheses", 8),
    "m4/rejected/class-of-literal.cbl" -> UnsupportedFeature("class condition for a literal", 8),
    "m4/rejected/compare-all-literal.cbl" -> UnsupportedFeature("ALL literal in a condition", 8),
    "m4/rejected/compare-constants.cbl" -> UnsupportedFeature("comparison of two literals", 8),
    "m4/rejected/compare-expression-with-text.cbl" ->
      UnsupportedFeature("alphanumeric item X compared with an expression", 9),
    "m4/rejected/compare-function.cbl" -> UnsupportedFeature("FUNCTION in a condition", 8),
    "m4/rejected/compare-high-value.cbl" ->
      UnsupportedFeature("figurative constant HIGH-VALUES in a condition", 8),
    "m4/rejected/compare-literals.cbl" -> UnsupportedFeature("comparison of two literals", 8),
    "m4/rejected/compare-smallest-long.cbl" -> UnsupportedFeature("item compared with -9223372036854775808", 11),
    "m4/rejected/condition-name-or.cbl" -> UnsupportedFeature("OR behind the values of condition name N", 8),
    "m4/rejected/condition-name-twice.cbl" -> UnsupportedFeature("second condition name named N", 8),
    "m4/rejected/condition-operator-not.cbl" -> UnsupportedFeature("condition where a value is expected", 11),
    "m4/rejected/evaluate-literals.cbl" -> UnsupportedFeature("comparison of two literals", 8),
    "m4/rejected/greater-than-without-space.cbl" ->
      UnsupportedFeature("GREATER THAN without a space behind it", 8),
    "m4/rejected/if-without-statements.cbl" ->
      UnsupportedFeature("IF with ELSE where a statement is expected", 9),
    "m4/rejected/next-sentence.cbl" -> UnsupportedFeature("NEXT SENTENCE", 9),
    "m4/rejected/not-greater-or-equals-sign.cbl" -> UnsupportedFeature("NOT GREATER OR =", 8),
    "m4/rejected/set-item.cbl" -> UnsupportedFeature("SET of item A", 8),
    "m4/rejected/sign-of-literal.cbl" -> UnsupportedFeature("sign condition for a literal", 8),
    "m4/rejected/unreadable-number-compared.cbl" ->
      UnsupportedFeature("comparison with item A of 20 or more digits, which can hold text", 12),
    "m4/rejected/when-part-of-condition.cbl" -> UnsupportedFeature("condition that is not complete", 8),
    "m4/rejected/when-range-of-conditions.cbl" -> UnsupportedFeature("range of conditions", 9),
    "m4/rejected/when-without-statements.cbl" ->
      UnsupportedFeature("WHEN with END-EVALUATE where a statement is expected", 11),
    "m4/rejected/zero-in-front-of-and.cbl" -> UnsupportedFeature("test for ZERO in front of AND or OR", 9),
    "m5/rejected/alter.cbl" -> UnsupportedFeature("ALTER statement", 5),
    "m5/rejected/data-name-include.cbl" -> UnsupportedFeature("reserved word INCLUDE as data name", 8),
    "m5/rejected/data-name-process.cbl" -> UnsupportedFeature("reserved word PROCESS as data name", 8),
    "m5/rejected/declaratives.cbl" -> UnsupportedFeature("DECLARATIVES", 5),
    "m5/rejected/exit-perform-outside.cbl" ->
      UnsupportedFeature("EXIT PERFORM outside of an inline PERFORM", 10),
    "m5/rejected/exit-program.cbl" -> UnsupportedFeature("EXIT PROGRAM", 6),
    "m5/rejected/go-to-without-paragraph.cbl" -> UnsupportedFeature("GO TO without a paragraph", 8),
    "m5/rejected/goback.cbl" -> UnsupportedFeature("GOBACK statement", 6),
    "m5/rejected/paragraph-name-include.cbl" -> UnsupportedFeature("unknown word INCLUDE", 8),
    "m5/rejected/paragraph-name-process.cbl" -> UnsupportedFeature("reserved word PROCESS as paragraph name", 9),
    "m5/rejected/paragraph-reserved-word.cbl" -> UnsupportedFeature("reserved word BOX as paragraph name", 6),
    "m5/rejected/perform-after-four.cbl" ->
      UnsupportedFeature("PERFORM VARYING with more than 3 AFTER phrases", 16),
    "m5/rejected/perform-by-long.cbl" ->
      UnsupportedFeature("PERFORM VARYING with a step whose digits are above 2147483647", 9),
    "m5/rejected/perform-by-zero.cbl" -> UnsupportedFeature("PERFORM VARYING with BY 0", 8),
    "m5/rejected/perform-empty.cbl" ->
      UnsupportedFeature("inline PERFORM with END-PERFORM where a statement is expected", 6),
    "m5/rejected/perform-forever.cbl" -> UnsupportedFeature("PERFORM FOREVER", 5),
    "m5/rejected/perform-times-decimals.cbl" ->
      UnsupportedFeature("item N with decimal places as the count of PERFORM ... TIMES", 8),
    "m5/rejected/perform-undefined.cbl" -> UnsupportedFeature("undefined paragraph P-2", 5),
    "m5/rejected/perform-until-exit.cbl" -> UnsupportedFeature("PERFORM UNTIL EXIT", 5),
    "m5/rejected/perform-with-period.cbl" ->
      UnsupportedFeature("inline PERFORM with period where END-PERFORM is expected", 6),
    "m5/rejected/perform-without-by.cbl" -> UnsupportedFeature("PERFORM VARYING without BY", 8),
    "m5/rejected/procedure-name-mixed.cbl" ->
      UnsupportedFeature("paragraph 7 OF S-1, where only one of the names is a number", 6),
    "m5/rejected/program-name-process.cbl" -> UnsupportedFeature("reserved word PROCESS as program name", 3),
    "m5/rejected/segment-number.cbl" -> UnsupportedFeature("segment number of a section", 5),
    "m6/rejected/blank-when-zero.cbl" -> UnsupportedFeature("BLANK clause", 6),
    "m6/rejected/compare-part-of-unknown-length.cbl" ->
      UnsupportedFeature("numeric literal compared with a part of X whose length is an item", 12),
    "m6/rejected/compare-part-with-longer-text.cbl" ->
      UnsupportedFeature(
        "alphanumeric literal longer than the rest of B OF A compared for equality with a part whose length is an item",
        17,
      ),
    "m6/rejected/duplicate-name-through-filler.cbl" -> UnsupportedFeature("second item named A", 11),
    "m6/rejected/external.cbl" -> UnsupportedFeature("EXTERNAL clause", 6),
    "m6/rejected/filler-condition-name.cbl" -> UnsupportedFeature("condition name F for a FILLER item", 8),
    "m6/rejected/global.cbl" -> UnsupportedFeature("GLOBAL clause", 6),
    "m6/rejected/group-value-numeric.cbl" -> UnsupportedFeature("numeric VALUE for group item G", 6),
    "m6/rejected/group-value-too-long.cbl" -> UnsupportedFeature("VALUE longer than group item G", 6),
    "m6/rejected/indexed-by.cbl" -> UnsupportedFeature("INDEXED BY", 7),
    "m6/rejected/initialize-replacing.cbl" -> UnsupportedFeature("INITIALIZE ... REPLACING", 10),
    "m6/rejected/level-66-renames.cbl" -> UnsupportedFeature("level 66 (RENAMES)", 9),
    "m6/rejected/level-78-constant.cbl" -> UnsupportedFeature("level 78 (named constant)", 6),
    "m6/rejected/move-corresponding.cbl" -> UnsupportedFeature("MOVE CORRESPONDING", 11),
    "m6/rejected/move-overlap-number.cbl" ->
      UnsupportedFeature("MOVE between N OF S and R, which share bytes, one of them a number", 12),
    "m6/rejected/occurs-depending-on.cbl" -> UnsupportedFeature("OCCURS ... TO (table of variable size)", 8),
    "m6/rejected/occurs-key.cbl" -> UnsupportedFeature("KEY phrase of OCCURS", 7),
    "m6/rejected/occurs-level-77.cbl" -> UnsupportedFeature("OCCURS at level 77", 6),
    "m6/rejected/occurs-zero.cbl" -> UnsupportedFeature("OCCURS 0", 8),
    "m6/rejected/redefines-after-clause.cbl" ->
      UnsupportedFeature("REDEFINES clause that does not follow the name", 8),
    "m6/rejected/redefines-of-table.cbl" -> UnsupportedFeature("REDEFINES of T, which has OCCURS", 8),
    "m6/rejected/subscript-after-space.cbl" -> UnsupportedFeature("parenthesis", 11),
    "m6/rejected/subscript-arithmetic.cbl" -> UnsupportedFeature("I behind + in subscript of T", 11),
    "m6/rejected/synchronized.cbl" -> UnsupportedFeature("SYNCHRONIZED clause", 7),
    "m6/rejected/value-inside-group-value.cbl" ->
      UnsupportedFeature("VALUE inside group item G, which has a VALUE", 7),
  )

  @Test def everyRejectedProgramHasAnExpectation(): Unit =
    assertEquals(expected.keySet, Corpus.programs("rejected").map(Corpus.name).toSet)

  @TestFactory def rejectedPrograms(): java.util.List[DynamicTest] =
    Corpus.programs("rejected").map { path =>
      dynamicTest(Corpus.name(path), () => {
        val source = Files.readAllBytes(path)
        val e = assertThrows(
          classOf[UnsupportedFeatureException],
          () => { Frontend.compile(source); () },
        )
        assertEquals(expected(Corpus.name(path)), e.diagnostic)
      })
    }.asJava
