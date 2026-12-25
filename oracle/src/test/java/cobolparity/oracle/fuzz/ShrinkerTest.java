package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.oracle.fuzz.Finding.Kind;
import cobolparity.oracle.generator.Calculation;
import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.SourceConditionName.Range;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.When;
import cobolparity.oracle.generator.Statements;
import cobolparity.oracle.generator.Term;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** The shrinker with an invented error instead of GnuCOBOL: a property of the program that makes it fail. */
class ShrinkerTest {
    private static final Finding OUTPUT = new Finding(Kind.OUTPUT, "", "");

    /** Fails for programs with a property, if the front end accepts them. */
    private static class InventedError implements Judge {
        private final Predicate<SourceProgram> fails;
        private final List<SourceProgram> judged = new ArrayList<>();

        InventedError(Predicate<SourceProgram> fails) {
            this.fails = fails;
        }

        @Override
        public List<Optional<Finding>> judge(List<SourceProgram> programs) {
            judged.addAll(programs);
            return programs.stream().map(this::judge).toList();
        }

        Optional<Finding> judge(SourceProgram program) {
            try {
                Frontend.compile(program.source());
            } catch (UnsupportedFeatureException e) {
                return Optional.of(new Finding(Kind.REJECTED_BY_FRONT_END, e.diagnostic().construct(), ""));
            }
            return fails.test(program) ? Optional.of(OUTPUT) : Optional.empty();
        }
    }

    private static Shrinker.Shrunk shrink(Judge judge, SourceProgram program) {
        return Shrinker.shrink(judge, program, OUTPUT, text -> {});
    }

    private static String text(SourceProgram program) {
        return new String(program.source(), StandardCharsets.US_ASCII);
    }

    /** The first generated programs that fail. */
    private static List<SourceProgram> failing(Predicate<SourceProgram> fails, int count) {
        return LongStream.rangeClosed(1, 2000)
                .mapToObj(seed -> ProgramGenerator.generate(seed, 30))
                .filter(fails)
                .limit(count)
                .toList();
    }

    private static Optional<SourceItem> item(SourceProgram program, String name) {
        return program.items().stream().filter(item -> item.name().equals(name)).findFirst();
    }

    /** As if a MOVE of a negative literal to an item without a sign went wrong. */
    private static boolean movesNegativeToUnsigned(SourceProgram program) {
        return program.statements().stream().anyMatch(statement ->
                statement instanceof SourceStatement.Move move
                        && move.sender() instanceof Term.Number number
                        && number.written().startsWith("-")
                        && move.receivers().stream().anyMatch(name -> item(program, name)
                                .filter(item -> item.pictureClause()
                                        .filter(picture -> !picture.text() && !picture.signed())
                                        .isPresent())
                                .isPresent()));
    }

    private static boolean continuesALiteral(SourceProgram program) {
        return text(program).lines().anyMatch(line -> line.length() > 6 && line.charAt(6) == '-');
    }

    private static boolean hasDecimals(SourceProgram program) {
        return program.items().stream().anyMatch(item ->
                item.pictureClause().filter(picture -> picture.scale() > 2).isPresent() && item.value().isPresent());
    }

    @Test
    void onlyWhatTheErrorNeedsIsLeft() {
        for (SourceProgram program : failing(ShrinkerTest::movesNegativeToUnsigned, 10)) {
            String shrunk = text(shrink(new InventedError(ShrinkerTest::movesNegativeToUnsigned), program).program());
            // Which digit is left depends on the program.
            assertEquals(
                    """
                           IDENTIFICATION DIVISION.
                           PROGRAM-ID. SMALL.
                           DATA DIVISION.
                           WORKING-STORAGE SECTION.
                           01 A PIC 9.
                           PROCEDURE DIVISION.
                               MOVE -# TO A.
                    """,
                    shrunk.replaceAll("-[0-9]", "-#"));
        }
    }

    private static boolean anyStatement(SourceProgram program, Predicate<SourceStatement> test) {
        List<SourceStatement> found = new ArrayList<>();
        Statements.visit(program.allStatements(), statement -> {
            if (test.test(statement)) {
                found.add(statement);
            }
        });
        return !found.isEmpty();
    }

    /** As if a STOP RUN in a phrase inside a phrase went wrong. */
    private static boolean stopsTwoPhrasesDeep(SourceProgram program) {
        return anyStatement(program, outer -> outer instanceof Arithmetic a && a.phrases().stream()
                .flatMap(phrase -> phrase.statements().stream())
                .anyMatch(inner -> inner instanceof Arithmetic b && b.phrases().stream()
                        .flatMap(phrase -> phrase.statements().stream())
                        .anyMatch(SourceStatement.Stop.class::isInstance)));
    }

    /** As if a division were rounded in a wrong way, wherever it stands. */
    private static boolean roundsADivision(SourceProgram program) {
        return anyStatement(program, statement -> statement instanceof Arithmetic a
                && a.receivers().stream().anyMatch(SourceStatement.Receiver::rounded)
                && a.calculation() instanceof Calculation.Computed computed
                && divides(computed.formula()));
    }

    private static boolean divides(Formula formula) {
        return formula instanceof Formula.Operation operation && operation.operator() == '/'
                || formula.parts().stream().anyMatch(ShrinkerTest::divides);
    }

    /** The statements of the shrunk program, without line breaks and with every digit as #. */
    private static List<String> shrunkStatements(Predicate<SourceProgram> error) {
        List<String> results = new ArrayList<>();
        for (SourceProgram program : failing(error, 10)) {
            SourceProgram shrunk = shrink(new InventedError(error), program).program();
            String source = text(shrunk);
            assertEquals(1, shrunk.items().size(), source);
            results.add(source.substring(source.indexOf("PROCEDURE DIVISION.") + 19)
                    .strip().replaceAll("\\s+", " ").replaceAll("[0-9]", "#"));
        }
        assertEquals(10, results.size());
        return results;
    }

    @Test
    void phrasesAreTakenApart() {
        for (String shrunk : shrunkStatements(ShrinkerTest::stopsTwoPhrasesDeep)) {
            String verb = "((ADD [#A] (TO|GIVING)|SUBTRACT [#A] FROM|MULTIPLY [#A] BY|DIVIDE [#A] INTO) A"
                    + "|COMPUTE A = [#A])";
            String phrase = " (NOT )?ON SIZE ERROR ";
            assertTrue(shrunk.matches(verb + phrase + verb + phrase + "STOP RUN\\."), shrunk);
        }
    }

    @Test
    void formulasGetShorter() {
        for (String shrunk : shrunkStatements(ShrinkerTest::roundsADivision)) {
            assertTrue(shrunk.matches("COMPUTE A ROUNDED = [#A] / [#A]\\."), shrunk);
        }
    }

    private static boolean isRange(Selection selection) {
        return selection instanceof Selection.Values values && values.high().isPresent();
    }

    private static boolean isItem(Selection selection) {
        return selection instanceof Selection.Values values
                && values.low() instanceof Formula.Value(Term term)
                && term instanceof Term.Item;
    }

    /** As if a range behind WHEN went wrong for an item, but only in a branch of another statement. */
    private static boolean comparesARangeInABranch(SourceProgram program) {
        return anyStatement(program, outer -> (outer instanceof If || outer instanceof Evaluate)
                && outer.bodies().stream().flatMap(List::stream).anyMatch(inner -> inner instanceof Evaluate evaluate
                        && evaluate.subjects().stream().allMatch(ShrinkerTest::isItem)
                        && evaluate.whens().stream().flatMap(when -> when.alternatives().stream())
                                .anyMatch(objects -> objects.stream().anyMatch(ShrinkerTest::isRange))));
    }

    @Test
    void generatedBranchesAreTakenApart() {
        // Which condition is left depends on the program. Two numbers alone cannot be compared.
        String outer = "(IF(( \\S+){2,3}| # = # / #)( CONTINUE ELSE)?|EVALUATE \\S+( [<=>]+ A)? WHEN ANY)";
        for (String shrunk : shrunkStatements(ShrinkerTest::comparesARangeInABranch)) {
            assertTrue(shrunk.matches(outer + " EVALUATE A WHEN (\\S+|\" \") THRU (\\S+|\" \") CONTINUE\\."), shrunk);
        }
    }

    private static boolean hasShortPartBehindNot(SourceCondition condition) {
        return condition instanceof SourceCondition.Joined joined
                        && joined.operator().equals("OR")
                        && joined.left() instanceof SourceCondition.Negated
                        && joined.right() instanceof SourceCondition.Relation right && right.left().isEmpty()
                || condition.parts().stream().anyMatch(ShrinkerTest::hasShortPartBehindNot);
    }

    /** As if {@code NOT A = 1 OR 2} went wrong. */
    private static boolean leavesOutASubject(SourceProgram program) {
        return anyStatement(program, statement ->
                statement instanceof If choice && hasShortPartBehindNot(choice.condition()));
    }

    @Test
    void generatedConditionsGetShorter() {
        for (String shrunk : shrunkStatements(ShrinkerTest::leavesOutASubject)) {
            assertTrue(shrunk.matches("IF NOT A [=<>] # OR (<> )?(#|ZERO|A) CONTINUE\\."), shrunk);
        }
    }

    private static Formula item(String name) {
        return new Formula.Value(new Term.Item(name));
    }

    private static Formula number(String written) {
        return new Formula.Value(new Term.Number(written));
    }

    private static Selection value(Formula formula) {
        return new Selection.Values(false, formula, Optional.empty(), "THRU");
    }

    private static SourceCondition relation(String left, String operator, Formula right) {
        return new SourceCondition.Relation(Optional.of(item(left)), operator, right);
    }

    private static SourceStatement display(String text) {
        return new SourceStatement.Display(List.of(new Term.Text(text, '"')), "", true, List.of());
    }

    private static SourceStatement choice(
            SourceCondition condition, List<SourceStatement> statements, SourceStatement... otherwise) {
        return new If(condition, true, statements, List.of(otherwise), true, false, List.of());
    }

    /** An IF and an EVALUATE inside each other, with conditions of several parts and a condition name. */
    private static SourceProgram decisions() {
        SourceConditionName name = new SourceConditionName(
                "SMALL-COUNT",
                List.of(
                        new Range(new Term.Number("1"), Optional.of(new Term.Number("4"))),
                        new Range(new Term.Number("9"), Optional.empty())),
                Optional.of(new Term.Number("7")),
                new SourceConditionName.Wording("VALUES ARE", "THROUGH", "WHEN SET TO FALSE IS"),
                List.of());
        SourceItem count = new SourceItem("01", "ITEM-COUNT", new Picture(false, 3, 0, false, false,
                Picture.Form.COUNTED), Optional.of(new Term.Number("4")), List.of(name), SourceItem.Wording.PLAIN,
                List.of());
        SourceItem total = new SourceItem("01", "TOTAL", new Picture(false, 5, 2, true, false,
                Picture.Form.COUNTED), Optional.empty(), List.of(), SourceItem.Wording.PLAIN, List.of());
        SourceCondition several = new SourceCondition.Joined(
                "AND",
                new SourceCondition.Grouped(new SourceCondition.Joined(
                        "OR",
                        relation("TOTAL", "IS NOT GREATER THAN", number("5.50")),
                        new SourceCondition.Relation(Optional.empty(), "", item("ITEM-COUNT")))),
                new SourceCondition.Negated(new SourceCondition.Test(item("TOTAL"), "IS NUMERIC")));
        Selection.Values range = new Selection.Values(true, number("2"), Optional.of(number("3")), "THROUGH");
        Evaluate inner = new Evaluate(
                List.of(value(item("ITEM-COUNT")), new Selection.Truth(true)),
                List.of(
                        new When(
                                List.of(
                                        List.of(range, new Selection.Whole(several)),
                                        List.of(new Selection.Any(), new Selection.Truth(false))),
                                List.of(display("FIRST"))),
                        new When(
                                List.of(List.of(
                                        value(number("4")),
                                        new Selection.Whole(new SourceCondition.Name("SMALL-COUNT")))),
                                List.of(display("BEFORE"), display("SECOND")))),
                List.of(new SourceStatement.Set(
                        List.of(new SourceStatement.Setting(List.of("SMALL-COUNT"), false)), false, List.of())),
                true,
                false,
                List.of());
        SourceStatement outer = choice(
                new SourceCondition.Joined("OR", new SourceCondition.Name("SMALL-COUNT"), several),
                List.of(display("THEN"), inner),
                choice(several, List.of(new SourceStatement.Continue(false, List.of())), display("ELSE")));
        return new SourceProgram("DECISIONS", SourceProgram.EmptyData.NOTHING, List.of(count, total),
                List.of(display("START"), outer, display("END")), List.of(), List.of(), List.of());
    }

    /** The shrunk program from the first item on, or from the header of the PROCEDURE DIVISION if there is no item. */
    private static String shrunkDecisions(Predicate<SourceProgram> error) {
        assertEquals(Optional.of(OUTPUT), new InventedError(error).judge(decisions()));
        String source = text(shrink(new InventedError(error), decisions()).program());
        int items = source.indexOf("       01 ");
        return source.substring(items < 0 ? source.indexOf("       PROCEDURE") : items);
    }

    private static boolean displays(SourceProgram program, String text) {
        return anyStatement(program, statement -> statement.equals(display(text).with(
                statement instanceof SourceStatement.Display display && display.period(), List.of())));
    }

    private static boolean anyCondition(SourceCondition condition, Predicate<SourceCondition> test) {
        return test.test(condition) || condition.parts().stream().anyMatch(part -> anyCondition(part, test));
    }

    private static boolean hasSelection(SourceProgram program, Predicate<Selection> test) {
        return anyStatement(program, statement -> statement instanceof Evaluate evaluate
                && evaluate.whens().stream()
                        .flatMap(when -> when.alternatives().stream())
                        .anyMatch(objects -> objects.stream().anyMatch(test)));
    }

    @Test
    void branchesAreTakenApart() {
        assertEquals(
                """
                       PROCEDURE DIVISION.
                           DISPLAY "SECOND".
                """,
                shrunkDecisions(program -> displays(program, "SECOND")));
        assertEquals(
                """
                       01 A PIC 9.
                       PROCEDURE DIVISION.
                           IF A > 0
                               CONTINUE
                           ELSE
                               IF A > 0
                                   CONTINUE.
                """,
                shrunkDecisions(program -> anyStatement(program, outer -> outer instanceof If choice
                        && choice.otherwise().stream().anyMatch(If.class::isInstance))));
        assertEquals(
                """
                       01 A PIC 9.
                           88 N0 VALUE 9 FALSE 7.
                       PROCEDURE DIVISION.
                           SET N0 TO FALSE.
                """,
                shrunkDecisions(program -> anyStatement(program, SourceStatement.Set.class::isInstance)));
        assertEquals(
                """
                       PROCEDURE DIVISION.
                           EVALUATE TRUE
                               WHEN ANY
                                   CONTINUE
                               WHEN ANY
                                   CONTINUE.
                """,
                shrunkDecisions(program -> anyStatement(program, statement ->
                        statement instanceof Evaluate evaluate && evaluate.whens().size() == 2)));
    }

    @Test
    void conditionsGetShorter() {
        assertEquals(
                """
                       01 A PIC 9.
                       PROCEDURE DIVISION.
                           IF A NOT > 0
                               CONTINUE.
                """,
                shrunkDecisions(program -> anyStatement(program, statement -> statement instanceof If choice
                        && anyCondition(choice.condition(), part -> part instanceof SourceCondition.Relation relation
                                && SourceCondition.shortest(relation.operator()).equals("NOT >")))));
        assertEquals(
                """
                       01 A PIC 9.
                       PROCEDURE DIVISION.
                           EVALUATE A
                               WHEN 2 THRU 3
                                   CONTINUE.
                """,
                shrunkDecisions(program -> hasSelection(program, object ->
                        object instanceof Selection.Values values && values.high().isPresent())));
        assertEquals(
                """
                       01 A PIC 9.
                           88 N0 VALUE 9.
                       PROCEDURE DIVISION.
                           EVALUATE TRUE
                               WHEN N0
                                   CONTINUE.
                """,
                shrunkDecisions(program -> hasSelection(program, object ->
                        object instanceof Selection.Whole whole
                                && anyCondition(whole.condition(), SourceCondition.Name.class::isInstance))));
    }

    @Test
    void anErrorInTheDataNeedsNoStatement() {
        for (SourceProgram program : failing(ShrinkerTest::hasDecimals, 10)) {
            SourceProgram shrunk = shrink(new InventedError(ShrinkerTest::hasDecimals), program).program();
            assertEquals(1, shrunk.items().size());
            assertEquals("V9(3)", shrunk.items().getFirst().picture().written());
            Term value = shrunk.items().getFirst().value().orElseThrow();
            assertTrue(value.written().matches("\".?\"|'.?'|[0-9]|SPACE|ZERO"), value::written);
            assertTrue(text(shrunk).endsWith("       PROCEDURE DIVISION.\n           STOP RUN.\n"), text(shrunk));
        }
    }

    /**
     * When an item that others redefine goes, the first of them takes its place and the next ones redefine it. Here
     * LAMBDA takes the place of KAPPA, then gets a shorter name, also behind REDEFINES.
     */
    @Test
    void aRedefinitionTakesThePlaceOfTheItemThatGoes() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 KAPPA PIC X(3).
                       01 LAMBDA REDEFINES KAPPA PIC 9(3).
                       01 MU REDEFINES KAPPA PIC X(2).
                       PROCEDURE DIVISION.
                           MOVE 123 TO LAMBDA.
                           DISPLAY MU.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        // As if a redefinition with a picture of its own went wrong
        Judge judge = new InventedError(shrunk -> shrunk.items().stream()
                .anyMatch(item -> item.redefines().isPresent() && item.name().equals("MU")));
        assertEquals("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC 9.
                       01 MU REDEFINES A PIC X.
                       PROCEDURE DIVISION.
                           STOP RUN.
                """, text(shrink(judge, program).program()));
    }

    /**
     * B OF C cannot name the B at level 01, so that one goes without the statement. Then C makes way for its B, which
     * gets the plainest name, as the only item.
     */
    @Test
    void anItemGoesWithoutWhatNamesAnotherOfTheSameName() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 B PIC X.
                       01 C.
                           05 B PIC 9.
                       PROCEDURE DIVISION.
                           ADD 1 TO B OF C.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        Judge judge = new InventedError(shrunk -> anyStatement(shrunk, Arithmetic.class::isInstance));
        assertEquals("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC 9.
                       PROCEDURE DIVISION.
                           ADD 1 TO A.
                """, text(shrink(judge, program).program()));
    }

    /**
     * B makes way for its group, and A in the place of its group fails as well, behind it. When B gets the plainest
     * name, the program is the one with A again, and it is taken.
     */
    @Test
    void aProgramThatFailedBehindTheOneTakenCanBeTakenLater() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A.
                           05 B PIC X.
                       PROCEDURE DIVISION.
                           DISPLAY B OF A.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        InventedError judge = new InventedError(candidate -> anyStatement(candidate, statement ->
                statement instanceof SourceStatement.Display display
                        && display.operands().stream().anyMatch(Term.Item.class::isInstance)));
        Shrinker.Shrunk shrunk = shrink(judge, program);
        assertEquals("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC X.
                       PROCEDURE DIVISION.
                           DISPLAY A.
                """, text(shrunk.program()));
        // Without a second run
        assertEquals(shrunk.tried(), judge.judged.size());
    }

    /**
     * What stands between the parentheses of a reference goes, and then the item that it names. The item that is left
     * gets the plainest name.
     */
    @Test
    void referencesGetPlainer() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 TABLE-1.
                           05 CELL OCCURS 3 PIC X(4).
                       01 I PIC 9 VALUE 2.
                       PROCEDURE DIVISION.
                           DISPLAY CELL(I + 1)(I:2).
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        Judge judge = new InventedError(shrunk -> anyStatement(shrunk, statement ->
                statement instanceof SourceStatement.Display display
                        && display.operands().stream().anyMatch(Term.Item.class::isInstance)));
        assertEquals("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC X.
                       PROCEDURE DIVISION.
                           DISPLAY A.
                """, text(shrink(judge, program).program()));
    }

    @Test
    void layoutThatTheErrorNeedsStays() {
        for (SourceProgram program : failing(ShrinkerTest::continuesALiteral, 10)) {
            SourceProgram shrunk = shrink(new InventedError(ShrinkerTest::continuesALiteral), program).program();
            assertTrue(continuesALiteral(shrunk));
            assertEquals(1, shrunk.statements().size());
            ProgramSize size = ProgramSize.of(shrunk);
            assertTrue(size.oddities() <= 3, text(shrunk) + size);
        }
    }

    @Test
    void anErrorInEveryProgramLeavesTheSmallestProgram() {
        SourceProgram shrunk =
                shrink(new InventedError(program -> true), ProgramGenerator.generate(1, 60)).program();
        assertEquals(
                "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. SMALL.\n"
                        + "       PROCEDURE DIVISION.\n           STOP RUN.\n",
                text(shrunk));
    }


    private static SourceProgram withParagraphs() {
        return SourceProgram.read("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. PARAGRAPHS.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 PASSES PIC 9 VALUE 0.
                       01 TOTAL PIC 9(4) VALUE 0.
                       PROCEDURE DIVISION.
                       MAIN-PART SECTION.
                       MAIN-LINE.
                           PERFORM ADD-UP THRU ADD-UP-EXIT
                               VARYING PASSES FROM 1 BY 1 UNTIL PASSES > 4.
                           IF TOTAL > 5
                               PERFORM SHOW-IT IN OTHERS
                           ELSE
                               GO TO LAST-LINE.
                           PERFORM 3 TIMES
                               ADD 1 TO TOTAL
                               IF TOTAL = 20 EXIT PERFORM END-IF
                               PERFORM SHOW-IT IN OTHERS
                           END-PERFORM.
                       LAST-LINE.
                           DISPLAY "END".
                           STOP RUN.
                       ADD-UP.
                           ADD PASSES TO TOTAL.
                           IF PASSES = 2 GO TO ADD-UP-EXIT.
                           ADD 1 TO TOTAL.
                       ADD-UP-EXIT.
                           EXIT.
                       OTHERS SECTION.
                       SHOW-IT.
                           DISPLAY TOTAL.
                           IF PASSES = 5 EXIT PARAGRAPH END-IF.
                           DISPLAY "NOT FIVE".
                """.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
    }

    /** What is left behind the header of the PROCEDURE DIVISION, in one line. */
    private static String shrunkParagraphs(Predicate<SourceStatement> error) {
        Judge judge = new InventedError(program -> anyStatement(program, error));
        String source = text(shrink(judge, withParagraphs()).program());
        assertTrue(Frontend.compile(source.getBytes(StandardCharsets.US_ASCII)).workingStorage().isEmpty(), source);
        return source.substring(source.indexOf("PROCEDURE DIVISION.") + 19).strip().replaceAll("\\s+", " ");
    }

    @Test
    void paragraphsThatTheErrorDoesNotNeedGo() {
        assertEquals("DISPLAY \"NOT FIVE\".", shrunkParagraphs(statement ->
                statement.equals(display("NOT FIVE").with(statement.period(), List.of()))));
        assertEquals("EXIT PARAGRAPH.", shrunkParagraphs(statement ->
                statement instanceof SourceStatement.Exit exit && exit.part().equals("PARAGRAPH")));
        assertEquals("PERFORM EXIT PERFORM END-PERFORM.", shrunkParagraphs(statement ->
                statement instanceof SourceStatement.Exit exit && exit.part().equals("PERFORM")));
        assertEquals("GO TO P1. P1.", shrunkParagraphs(SourceStatement.GoTo.class::isInstance));
        assertEquals("PERFORM P1. P1.", shrunkParagraphs(SourceStatement.Perform.class::isInstance));
        assertEquals("PERFORM P1 THRU P2. P1. P2.", shrunkParagraphs(statement ->
                statement instanceof SourceStatement.Perform perform && perform.last().isPresent()));
    }

    /** A WHEN cannot be without a statement. Then CONTINUE is left, which does less than EXIT. */
    @Test
    void anExitThatTheErrorDoesNotNeedBecomesContinue() {
        SourceProgram program = SourceProgram.read("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. SMALL.
                       PROCEDURE DIVISION.
                           EVALUATE TRUE WHEN ANY EXIT.
                """.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        for (String part : List.of("", "PARAGRAPH", "SECTION")) {
            // It is written as plainly as a CONTINUE would be. So only the word itself can make a difference.
            SourceStatement exit = new SourceStatement.Exit(part, true, List.of());
            SourceStatement evaluate = new Evaluate(
                    List.of(new Selection.Truth(true)),
                    List.of(new When(List.of(List.of(new Selection.Any())), List.of(exit))),
                    List.of(), false, true, List.of());
            Judge judge = new InventedError(shrunk -> anyStatement(shrunk, Evaluate.class::isInstance));
            String source = text(shrink(judge, program.withStatements(List.of(evaluate))).program());
            assertTrue(source.strip().replaceAll("\\s+", " ").endsWith(" EVALUATE TRUE WHEN ANY CONTINUE."), source);
        }
    }

    /** As with an EXIT, a STOP RUN in a branch that the error does not need becomes CONTINUE. */
    @Test
    void aStopInABranchThatTheErrorDoesNotNeedBecomesContinue() {
        SourceProgram program = SourceProgram.read("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. SMALL.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC 9.
                       PROCEDURE DIVISION.
                           STOP RUN.
                """.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        // As the generator writes it: a period behind each statement, and nothing else that is not plain
        SourceStatement evaluate = new Evaluate(
                List.of(value(item("A"))),
                List.of(new When(
                        List.of(List.of(new Selection.Values(false, number("1"), Optional.of(item("A")), "THRU"))),
                        List.of(new SourceStatement.Stop(true, List.of())))),
                List.of(), false, true, List.of());
        SourceStatement choice =
                new If(relation("A", "=", number("1")), false, List.of(evaluate), List.of(), false, true, List.of());
        Judge judge = new InventedError(ShrinkerTest::comparesARangeInABranch);
        String source = text(shrink(judge, program.withStatements(List.of(choice))).program());
        assertTrue(source.strip().replaceAll("\\s+", " ").endsWith(" IF A = 1 EVALUATE A WHEN 1 THRU A CONTINUE."),
                source);
    }

    private static boolean adds(SourceStatement statement) {
        return statement instanceof Arithmetic;
    }

    /** As if an addition in a loop with VARYING went wrong, in a paragraph or between PERFORM and END-PERFORM. */
    private static boolean addsInALoop(SourceProgram program) {
        return anyStatement(program, statement -> switch (statement) {
            case SourceStatement.Perform perform -> perform.loop() instanceof SourceLoop.Varying
                    && program.procedures().stream()
                            .filter(procedure -> procedure.name().equals(perform.first().name()))
                            .anyMatch(procedure -> Statements.any(procedure.statements(), ShrinkerTest::adds));
            case SourceStatement.InlinePerform perform -> perform.loop() instanceof SourceLoop.Varying
                    && Statements.any(perform.statements(), ShrinkerTest::adds);
            default -> false;
        });
    }

    /** A PERFORM whose statements an error needs is replaced by them. */
    @Test
    void statementsTakeThePlaceOfAPerform() {
        Judge judge = new InventedError(ShrinkerTest::addsInALoop);
        String source = text(shrink(judge, withParagraphs()).program());
        assertTrue(
                source.endsWith("""
                           PERFORM VARYING A FROM 1 BY 1 UNTIL A > 4
                               ADD 1 TO A
                           END-PERFORM.
                """),
                source);
    }

    /** The result still fails, is in the subset, is the same every time and cannot be reduced further. */
    @Test
    void theResultIsAFailingProgramOfTheSubset() {
        for (Predicate<SourceProgram> error : List.<Predicate<SourceProgram>>of(
                ShrinkerTest::movesNegativeToUnsigned,
                ShrinkerTest::continuesALiteral,
                ShrinkerTest::hasDecimals,
                program -> program.statements().size() > 3 && program.items().size() > 2)) {
            for (SourceProgram program : failing(error, 5)) {
                InventedError judge = new InventedError(error);
                Shrinker.Shrunk first = shrink(judge, program);
                assertEquals(Optional.of(OUTPUT), judge.judge(first.program()));
                assertTrue(first.repeats());
                assertEquals(text(first.program()), text(shrink(judge, program).program()));
                assertEquals(text(first.program()), text(shrink(judge, first.program()).program()));
            }
        }
    }

    /** That it gets smaller with every step is what makes it end. */
    @Test
    void onlySmallerProgramsAreTried() {
        SourceProgram program = failing(ShrinkerTest::movesNegativeToUnsigned, 1).getFirst();
        InventedError judge = new InventedError(ShrinkerTest::movesNegativeToUnsigned);
        Shrinker.Shrunk shrunk = shrink(judge, program);
        // The last one is the result itself, run once more.
        for (SourceProgram tried : judge.judged.subList(0, judge.judged.size() - 1)) {
            assertTrue(ProgramSize.of(tried).compareTo(ProgramSize.of(program)) < 0);
        }
        assertEquals(text(shrunk.program()), text(judge.judged.getLast()));
        assertEquals(shrunk.tried(), judge.judged.size());
    }

    @Test
    void anotherFailureOnTheWayIsKept() {
        Finding other = new Finding(Kind.EXIT_CODE, "", "");
        SourceProgram program = failing(ShrinkerTest::movesNegativeToUnsigned, 1).getFirst();
        Judge judge = programs -> programs.stream()
                .map(candidate -> movesNegativeToUnsigned(candidate)
                        ? Optional.of(OUTPUT)
                        : candidate.items().isEmpty() ? Optional.<Finding>empty() : Optional.of(other))
                .toList();
        Shrinker.Shrunk shrunk = shrink(judge, program);
        assertTrue(movesNegativeToUnsigned(shrunk.program()));
        assertEquals(1, shrunk.others().size());
        assertEquals(other, shrunk.others().getFirst().finding());
        assertFalse(movesNegativeToUnsigned(shrunk.others().getFirst().program()));
        String report = FailureFolder.report(program, shrunk);
        assertTrue(report.contains("On the way, other-1.cbl failed in another way: the exit codes differ\n"), report);
    }

    /** A loop that lost its end says nothing about the failure. */
    @Test
    void aProgramThatDoesNotEndIsDropped() {
        Finding endless = new Finding(Kind.STOPPED_ON_OUR_SIDE, "", "");
        SourceProgram program = failing(ShrinkerTest::movesNegativeToUnsigned, 1).getFirst();
        Judge judge = programs -> programs.stream()
                .map(candidate -> Optional.of(movesNegativeToUnsigned(candidate) ? OUTPUT : endless))
                .toList();
        Shrinker.Shrunk shrunk = shrink(judge, program);
        assertTrue(movesNegativeToUnsigned(shrunk.program()));
        assertEquals(List.of(), shrunk.others());
        // Such a finding can be reduced itself.
        Shrinker.Shrunk stopped = Shrinker.shrink(
                programs -> programs.stream().map(candidate -> Optional.of(endless)).toList(), program, endless,
                text -> {});
        assertEquals(1, ProgramSize.of(stopped.program()).statements());
    }

    @Test
    void aResultThatDoesNotRepeatIsReported() {
        SourceProgram program = ProgramGenerator.generate(1, 10);
        Shrinker.Shrunk shrunk = shrink(
                programs -> programs.stream().map(candidate -> Optional.<Finding>empty()).toList(), program);
        assertFalse(shrunk.repeats());
        String report = FailureFolder.report(program, shrunk);
        assertTrue(report.contains("did not fail again"), report);
    }
}
