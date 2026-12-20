package cobolparity.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Condition;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Exit;
import cobolparity.ir.GoTo;
import cobolparity.ir.GoToDepending;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Level;
import cobolparity.ir.Loop;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Once;
import cobolparity.ir.Operand;
import cobolparity.ir.Operator;
import cobolparity.ir.Perform;
import cobolparity.ir.Procedure;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.Relation;
import cobolparity.ir.RelationalOperator;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import cobolparity.ir.Until;
import cobolparity.ir.Update;
import cobolparity.ir.Varying;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The order in which statements run. docs/semantics-notes.md records what GnuCOBOL does in each case.
 *
 * <p>The programs have the items I, J and K, PIC 9, and M, PIC S9, which start as zero. Each test writes its paragraphs
 * and sections in source order and names them by their position.
 */
class ControlFlowTest {
    private static final int LINE = 5;

    private static Procedure paragraph(Statement... statements) {
        return new Procedure("P", false, List.of(statements), LINE);
    }

    private static Procedure section(Statement... statements) {
        return new Procedure("S", true, List.of(statements), LINE);
    }

    private static Statement show(String text) {
        return new Display(List.of(new AlphanumericLiteral(text)), false, LINE);
    }

    private static Statement showItems(String... names) {
        List<Operand> items = Stream.of(names).<Operand>map(DataReference::new).toList();
        return new Display(items, false, LINE);
    }

    private static NumericLiteral number(int value) {
        NumericLiteral.Sign sign = value < 0 ? NumericLiteral.Sign.MINUS : NumericLiteral.Sign.NONE;
        return new NumericLiteral(sign, String.valueOf(Math.abs(value)), 0);
    }

    private static Move move(int value, String item) {
        return new Move(number(value), List.of(new DataReference(item)), LINE);
    }

    private static Update add(int value, String item) {
        return new Update(Operator.ADD, number(value), List.of(new Receiver(new DataReference(item), false)),
                SizeErrorPhrases.NONE, LINE);
    }

    private static Condition is(String item, RelationalOperator operator, int value) {
        return new Relation(new DataReference(item), operator, number(value));
    }

    private static Condition equal(String item, int value) {
        return is(item, RelationalOperator.EQUAL, value);
    }

    private static Statement when(Condition condition, Statement... statements) {
        return new Choice(List.of(new Branch(condition, List.of(statements))), List.of(), LINE);
    }

    private static Statement perform(int target) {
        return perform(target, target, Once.ONCE);
    }

    private static Statement perform(int first, int last, Loop loop) {
        return new Perform(new ProcedureReference(first), new ProcedureReference(last), loop, LINE);
    }

    private static Statement inline(Loop loop, Statement... statements) {
        return new InlinePerform(List.of(statements), loop, LINE);
    }

    private static Statement goTo(int target) {
        return new GoTo(new ProcedureReference(target), LINE);
    }

    private static Statement exit(Exit.Part part) {
        return new Exit(part, LINE);
    }

    /** From {@code start} in steps of one. */
    private static Level level(String item, int start, int last) {
        return new Level(move(start, item), add(1, item), is(item, RelationalOperator.GREATER, last));
    }

    private static Program program(List<Statement> statements, Procedure... procedures) {
        List<DataItem> items = Stream.of("I", "J", "K", "M")
                .map(name -> new DataItem(name, new NumericType(1, 0, name.equals("M")), Optional.empty(), 1))
                .toList();
        return new Program("TEST", items, statements, List.of(procedures));
    }

    private static void assertOutput(String expected, List<Statement> statements, Procedure... procedures)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertEquals(0, Interpreter.run(program(statements, procedures), out, 10_000));
        assertEquals(expected, out.toString(StandardCharsets.US_ASCII));
    }

    @Test
    void aParagraphFallsThroughIntoTheNextOne() throws IOException {
        assertOutput("012", List.of(show("0")), paragraph(show("1")), section(), paragraph(show("2")));
    }

    @Test
    void performComesBackAtTheEndOfItsRange() throws IOException {
        assertOutput("b.", List.of(perform(1), show("."), new StopRun(LINE)), paragraph(show("a")),
                paragraph(show("b")), paragraph(show("c")));
        assertOutput("bc.", List.of(perform(1, 2, Once.ONCE), show("."), new StopRun(LINE)), paragraph(show("a")),
                paragraph(show("b")), paragraph(show("c")));
    }

    @Test
    void aSectionEndsBehindItsLastParagraph() throws IOException {
        assertOutput("sab.", List.of(perform(0), show("."), new StopRun(LINE)),
                section(show("s")), paragraph(show("a")), paragraph(show("b")), section(show("t")));
    }

    @Test
    void aRangeThatEndsInFrontOfItsStartRunsOn() throws IOException {
        assertOutput("bca.", List.of(perform(1, 0, Once.ONCE), show("."), new StopRun(LINE)),
                paragraph(show("a")), paragraph(show("b")), paragraph(show("c"), goTo(0)));
    }

    @Test
    void onlyTheNewestPerformReturns() throws IOException {
        // The inner PERFORM ends behind paragraph 1. On the way it passes the end of paragraph 0, for which the older
        // one waits.
        assertOutput("[ab]a.", List.of(perform(0), show("."), new StopRun(LINE)),
                paragraph(
                        when(equal("I", 0), add(1, "I"), show("["), perform(0, 1, Once.ONCE), show("]")),
                        show("a")),
                paragraph(show("b")));
        // Both wait for the same end. Each time the run gets there, one of them returns.
        assertOutput("[a]a.", List.of(perform(0), show("."), new StopRun(LINE)),
                paragraph(when(equal("I", 0), add(1, "I"), show("["), perform(0), show("]")), show("a")));
    }

    @Test
    void goToLeavesThePerformOpen() throws IOException {
        // The run gets to the end of paragraph 0 much later, and returns even then.
        assertOutput("a1b0.", List.of(perform(0), show("."), new StopRun(LINE)),
                paragraph(when(equal("I", 0), add(1, "I"), show("a1"), goTo(1)), show("0")),
                paragraph(show("b"), goTo(0)));
    }

    @Test
    void aParagraphCanPerformItself() throws IOException {
        assertOutput("1233210", List.of(perform(0), new StopRun(LINE)),
                paragraph(add(1, "I"), when(is("I", RelationalOperator.LESS, 4), showItems("I"), perform(0)),
                        add(-1, "I"), showItems("I")));
    }

    @Test
    void openPerformsDoNotMatterAtTheEndOfTheProgram() throws IOException {
        assertOutput("ab", List.of(perform(0)), paragraph(show("a"), goTo(1)), paragraph(show("b")));
    }

    @Test
    void timesReadsItsCountOnce() throws IOException {
        Times times = new Times(new DataReference("I"));
        assertOutput("xxx9", List.of(move(3, "I"), inline(times, show("x"), move(9, "I")), showItems("I")));
        assertOutput("", List.of(inline(times, show("x"))));
        assertOutput("", List.of(move(-2, "M"), inline(new Times(new DataReference("M")), show("x"))));
        assertOutput("xx", List.of(inline(new Times(number(2)), show("x"))));
    }

    @Test
    void aParagraphThatPerformsItselfSharesTheCounterOfItsLoop() throws IOException {
        // The inner run uses up the passes of the outer one.
        assertOutput("122.", List.of(perform(0), show("."), new StopRun(LINE)),
                paragraph(add(1, "I"), inline(new Times(number(2)), showItems("I"),
                        when(is("I", RelationalOperator.LESS, 2), perform(0)))));
    }

    @Test
    void untilTestsBeforeOrAfterEachPass() throws IOException {
        assertOutput("", List.of(inline(new Until(false, equal("I", 0)), show("x"), add(1, "I"))));
        assertOutput("x", List.of(inline(new Until(true, equal("I", 1)), show("x"), add(1, "I"))));
        assertOutput("bb", List.of(perform(0, 0, new Until(false, equal("I", 2))), new StopRun(LINE)),
                paragraph(show("b"), add(1, "I")));
    }

    @Test
    void varyingStepsBehindEachPass() throws IOException {
        Level level = level("I", 1, 3);
        assertOutput("123.4", List.of(
                inline(new Varying(false, List.of(level)), showItems("I")), show("."), showItems("I")));
        // The item keeps the value that ended the loop.
        assertOutput("1234.4", List.of(
                inline(new Varying(true, List.of(level)), showItems("I")), show("."), showItems("I")));
    }

    @Test
    void anInnerItemStartsAgainBeforeTheOuterConditionIsTested() throws IOException {
        List<Level> levels = List.of(level("I", 1, 2), level("J", 1, 2), level("K", 1, 2));
        Statement[] pass = {showItems("I", "J", "K"), show(" ")};
        assertOutput("111 112 121 122 211 212 221 222 .311", List.of(
                inline(new Varying(false, levels), pass), show("."), showItems("I", "J", "K")));
        List<Level> two = List.of(
                new Level(move(1, "I"), add(1, "I"), equal("I", 2)),
                new Level(move(1, "J"), add(1, "J"), equal("J", 2)));
        assertOutput("11 12 21 22 .22", List.of(
                inline(new Varying(true, two), showItems("I", "J"), show(" ")), show("."), showItems("I", "J")));
    }

    @Test
    void goToDependingPicksATargetOrGoesOn() throws IOException {
        Statement jump = new GoToDepending(
                List.of(new ProcedureReference(1), new ProcedureReference(0)), new DataReference("I"), LINE);
        Procedure[] targets = {paragraph(show("a")), paragraph(show("b"))};
        String[] expected = {".ab", "b", "ab", ".ab"};
        for (int i = 0; i < expected.length; i++) {
            assertOutput(expected[i], List.of(move(i, "I"), jump, show(".")), targets);
        }
        Statement signed = new GoToDepending(List.of(new ProcedureReference(0)), new DataReference("M"), LINE);
        assertOutput(".a", List.of(move(-1, "M"), signed, show(".")), paragraph(show("a")));
    }

    @Test
    void theNextBranchesAreTriedBehindOneThatGoesOn() throws IOException {
        Statement choice = new Choice(
                List.of(
                        new Branch(equal("I", 1), List.of(show("1"), move(2, "I")), true),
                        new Branch(equal("I", 2), List.of(show("2"))),
                        new Branch(equal("I", 3), List.of(show("3")), true),
                        new Branch(equal("I", 2), List.of(show("-")))),
                List.of(show("other")),
                LINE);
        assertOutput("12.", List.of(move(1, "I"), choice, show(".")));
        assertOutput("2.", List.of(move(2, "I"), choice, show(".")));
        assertOutput("3other.", List.of(move(3, "I"), choice, show(".")));
        assertOutput("other.", List.of(move(4, "I"), choice, show(".")));
    }

    @Test
    void exitParagraphGoesToItsEnd() throws IOException {
        Statement exit = when(equal("I", 0), exit(Exit.Part.PARAGRAPH));
        assertOutput("0b", List.of(show("0"), exit, show("x")), paragraph(exit, show("a")), paragraph(show("b")));
        assertOutput(".", List.of(perform(0), show("."), new StopRun(LINE)), paragraph(exit, show("a")));
        // In a section in front of its first paragraph, that paragraph comes next.
        assertOutput("sa.", List.of(perform(0), show("."), new StopRun(LINE)),
                section(show("s"), exit, show("x")), paragraph(show("a")));
    }

    @Test
    void exitSectionPassesTheEndOfTheLastParagraph() throws IOException {
        Statement exit = exit(Exit.Part.SECTION);
        assertOutput("s.", List.of(perform(0), show("."), new StopRun(LINE)),
                section(show("s")), paragraph(exit, show("a")), paragraph(show("b")));
        // Nothing returns to the PERFORM of the paragraph, so the next section runs.
        assertOutput("at", List.of(perform(1), show("."), new StopRun(LINE)),
                section(show("s")), paragraph(show("a"), exit), section(show("t")));
        // The paragraphs in front of the first section are a section without a name.
        assertOutput("0t", List.of(show("0"), exit, show("x")), paragraph(show("a")), section(show("t")));
        assertOutput("0", List.of(show("0"), exit, show("x")), paragraph(show("a")));
    }

    @Test
    void exitPerformLeavesAllLevelsAndCycleGoesOnWithTheInnermost() throws IOException {
        Varying loop = new Varying(false, List.of(level("I", 1, 2), level("J", 1, 3)));
        assertOutput("11.12", List.of(
                inline(loop, when(equal("J", 2), exit(Exit.Part.PERFORM)), showItems("I", "J")),
                show("."), showItems("I", "J")));
        assertOutput("11 13 21 23 ", List.of(
                inline(loop, when(equal("J", 2), exit(Exit.Part.PERFORM_CYCLE)), showItems("I", "J"), show(" "))));
        // Both words mean the innermost PERFORM around them.
        Times twice = new Times(number(2));
        assertOutput("[a][a]", List.of(
                inline(twice, show("["), inline(twice, show("a"), exit(Exit.Part.PERFORM)), show("]"))));
        assertOutput("[aa][aa]", List.of(
                inline(twice, show("["), inline(twice, show("a"), exit(Exit.Part.PERFORM_CYCLE)), show("]"))));
        assertOutput("a.", List.of(inline(Once.ONCE, show("a"), exit(Exit.Part.PERFORM), show("x")), show(".")));
    }

    @Test
    void anEndlessLoopIsStopped() {
        Program program = program(List.of(), paragraph(goTo(0)));
        RunStoppedException e = assertThrows(
                RunStoppedException.class, () -> Interpreter.run(program, new ByteArrayOutputStream(), 500));
        assertEquals("stopped at line 5 after 500 steps, because the program may never end", e.getMessage());
    }

    /** Opens {@code depth} PERFORMs at once, and shows a point for each of them that returns. */
    private static Program nested(int depth) {
        DataItem count = new DataItem("N", new NumericType(3, 0, false), Optional.empty(), 1);
        Condition goesOn = is("N", RelationalOperator.LESS, depth);
        return new Program("TEST", List.of(count), List.of(perform(0), new StopRun(LINE)), List.of(
                paragraph(add(1, "N"), when(goesOn, new Perform(
                        new ProcedureReference(0), new ProcedureReference(0), Once.ONCE, 77)), show("."))));
    }

    @Test
    void upTo254PerformsCanBeOpen() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertEquals(0, Interpreter.run(nested(254), out));
        assertEquals(".".repeat(254), out.toString(StandardCharsets.US_ASCII));

        RunStoppedException e = assertThrows(
                RunStoppedException.class, () -> Interpreter.run(nested(255), new ByteArrayOutputStream()));
        assertEquals(
                "stopped at line 77, because 254 PERFORMs are open, the most that GnuCOBOL can hold", e.getMessage());
    }
}
