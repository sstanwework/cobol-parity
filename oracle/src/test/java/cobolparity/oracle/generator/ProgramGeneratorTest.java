package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import cobolparity.engine.Interpreter;
import cobolparity.frontend.Frontend;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.GroupType;
import cobolparity.ir.Index;
import cobolparity.ir.Initialize;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Program;
import cobolparity.ir.ReferenceModification;
import cobolparity.ir.Sender;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.When;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ProgramGeneratorTest {
    private static final int SIZE = Profile.RULES.defaultSize();
    private static final Recipe REALISTIC = new Recipe(Profile.REALISTIC, Profile.REALISTIC.defaultSize());

    /** Calls {@code check} for the programs of the seeds 1 to {@code count}. A failure names its seed. */
    private static void forSeeds(int count, BiConsumer<Long, SourceProgram> check) {
        forSeeds(count, SIZE, check);
    }

    private static void forSeeds(int count, int size, BiConsumer<Long, SourceProgram> check) {
        forSeeds(count, new Recipe(Profile.RULES, size), check);
    }

    private static void forSeeds(int count, Recipe recipe, BiConsumer<Long, SourceProgram> check) {
        for (long seed = 1; seed <= count; seed++) {
            try {
                check.accept(seed, ProgramGenerator.generate(seed, recipe));
            } catch (RuntimeException | AssertionError e) {
                fail("seed " + seed + ", " + recipe + ", generator version " + ProgramGenerator.VERSION + ": "
                        + e.getMessage(), e);
            }
        }
    }

    private static String hash(long seed, int size) {
        return hash(seed, new Recipe(Profile.RULES, size));
    }

    private static String hash(long seed, Recipe recipe) {
        try {
            byte[] source = ProgramGenerator.generate(seed, recipe).source();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source)).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A seed gives the same bytes on every machine. If this fails, the generator produces other programs than
     * before. If that is intended, raise {@link ProgramGenerator#VERSION} and update the hashes in the same
     * commit.
     */
    @Test
    void theSourceOfAFewSeedsIsPinned() {
        assertEquals(11, ProgramGenerator.VERSION);
        assertEquals("ced168fa4b829244", hash(1, SIZE));
        assertEquals("d9e37853d1641f1e", hash(2, SIZE));
        assertEquals("56366792c0a7451f", hash(3, SIZE));
        assertEquals("ef1f1cc7db2c5cbf", hash(20_000, SIZE));
        assertEquals("130adf56daf1b636", hash(Long.MAX_VALUE, SIZE));
        assertEquals("86e3954494995a30", hash(-1, SIZE));
        assertEquals("f703af2f49c99400", hash(7, 5));
        assertEquals("336de0c5d4bb2e1f", hash(7, 300));
        assertEquals("b78107766a26ee85", hash(1, REALISTIC));
        assertEquals("e5ef87c2f46b06c0", hash(20_000, REALISTIC));
        assertEquals("f20f20f96223f2ba", hash(7, new Recipe(Profile.REALISTIC, 30)));
    }

    @Test
    void theSameSeedGivesTheSameProgram() {
        forSeeds(300, (seed, program) -> {
            assertEquals(program, ProgramGenerator.generate(seed, SIZE));
            assertArrayEquals(program.source(), ProgramGenerator.generate(seed, SIZE).source());
        });
    }

    @Test
    void theFrontEndAcceptsEveryProgramAndItRuns() {
        forSeeds(5000, (seed, program) -> {
            try {
                assertEquals(0, Interpreter.run(Frontend.compile(program.source()), OutputStream.nullOutputStream()));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** The limit for generated programs is far away, so a program that reaches it does not end at all. */
    @Test
    void everyProgramEndsSoon() {
        for (int size : List.of(1, 5, SIZE, 250)) {
            forSeeds(1000, size, (seed, program) -> endsSoon(program));
        }
        forSeeds(1000, REALISTIC, (seed, program) -> endsSoon(program));
        forSeeds(1000, new Recipe(Profile.REALISTIC, 1), (seed, program) -> endsSoon(program));
    }

    private static void endsSoon(SourceProgram program) {
        try {
            Interpreter.run(
                    Frontend.compile(program.source()), OutputStream.nullOutputStream(),
                    ProgramGenerator.MOST_STEPS / 20);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aRealisticProgramIsLongAndHasHeaders() {
        forSeeds(300, REALISTIC, (seed, program) -> {
            // The displays of all items and STOP RUN come on top.
            int statements = Statements.count(program.allStatements());
            assertTrue(statements >= 100, "only " + statements);
            assertTrue(statements <= 300 + program.items().size() + 1, "as many as " + statements);
            assertTrue(program.procedures().size() > 1);
        });
    }

    @Test
    void theSourceIsPrintableAsciiWithLineFeeds() {
        forSeeds(500, (seed, program) -> {
            for (byte[] source : List.of(program.source(), program.sourceWithStorageShown())) {
                assertEquals('\n', source[source.length - 1]);
                for (byte b : source) {
                    assertTrue(b == '\n' || b >= ' ' && b <= '~', "byte " + b);
                }
            }
        });
    }

    /** What a program does, without line numbers and without the spelling of its name. */
    private static String meaning(SourceProgram program) {
        Program compiled = Frontend.compile(program.source());
        return (compiled.workingStorage() + " " + compiled.statements() + " " + compiled.procedures())
                        .replaceAll("line=\\d+", "")
                + compiled.programId().toUpperCase(Locale.ROOT);
    }

    @Test
    void theLayoutDoesNotChangeTheMeaning() {
        forSeeds(1000, (seed, program) -> assertEquals(meaning(program.withPlainLayout()), meaning(program)));
    }

    @Test
    void aBiggerSizeGivesMoreStatements() {
        for (long seed = 1; seed <= 200; seed++) {
            SourceProgram small = ProgramGenerator.generate(seed, 3);
            // The displays of all items and STOP RUN come on top.
            int most = 3 + small.items().size() + 1;
            assertTrue(Statements.count(small.allStatements()) <= most, "seed " + seed);
            assertTrue(small.items().size() <= 3, "seed " + seed);
        }
    }

    // Variety

    private static String kind(DataType type) {
        return switch (type) {
            case AlphanumericType text -> "X";
            case GroupType group -> "group";
            case NumericType number -> (number.signed() ? "S9" : "9") + (number.scale() > 0 ? "V9" : "");
        };
    }

    private static String sizeRelation(int from, int to) {
        return from < to ? " shorter" : from > to ? " longer" : " equal";
    }

    /** The type of every item with a name, by the name that references to it carry. */
    private static Map<String, DataType> types(Program program) {
        Map<String, DataType> types = new HashMap<>();
        program.workingStorage().forEach(item -> addTypes(item, "", types));
        return types;
    }

    /** @param around the groups around the item, as in {@code " OF G OF R"} */
    private static void addTypes(DataItem item, String around, Map<String, DataType> types) {
        boolean named = !item.name().equals("FILLER");
        if (named) {
            types.put(item.name() + around, item.type());
        }
        String inside = named ? " OF " + item.name() + around : around;
        item.items().forEach(below -> addTypes(below, inside, types));
    }

    /** What a reference stands for. A part is text, and one whose length is only known when it runs is left out. */
    private static Optional<DataType> type(DataReference reference, Map<String, DataType> types) {
        DataType type = types.get(reference.name());
        if (reference.part().isEmpty()) {
            return Optional.of(type);
        }
        ReferenceModification part = reference.part().get();
        if (part.length().isPresent()) {
            return part.length().get() instanceof Index.Literal(int length)
                    ? Optional.of(new AlphanumericType(length))
                    : Optional.empty();
        }
        return part.start() instanceof Index.Literal(int start)
                ? Optional.of(new AlphanumericType(type.length() - start + 1))
                : Optional.empty();
    }

    /** Sender, receiver, and how their sizes compare. Nothing for a part whose length is not known yet. */
    private static Optional<String> pairing(Sender sender, DataType to, Map<String, DataType> types) {
        if (sender instanceof DataReference item && type(item, types).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(switch (sender) {
            case DataReference item -> {
                DataType from = type(item, types).orElseThrow();
                yield kind(from) + sizeRelation(from.length(), to.length());
            }
            case AlphanumericLiteral text -> "text" + sizeRelation(text.value().length(), to.length());
            case NumericLiteral number -> (number.scale() > 0 ? "decimal" : "integer")
                    + switch (number.sign()) {
                        case NONE -> "";
                        case PLUS -> "+";
                        case MINUS -> "-";
                    }
                    + sizeRelation(number.digits().length(), to.length());
            case FigurativeConstant constant -> constant.toString();
        } + " to " + kind(to));
    }

    /** Every statement, each before those in its SIZE ERROR phrases, branches or loop. */
    private static List<Statement> withNested(Program program) {
        List<Statement> all = withNested(program.statements());
        program.procedures().forEach(procedure -> all.addAll(withNested(procedure.statements())));
        return all;
    }

    private static List<Statement> withNested(List<Statement> statements) {
        List<Statement> all = new ArrayList<>();
        for (Statement statement : statements) {
            all.add(statement);
            if (statement instanceof ArithmeticStatement arithmetic) {
                all.addAll(withNested(arithmetic.phrases().onSizeError()));
                all.addAll(withNested(arithmetic.phrases().notOnSizeError()));
            } else if (statement instanceof Choice choice) {
                choice.branches().forEach(branch -> all.addAll(withNested(branch.statements())));
                all.addAll(withNested(choice.otherwise()));
            } else if (statement instanceof InlinePerform perform) {
                all.addAll(withNested(perform.statements()));
            }
        }
        return all;
    }

    @Test
    void everyPairingThatGnuCobolCompilesTurnsUpInEverySizeRelation() {
        Set<String> expected = new TreeSet<>(Set.of("SPACE to X"));
        List<String> numeric = List.of("9", "9V9", "S9", "S9V9");
        for (String relation : List.of(" shorter", " equal", " longer")) {
            for (String sender : List.of("X", "9", "S9", "text", "integer", "integer+", "integer-")) {
                expected.add(sender + relation + " to X");
            }
            for (String to : numeric) {
                for (String sender : List.of("X", "9", "9V9", "S9", "S9V9", "text", "integer", "integer+", "integer-",
                        "decimal", "decimal+", "decimal-")) {
                    expected.add(sender + relation + " to " + to);
                }
            }
        }
        List.of("X", "9", "9V9", "S9", "S9V9").forEach(to -> expected.add("ZERO to " + to));
        // A group on either side gets the bytes as they are.
        for (String relation : List.of(" shorter", " equal", " longer")) {
            for (String sender : List.of("X", "9", "9V9", "S9", "S9V9", "group", "text", "integer", "integer+",
                    "integer-")) {
                expected.add(sender + relation + " to group");
            }
            for (String to : List.of("X", "9", "9V9", "S9", "S9V9")) {
                expected.add("group" + relation + " to " + to);
            }
        }
        expected.addAll(List.of("ZERO to group", "SPACE to group"));
        Set<String> found = new TreeSet<>();
        forSeeds(2000, (seed, program) -> {
            Program compiled = Frontend.compile(program.source());
            Map<String, DataType> types = types(compiled);
            for (Statement statement : withNested(compiled)) {
                if (statement instanceof Move move) {
                    move.receivers().forEach(receiver -> type(receiver, types).flatMap(
                            to -> pairing(move.sender(), to, types)).ifPresent(found::add));
                }
            }
        });
        assertTheSame(expected, found);
    }

    /** The message names only what differs. */
    private static void assertTheSame(Set<String> expected, Set<String> found) {
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(found);
        Set<String> unexpected = new TreeSet<>(found);
        unexpected.removeAll(expected);
        assertEquals("missing [], unexpected []", "missing " + missing + ", unexpected " + unexpected);
    }

    private static String operand(Term term) {
        return term instanceof Term.Item ? "item" : "literal";
    }

    private static String form(Arithmetic statement) {
        return statement.calculation().verb() + switch (statement.calculation()) {
            case Calculation.Computed computed -> "";
            case Calculation.Listing listing -> " "
                    + listing.link()
                    + listing.other().map(other -> " " + operand(other)).orElse("")
                    + (listing.giving() ? " GIVING" : "")
                    + listing.remainder().map(to -> " REMAINDER" + (to.rounded() ? " ROUNDED" : "")).orElse("");
        };
    }

    private static void parts(Formula formula, Set<String> found) {
        switch (formula) {
            case Formula.Value value -> {}
            case Formula.Signed signed -> found.add("sign " + signed.sign());
            case Formula.Operation operation -> {
                found.add("operator " + operation.operator());
                if (operation.operator() == '*'
                        && operation.left() instanceof Formula.Operation left && left.operator() == '/'
                        && operation.right() instanceof Formula.Value value
                        && value.term() instanceof Term.Number number && number.written().matches("10{20,}")) {
                    found.add("quotient times a power of ten");
                }
            }
            case Formula.Grouped grouped -> found.add("parentheses");
        }
        formula.parts().forEach(part -> parts(part, found));
    }

    @Test
    void everyFormOfArithmeticTurnsUp() {
        Set<String> expected = new TreeSet<>(Set.of(
                "COMPUTE", "ADD TO", "SUBTRACT FROM", "MULTIPLY BY", "DIVIDE INTO", "ADD  GIVING",
                "sign +", "sign -", "operator +", "operator -", "operator *", "operator /", "parentheses",
                "quotient times a power of ten"));
        for (String other : List.of(" item GIVING", " literal GIVING")) {
            for (String verb : List.of("ADD TO", "SUBTRACT FROM", "MULTIPLY BY", "DIVIDE INTO", "DIVIDE BY")) {
                expected.add(verb + other);
            }
            for (String remainder : List.of(" REMAINDER", " REMAINDER ROUNDED")) {
                expected.add("DIVIDE INTO" + other + remainder);
                expected.add("DIVIDE BY" + other + remainder);
            }
        }
        for (String verb : List.of("ADD", "SUBTRACT", "MULTIPLY", "DIVIDE", "COMPUTE")) {
            expected.add(verb + " to several");
            expected.add(verb + " ROUNDED");
            expected.add(verb + " END-" + verb);
            for (String phrases : List.of("[ON]", "[NOT]", "[ON, NOT]", "[NOT, ON]")) {
                expected.add(verb + " " + phrases);
            }
        }
        expected.addAll(List.of("ADD of several", "SUBTRACT of several"));
        for (String verb : List.of("DISPLAY", "MOVE", "INITIALIZE", "STOP RUN", "CONTINUE", "SET", "IF", "EVALUATE",
                "PERFORM", "inline PERFORM", "GO TO", "EXIT")) {
            expected.add(verb + " in a phrase");
        }
        expected.add("20 phrases and branches deep");
        Set<String> found = new TreeSet<>();
        forSeeds(2000, (seed, program) -> {
            Statements.visit(program.allStatements(), statement -> forms(statement, found));
            if (depth(program.allStatements()) >= 20) {
                found.add("20 phrases and branches deep");
            }
        });
        assertTheSame(expected, found);
    }

    private static void forms(SourceStatement statement, Set<String> found) {
        if (!(statement instanceof Arithmetic arithmetic)) {
            return;
        }
        String verb = arithmetic.calculation().verb();
        found.add(form(arithmetic));
        if (arithmetic.receivers().size() > 1) {
            found.add(verb + " to several");
        }
        if (arithmetic.receivers().stream().anyMatch(SourceStatement.Receiver::rounded)) {
            found.add(verb + " ROUNDED");
        }
        if (arithmetic.endWord()) {
            found.add(verb + " END-" + verb);
        }
        if (arithmetic.calculation() instanceof Calculation.Listing listing && listing.operands().size() > 1) {
            found.add(verb + " of several");
        }
        if (arithmetic.calculation() instanceof Calculation.Computed computed) {
            parts(computed.formula(), found);
        }
        if (!arithmetic.phrases().isEmpty()) {
            found.add(verb + " "
                    + arithmetic.phrases().stream().map(phrase -> phrase.negated() ? "NOT" : "ON").toList());
        }
        for (SourceStatement.Phrase phrase : arithmetic.phrases()) {
            for (SourceStatement nested : phrase.statements()) {
                switch (nested) {
                    case SourceStatement.Display display -> found.add("DISPLAY in a phrase");
                    case SourceStatement.Move move -> found.add("MOVE in a phrase");
                    case SourceStatement.Initialize initialize -> found.add("INITIALIZE in a phrase");
                    case SourceStatement.Stop stop -> found.add("STOP RUN in a phrase");
                    case SourceStatement.Continue nothing -> found.add("CONTINUE in a phrase");
                    case SourceStatement.Set set -> found.add("SET in a phrase");
                    case If choice -> found.add("IF in a phrase");
                    case Evaluate evaluate -> found.add("EVALUATE in a phrase");
                    case SourceStatement.Perform perform -> found.add("PERFORM in a phrase");
                    case SourceStatement.InlinePerform perform -> found.add("inline PERFORM in a phrase");
                    case SourceStatement.GoTo jump -> found.add("GO TO in a phrase");
                    case SourceStatement.Exit exit -> found.add("EXIT in a phrase");
                    case Arithmetic inner -> {}
                }
            }
        }
    }

    /** Which statements stand in which phrase or branch, as the generator means it. */
    private static String nesting(List<SourceStatement> statements) {
        return nesting(statements, false);
    }

    /** @param sentences whether the statements are sentences, which the period of a statement ends */
    private static String nesting(List<SourceStatement> statements, boolean sentences) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < statements.size(); i++) {
            SourceStatement statement = statements.get(i);
            SourceStatement next = i + 1 < statements.size() ? statements.get(i + 1) : statement;
            text.append(switch (statement) {
                case SourceStatement.Display display -> "D";
                case SourceStatement.Move move -> "M";
                case SourceStatement.Initialize initialize -> "N";
                case SourceStatement.Stop stop -> "S";
                case SourceStatement.Continue nothing -> "C";
                // Every condition name is set by a move of its own.
                case SourceStatement.Set set ->
                        "M".repeat(set.settings().stream().mapToInt(setting -> setting.names().size()).sum());
                case Arithmetic arithmetic -> "A" + (arithmetic.phrases().isEmpty() ? "" : phrases(arithmetic));
                case If choice -> "[" + nesting(choice.statements()) + "|" + nesting(choice.otherwise()) + "]";
                case Evaluate evaluate -> "["
                        + evaluate.whens().stream()
                                .map(when -> nesting(when.statements()) + "|")
                                .reduce("", String::concat)
                        + nesting(evaluate.other()) + "]";
                case SourceStatement.Perform perform -> "P";
                case SourceStatement.InlinePerform perform -> "I(" + nesting(perform.statements()) + ")";
                case SourceStatement.GoTo jump -> "G";
                // EXIT alone does nothing. A period or a CONTINUE keeps a PERFORM away from it. Only a sentence has a
                // period of its own.
                case SourceStatement.Exit exit -> !exit.part().isEmpty() ? "E"
                        : exit.wouldTake(next) && !(sentences && exit.period()) ? "CC" : "C";
            });
        }
        return text.toString();
    }

    private static String phrases(Arithmetic arithmetic) {
        StringBuilder text = new StringBuilder();
        for (boolean negated : List.of(false, true)) {
            text.append(negated ? "!(" : "(");
            arithmetic.phrases().stream()
                    .filter(phrase -> phrase.negated() == negated)
                    .forEach(phrase -> text.append(nesting(phrase.statements())));
            text.append(')');
        }
        return text.toString();
    }

    /** The same for a compiled program. */
    private static String compiledNesting(List<Statement> statements) {
        StringBuilder text = new StringBuilder();
        for (Statement statement : statements) {
            if (statement instanceof ArithmeticStatement arithmetic) {
                text.append('A');
                if (!arithmetic.phrases().equals(SizeErrorPhrases.NONE)) {
                    text.append('(').append(compiledNesting(arithmetic.phrases().onSizeError()));
                    text.append(")!(").append(compiledNesting(arithmetic.phrases().notOnSizeError())).append(')');
                }
            } else if (statement instanceof Choice choice) {
                text.append('[');
                for (Branch branch : choice.branches()) {
                    text.append(compiledNesting(branch.statements())).append('|');
                }
                text.append(compiledNesting(choice.otherwise())).append(']');
            } else if (statement instanceof InlinePerform perform) {
                text.append("I(").append(compiledNesting(perform.statements())).append(')');
            } else if (statement instanceof Initialize) {
                text.append('N');
            } else {
                text.append(statement.getClass().getSimpleName().charAt(0));
            }
        }
        return text.toString();
    }

    /** The printer has to write an END- word wherever something would move to another statement without it. */
    @Test
    void everyStatementStandsInThePhraseOrBranchItWasMeantFor() {
        forSeeds(3000, (seed, program) -> {
            List<String> meant = new ArrayList<>(List.of(nesting(program.statements(), true)));
            program.procedures().forEach(
                    procedure -> meant.add(procedure.name() + " " + nesting(procedure.statements(), true)));
            Program compiled = Frontend.compile(program.source());
            List<String> found = new ArrayList<>(List.of(compiledNesting(compiled.statements())));
            compiled.procedures().forEach(
                    procedure -> found.add(procedure.name() + " " + compiledNesting(procedure.statements())));
            assertEquals(meant, found);
        });
    }

    private static int depth(List<SourceStatement> statements) {
        int deepest = 0;
        for (SourceStatement statement : statements) {
            for (List<SourceStatement> body : statement.bodies()) {
                deepest = Math.max(deepest, body.isEmpty() ? 0 : 1 + depth(body));
            }
        }
        return deepest;
    }

    // Conditions

    /** What a side of a comparison is. */
    private static String side(Formula formula) {
        return switch (formula) {
            case Formula.Value(Term term) -> switch (term) {
                case Term.Item item -> "item";
                case Term.Number number -> "number";
                case Term.Text text -> "text";
                case Term.Figurative constant -> constant.isSpace() ? "SPACE" : "ZERO";
            };
            case Formula.Grouped(Formula.Value operand) -> "(" + side(operand) + ")";
            default -> "formula";
        };
    }

    private static void conditionForms(SourceCondition condition, boolean behindNot, Set<String> found) {
        switch (condition) {
            case SourceCondition.Relation relation -> {
                found.add("operator " + relation.operator());
                relation.left().ifPresent(left -> found.add(side(left) + " with " + side(relation.right())));
                if (relation.left().isEmpty()) {
                    found.add("short behind " + (behindNot ? "NOT" : "a condition"));
                }
            }
            case SourceCondition.Test test -> found.add(
                    (test.side() instanceof Formula.Value ? "item " : "formula ") + test.words());
            case SourceCondition.Name name -> found.add("condition name");
            case SourceCondition.Negated negated -> found.add(
                    "NOT " + negated.inner().getClass().getSimpleName());
            case SourceCondition.Grouped grouped -> found.add("parentheses");
            case SourceCondition.Distributed distributed -> found.add("one operator for several");
            case SourceCondition.Joined joined -> found.add(joined.operator()
                    + (joined.right() instanceof SourceCondition.Joined ? " with parentheses on the right" : ""));
        }
        condition.parts().forEach(
                part -> conditionForms(part, condition instanceof SourceCondition.Negated, found));
    }

    private static Set<String> operatorsAndTests() {
        Set<String> expected = new TreeSet<>(List.of("operator ", "operator <>", "operator IS <>"));
        List<String> equal = List.of("=", "EQUAL", "EQUAL TO", "EQUALS", "EQUALS TO");
        for (String is : List.of("", "IS ")) {
            for (String not : List.of("", "NOT ")) {
                equal.forEach(words -> expected.add("operator " + is + not + words));
                List.of(">=", "<=").forEach(words -> expected.add("operator " + is + not + words));
                for (String words : List.of(">", "GREATER", "GREATER THAN", "<", "LESS", "LESS THAN")) {
                    boolean symbol = words.length() == 1;
                    expected.add("operator " + is + not + words);
                    for (String or : equal) {
                        // GnuCOBOL has no NOT > OR EQUAL, and no NOT GREATER THAN OR =.
                        if (not.isEmpty() || !symbol && !or.equals("=")) {
                            expected.add("operator " + is + not + words + " OR " + or);
                        }
                    }
                }
                for (String sign : List.of("POSITIVE", "NEGATIVE", "ZERO", "ZEROS", "ZEROES")) {
                    expected.add("item " + is + not + sign);
                    expected.add("formula " + is + not + sign);
                }
                for (String name : List.of("NUMERIC", "ALPHABETIC", "ALPHABETIC-LOWER", "ALPHABETIC-UPPER")) {
                    expected.add("item " + is + not + name);
                }
            }
        }
        return expected;
    }

    @Test
    void everyFormOfConditionTurnsUp() {
        Set<String> expected = operatorsAndTests();
        for (String other : List.of("number", "text", "SPACE", "ZERO")) {
            expected.add("item with " + other);
            expected.add(other + " with item");
        }
        expected.addAll(List.of(
                "item with item", "item with formula", "formula with item", "formula with formula",
                "formula with number", "number with formula", "formula with ZERO", "ZERO with formula",
                "(item) with number", "(item) with text", "(item) with ZERO", "item with (text)",
                "(number) with formula", "formula with (number)", "(item) with item", "item with (item)",
                "(item) with formula", "formula with (item)", "(number) with item", "item with (number)"));
        for (String inner : List.of("Relation", "Test", "Name", "Distributed", "Joined", "Negated", "Grouped")) {
            expected.add("NOT " + inner);
        }
        expected.addAll(List.of(
                "condition name", "parentheses", "one operator for several", "short behind NOT",
                "short behind a condition", "AND", "OR", "AND with parentheses on the right",
                "OR with parentheses on the right"));
        Set<String> found = new TreeSet<>();
        forSeeds(5000, 200, (seed, program) -> found.addAll(conditionForms(program)));
        // So rare that these seeds need not have them. The next test has a seed for each.
        found.removeAll(RARE_CONDITIONS.keySet());
        assertTheSame(expected, found);
    }

    /** Conditions that only one in thousands of programs has, each with a seed that draws it with size 200. */
    private static final Map<String, Long> RARE_CONDITIONS =
            new TreeMap<>(Map.of(
                    "number with (item)", 2087L, "ZERO with (item)", 18683L, "(number) with (item)", 55856L,
                    "(item) with (item)", 34144L));

    /** After a change of the generator, look for another seed that draws the form. There has to be one. */
    @Test
    void theRareFormsOfConditionCanBeDrawnToo() {
        RARE_CONDITIONS.forEach((form, seed) -> assertTrue(
                conditionForms(ProgramGenerator.generate(seed, 200)).contains(form),
                "seed " + seed + ", size 200, has no condition of the form " + form));
    }

    private static Set<String> conditionForms(SourceProgram program) {
        Set<String> found = new TreeSet<>();
        Statements.visit(program.allStatements(), statement -> {
            switch (statement) {
                case If choice -> conditionForms(choice.condition(), false, found);
                case SourceStatement.Perform perform ->
                        perform.loop().conditions().forEach(condition -> conditionForms(condition, false, found));
                case SourceStatement.InlinePerform perform ->
                        perform.loop().conditions().forEach(condition -> conditionForms(condition, false, found));
                case Evaluate evaluate -> selections(evaluate).forEach(selection -> {
                    if (selection instanceof Selection.Whole whole) {
                        conditionForms(whole.condition(), false, found);
                    }
                });
                default -> {}
            }
        });
        return found;
    }

    private static List<Selection> selections(Evaluate evaluate) {
        List<Selection> all = new ArrayList<>(evaluate.subjects());
        evaluate.whens().forEach(when -> when.alternatives().forEach(all::addAll));
        return all;
    }

    private static String object(Selection selection) {
        return switch (selection) {
            case Selection.Any any -> "ANY";
            case Selection.Truth truth -> truth.value() ? "TRUE" : "FALSE";
            case Selection.Whole whole -> "condition";
            case Selection.Values values -> (values.negated() ? "NOT " : "")
                    + side(values.low())
                    + values.high().map(high -> " " + values.thru()).orElse("");
        };
    }

    @Test
    void everyFormOfBranchingTurnsUp() {
        Set<String> expected = new TreeSet<>(List.of(
                "IF", "IF THEN", "IF END-IF", "IF ELSE", "EVALUATE END-EVALUATE", "WHEN OTHER", "several WHEN",
                "stacked WHEN", "1 subject", "2 subjects", "3 subjects", "31 subjects", "subject TRUE", "subject FALSE",
                "subject condition", "subject item", "subject (item)", "subject formula", "subject number",
                "subject text",
                "object ANY", "object TRUE", "object FALSE", "object condition",
                "SET to TRUE", "SET to FALSE", "SET of several names", "SET with several values"));
        for (String not : List.of("", "NOT ")) {
            for (String thru : List.of("", " THRU", " THROUGH")) {
                for (String side : List.of("item", "number", "text", "SPACE", "ZERO", "formula")) {
                    expected.add("object " + not + side + thru);
                }
            }
        }
        for (String verb : List.of("DISPLAY", "MOVE", "INITIALIZE", "STOP RUN", "CONTINUE", "SET", "IF", "EVALUATE",
                "arithmetic", "PERFORM", "inline PERFORM", "GO TO", "EXIT")) {
            expected.add(verb + " in a branch");
        }
        Set<String> found = new TreeSet<>();
        forSeeds(5000, 200, (seed, program) -> Statements.visit(program.allStatements(), statement -> {
            switch (statement) {
                case If choice -> {
                    found.add("IF");
                    addIf(choice.then(), "IF THEN", found);
                    addIf(choice.endWord(), "IF END-IF", found);
                    addIf(!choice.otherwise().isEmpty(), "IF ELSE", found);
                }
                case Evaluate evaluate -> evaluateForms(evaluate, found);
                case SourceStatement.Set set -> {
                    addIf(set.settings().size() > 1, "SET with several values", found);
                    for (SourceStatement.Setting setting : set.settings()) {
                        found.add("SET to " + (setting.value() ? "TRUE" : "FALSE"));
                        addIf(setting.names().size() > 1, "SET of several names", found);
                    }
                }
                default -> {}
            }
            if (statement instanceof If || statement instanceof Evaluate) {
                statement.bodies().forEach(body -> body.forEach(inner -> found.add(verb(inner) + " in a branch")));
            }
        }));
        assertTheSame(expected, found);
    }

    private static void addIf(boolean condition, String form, Set<String> found) {
        if (condition) {
            found.add(form);
        }
    }

    private static void evaluateForms(Evaluate evaluate, Set<String> found) {
        addIf(evaluate.endWord(), "EVALUATE END-EVALUATE", found);
        addIf(!evaluate.other().isEmpty(), "WHEN OTHER", found);
        addIf(evaluate.whens().size() > 1, "several WHEN", found);
        int subjects = evaluate.subjects().size();
        found.add(subjects + (subjects == 1 ? " subject" : " subjects"));
        evaluate.subjects().forEach(subject -> found.add("subject " + object(subject)));
        for (When when : evaluate.whens()) {
            addIf(when.alternatives().size() > 1, "stacked WHEN", found);
            // An object in parentheses is a formula, whatever is in them.
            when.alternatives().forEach(objects -> objects.forEach(
                    object -> found.add("object " + object(object).replaceFirst("\\(\\w+\\)", "formula"))));
        }
    }

    private static String verb(SourceStatement statement) {
        return switch (statement) {
            case SourceStatement.Display display -> "DISPLAY";
            case SourceStatement.Move move -> "MOVE";
            case SourceStatement.Initialize initialize -> "INITIALIZE";
            case SourceStatement.Stop stop -> "STOP RUN";
            case SourceStatement.Continue nothing -> "CONTINUE";
            case SourceStatement.Set set -> "SET";
            case If choice -> "IF";
            case Evaluate evaluate -> "EVALUATE";
            case SourceStatement.Perform perform -> "PERFORM";
            case SourceStatement.InlinePerform perform -> "inline PERFORM";
            case SourceStatement.GoTo jump -> "GO TO";
            case SourceStatement.Exit exit -> "EXIT";
            case Arithmetic arithmetic -> "arithmetic";
        };
    }

    // Loops, paragraphs and jumps

    private static void loopForms(String statement, SourceLoop loop, Set<String> found) {
        found.add(statement + " " + loop.getClass().getSimpleName());
        switch (loop) {
            case SourceLoop.Once once -> {}
            case SourceLoop.Times(Term count) -> found.add(operand(count) + " TIMES");
            case SourceLoop.Until until -> found.add("UNTIL " + until.test());
            case SourceLoop.Varying varying -> {
                found.add("VARYING " + varying.test());
                found.add("AFTER x " + (varying.levels().size() - 1));
                for (SourceLoop.Level level : varying.levels()) {
                    found.add("FROM " + side(new Formula.Value(level.from())));
                    found.add("BY " + operand(level.by()));
                    addIf(level.by() instanceof Term.Number by && by.written().startsWith("-"), "BY -", found);
                    addIf(level.by() instanceof Term.Number by && by.hasDecimals(), "BY with decimals", found);
                }
            }
        }
        loop.conditions().forEach(condition ->
                addIf(condition instanceof SourceCondition.Joined, "UNTIL one thing or another", found));
    }

    @Test
    void everyFormOfLoopTurnsUp() {
        Set<String> expected = new TreeSet<>(List.of(
                "item TIMES", "literal TIMES", "FROM number", "FROM item", "FROM ZERO", "BY literal", "BY item", "BY -",
                "BY with decimals", "AFTER x 0", "AFTER x 1", "AFTER x 2", "AFTER x 3", "UNTIL one thing or another"));
        for (String statement : List.of("PERFORM", "inline PERFORM")) {
            List.of("Once", "Times", "Until", "Varying").forEach(loop -> expected.add(statement + " " + loop));
        }
        for (String test : List.of("", "TEST BEFORE", "WITH TEST BEFORE", "TEST AFTER", "WITH TEST AFTER")) {
            expected.add("UNTIL " + test);
            expected.add("VARYING " + test);
        }
        Set<String> found = new TreeSet<>();
        forSeeds(1000, (seed, program) -> Statements.visit(program.allStatements(), statement -> {
            if (statement instanceof SourceStatement.Perform perform) {
                loopForms("PERFORM", perform.loop(), found);
            } else if (statement instanceof SourceStatement.InlinePerform perform) {
                loopForms("inline PERFORM", perform.loop(), found);
            }
        }));
        assertTheSame(expected, found);
    }

    private static void jumpForms(SourceStatement statement, Set<String> found) {
        switch (statement) {
            case SourceStatement.Perform perform -> {
                found.add("PERFORM" + perform.last().map(last -> " " + perform.thru()).orElse(""));
                found.add("name " + perform.first().qualifier().replaceFirst(" .*", ""));
            }
            case SourceStatement.GoTo jump -> {
                found.add(jump.words() + " " + jump.depending());
                addIf(!jump.depending().isEmpty(), jump.targets().size() + " targets", found);
            }
            case SourceStatement.Exit exit -> found.add("EXIT " + exit.part());
            default -> {}
        }
    }

    @Test
    void everyFormOfJumpAndHeaderTurnsUp() {
        Set<String> expected = new TreeSet<>(List.of(
                "PERFORM", "PERFORM THRU", "PERFORM THROUGH", "name ", "name OF", "name IN",
                "EXIT ", "EXIT PARAGRAPH", "EXIT SECTION", "EXIT PERFORM", "EXIT PERFORM CYCLE",
                "1 targets", "2 targets", "3 targets", "4 targets",
                "paragraph", "section", "empty paragraph", "empty section", "no header", "a name that is there twice"));
        for (String words : List.of("GO", "GO TO")) {
            List.of("", "DEPENDING", "DEPENDING ON").forEach(depending -> expected.add(words + " " + depending));
        }
        for (String part : List.of("paragraph ", "section ")) {
            for (String name : List.of("of digits", "with a digit in front", "with a letter in front")) {
                expected.add(part + name);
            }
        }
        Set<String> found = new TreeSet<>();
        forSeeds(1000, (seed, program) -> {
            Statements.visit(program.allStatements(), statement -> jumpForms(statement, found));
            addIf(program.procedures().isEmpty(), "no header", found);
            Set<String> names = new TreeSet<>();
            for (SourceProcedure procedure : program.procedures()) {
                String what = procedure.isSection() ? "section" : "paragraph";
                found.add(what);
                addIf(procedure.statements().isEmpty(), "empty " + what, found);
                found.add(what + (procedure.name().matches("[0-9]+") ? " of digits"
                        : procedure.name().matches("[0-9].*") ? " with a digit in front" : " with a letter in front"));
                addIf(!names.add(procedure.name()), "a name that is there twice", found);
            }
        });
        assertTheSame(expected, found);
    }

    @Test
    void everyWayToWriteAConditionNameTurnsUp() {
        Set<String> expected = new TreeSet<>(List.of(
                "VALUE", "VALUES", "VALUE IS", "VALUES ARE", "THRU", "THROUGH", "FALSE", "FALSE IS",
                "WHEN SET TO FALSE", "WHEN SET TO FALSE IS", "one value", "several values", "several for one item"));
        for (String value : List.of("number", "text", "SPACE", "ZERO")) {
            expected.add(value + " for a text");
            expected.add(value + " for a number");
        }
        Set<String> found = new TreeSet<>();
        forSeeds(2000, (seed, program) -> {
            for (SourceItem item : allItems(program.items())) {
                addIf(item.conditionNames().size() > 1, "several for one item", found);
                String of = item.referencedAs().text() ? " for a text" : " for a number";
                for (SourceConditionName name : item.conditionNames()) {
                    found.add(name.wording().values());
                    found.add(name.values().size() > 1 ? "several values" : "one value");
                    name.whenFalse().ifPresent(value -> found.add(name.wording().whenFalse()));
                    for (SourceConditionName.Range range : name.values()) {
                        found.add(side(new Formula.Value(range.low())) + of);
                        range.high().ifPresent(high -> found.add(name.wording().thru()));
                    }
                }
            }
        });
        assertTheSame(expected, found);
    }

    @Test
    void everyWayToWriteAnItemTurnsUp() {
        Set<String> found = new TreeSet<>();
        forSeeds(1000, (seed, program) -> {
            for (SourceItem item : program.items()) {
                if (item.isGroup()) {
                    // everyFormOfRecordTurnsUp looks at groups.
                    continue;
                }
                SourceItem.Wording wording = item.wording();
                found.add("level " + item.level());
                found.add("order " + wording.order());
                found.add(wording.picture());
                found.add(wording.value());
                found.add("usage " + wording.usage());
                found.add(item.picture().form() + (item.picture().text() ? " X" : " 9"));
                if (item.picture().idlePoint()) {
                    found.add("V at the end");
                }
                if (item.picture().whole() == 0) {
                    found.add("V in front");
                }
            }
            found.add("empty " + program.emptyData());
        });
        assertEquals(3 + 6 + 4 + 2 + 4 + 2 * Picture.FORMS.size() + 2 + 3, found.size(), found::toString);
    }

    // Records

    /** The items and every item below them, each in front of those below it. */
    private static List<SourceItem> allItems(List<SourceItem> items) {
        List<SourceItem> all = new ArrayList<>();
        for (SourceItem item : items) {
            all.add(item);
            all.addAll(allItems(item.items()));
        }
        return all;
    }

    /** What the description of an item and those below it have. */
    private static void recordForms(SourceItem item, int depth, int tables, boolean redefinition, Set<String> found) {
        int inside = tables + (item.occurs().isPresent() ? 1 : 0);
        boolean redefined = redefinition || item.redefines().isPresent();
        if (depth > 0) {
            found.add(item.level().length() == 1 ? "level of one digit" : "level of two digits");
        }
        addIf(item.name().isEmpty(), "item without a name", found);
        addIf(item.name().equalsIgnoreCase("FILLER"), "FILLER", found);
        if (item.isGroup()) {
            found.add(depth == 0 ? "group" : depth == 1 ? "group in a group" : "group in a group in a group");
            addIf(item.value().isPresent(), "VALUE for a group", found);
        } else {
            addIf(item.value().isPresent() && inside > 0, "VALUE in a table", found);
            addIf(item.value().isPresent() && redefined, "VALUE in a redefinition", found);
        }
        item.redefines().ifPresent(name -> found.add(depth == 0 ? "REDEFINES at level 01" : "REDEFINES below 01"));
        item.occurs().ifPresent(occurs -> {
            found.add(tables > 0 ? "table in a table" : "table");
            found.add(occurs.times() ? "OCCURS TIMES" : "OCCURS");
            addIf(occurs.count() == 1, "OCCURS 1", found);
        });
        addIf(!item.conditionNames().isEmpty() && inside > 0, "condition name in a table", found);
        addIf(!item.conditionNames().isEmpty() && depth > 0, "condition name in a group", found);
        addIf(!item.conditionNames().isEmpty() && item.isGroup(), "condition name for a group", found);
        Map<String, Integer> redefinitions = new HashMap<>();
        for (SourceItem below : item.items()) {
            below.redefines().ifPresent(name -> redefinitions.merge(name.toUpperCase(Locale.ROOT), 1, Integer::sum));
            recordForms(below, depth + 1, inside, redefined, found);
        }
        addIf(redefinitions.values().stream().anyMatch(count -> count > 1), "two redefinitions of one item", found);
    }

    /** Every data reference in a compiled program, also those in subscripts and reference modifications. */
    private static void references(Object node, List<DataReference> found) {
        switch (node) {
            case DataReference reference -> {
                found.add(reference);
                reference.subscripts().forEach(index -> references(index, found));
                reference.part().ifPresent(part -> references(part, found));
            }
            case Collection<?> list -> list.forEach(element -> references(element, found));
            case Optional<?> optional -> optional.ifPresent(element -> references(element, found));
            case Record record -> {
                for (RecordComponent component : record.getClass().getRecordComponents()) {
                    try {
                        references(component.getAccessor().invoke(record), found);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
            default -> {}
        }
    }

    /** An item of the compiled program, and the counts of the tables it lies in, the outermost first. */
    private record Declared(DataItem item, List<Integer> tables) {}

    private static void declare(DataItem item, String around, List<Integer> tables, Map<String, Declared> found) {
        List<Integer> inside = new ArrayList<>(tables);
        item.occurs().ifPresent(inside::add);
        boolean named = !item.name().equals(DataItem.FILLER);
        if (named) {
            found.put(item.name() + around, new Declared(item, inside));
        }
        String nextAround = named ? " OF " + item.name() + around : around;
        item.items().forEach(below -> declare(below, nextAround, inside, found));
    }

    private static String indexForm(Index index) {
        return switch (index) {
            case Index.Literal literal -> "literal";
            case Index.Item(DataReference item) -> item.subscripts().isEmpty() ? "item" : "element";
            case Index.Sum(DataReference item, int addend) ->
                (item.subscripts().isEmpty() ? "item" : "element") + (addend < 0 ? " - literal" : " + literal");
        };
    }

    /** What GnuCOBOL reads for a subscript, start or length, if the program says so with digits. */
    private static Optional<Long> value(Index index, Map<String, Declared> declared) {
        return switch (index) {
            case Index.Literal(int value) -> Optional.of((long) value);
            case Index.Item(DataReference item) -> valueOf(item, declared);
            case Index.Sum(DataReference item, int addend) -> valueOf(item, declared).map(value -> value + addend);
        };
    }

    private static Optional<Long> valueOf(DataReference item, Map<String, Declared> declared) {
        return declared.get(item.name()).item().value()
                .filter(value -> value instanceof NumericLiteral)
                .map(value -> Long.parseLong(((NumericLiteral) value).digits()));
    }

    private static void referenceForms(DataReference reference, Map<String, Declared> declared, Set<String> found) {
        Declared item = declared.get(reference.name());
        for (int i = 0; i < reference.subscripts().size(); i++) {
            Index index = reference.subscripts().get(i);
            found.add("subscript " + indexForm(index));
            int count = item.tables().get(i);
            value(index, declared).ifPresent(value -> {
                addIf(value == 0, "subscript 0", found);
                addIf(value > count, "subscript past the count", found);
            });
        }
        addIf(reference.subscripts().size() > 1, "two subscripts", found);
        reference.part().ifPresent(part -> {
            int length = item.item().type().length();
            found.add("start " + indexForm(part.start()));
            found.add(part.length().map(of -> "length " + indexForm(of)).orElse("part to the end"));
            found.add("part of " + switch (item.item().type()) {
                case GroupType group -> "a group";
                case NumericType number -> "a number";
                case AlphanumericType text -> "a text";
            });
            addIf(!reference.subscripts().isEmpty(), "part of an element", found);
            Optional<Long> start = value(part.start(), declared);
            Optional<Long> partLength = part.length().isEmpty()
                    ? start.map(first -> length - first + 1)
                    : value(part.length().get(), declared);
            start.ifPresent(first -> addIf(first < 1, "part that starts in front of its item", found));
            partLength.ifPresent(of -> addIf(of == 0, "part of length 0", found));
            start.ifPresent(first -> partLength.ifPresent(
                    of -> addIf(of > 0 && first + of - 1 > length, "part that ends behind its item", found)));
        });
    }

    @Test
    void everyFormOfRecordTurnsUp() {
        Set<String> expected = new TreeSet<>(List.of(
                "level of one digit", "level of two digits", "item without a name", "FILLER", "group",
                "group in a group", "group in a group in a group", "VALUE for a group", "VALUE in a table",
                "VALUE in a redefinition", "REDEFINES at level 01", "REDEFINES below 01",
                "two redefinitions of one item", "table", "table in a table", "OCCURS", "OCCURS TIMES", "OCCURS 1",
                "condition name in a table", "condition name in a group", "condition name for a group",
                "larger redefinition", "smaller redefinition", "a name in two groups",
                "qualified with OF", "qualified with IN", "two subscripts", "subscript 0", "subscript past the count",
                "part to the end", "part of a group", "part of a number", "part of a text", "part of an element",
                "part that starts in front of its item", "part of length 0", "part that ends behind its item",
                "INITIALIZE of several", "INITIALIZE of a group", "INITIALIZE of a part", "INITIALIZE of an element"));
        for (String form : List.of("literal", "item", "item + literal", "item - literal", "element",
                "element + literal", "element - literal")) {
            expected.add("subscript " + form);
            expected.add("start " + form);
            expected.add("length " + form);
        }
        Set<String> found = new TreeSet<>();
        forSeeds(2000, (seed, program) -> {
            Map<String, Integer> sizes = new HashMap<>();
            for (SourceItem item : program.items()) {
                recordForms(item, 0, 0, false, found);
                String name = item.name().toUpperCase(Locale.ROOT);
                item.redefines().ifPresentOrElse(
                        original -> {
                            int size = sizes.get(original.toUpperCase(Locale.ROOT));
                            addIf(item.size() > size, "larger redefinition", found);
                            addIf(item.size() < size, "smaller redefinition", found);
                        },
                        () -> sizes.put(name, item.size()));
            }
            Set<String> names = new HashSet<>();
            for (SourceItem item : allItems(program.items())) {
                boolean again = item.isNamed() && !names.add(item.name().toUpperCase(Locale.ROOT));
                addIf(again, "a name in two groups", found);
            }
            String source = new String(program.withPlainLayout().source(), StandardCharsets.US_ASCII);
            Matcher qualified = Pattern.compile(" (OF|IN) ([0-9A-Z-]+)").matcher(source.substring(
                    source.indexOf("PROCEDURE DIVISION")));
            Set<String> groups = new HashSet<>();
            allItems(program.items()).stream().filter(item -> item.isGroup() && item.isNamed())
                    .forEach(item -> groups.add(item.name().toUpperCase(Locale.ROOT)));
            while (qualified.find()) {
                addIf(groups.contains(qualified.group(2)), "qualified with " + qualified.group(1), found);
            }
            Program compiled = Frontend.compile(program.source());
            Map<String, Declared> declared = new HashMap<>();
            compiled.workingStorage().forEach(item -> declare(item, "", List.of(), declared));
            List<DataReference> references = new ArrayList<>();
            references(compiled.statements(), references);
            references(compiled.procedures(), references);
            references.forEach(reference -> referenceForms(reference, declared, found));
            for (Statement statement : withNested(compiled)) {
                if (statement instanceof Initialize initialize) {
                    addIf(initialize.items().size() > 1, "INITIALIZE of several", found);
                    for (DataReference item : initialize.items()) {
                        addIf(declared.get(item.name()).item().type() instanceof GroupType && item.part().isEmpty(),
                                "INITIALIZE of a group", found);
                        addIf(item.part().isPresent(), "INITIALIZE of a part", found);
                        addIf(!item.subscripts().isEmpty(), "INITIALIZE of an element", found);
                    }
                }
            }
        });
        assertTheSame(expected, found);
    }

    // The printer

    private static String statement(Term operand, Look look) {
        SourceProgram program = new SourceProgram(
                "TEST",
                SourceProgram.EmptyData.NOTHING,
                List.of(),
                List.of(new SourceStatement.Display(List.of(operand), "", true, List.of(Look.PLAIN, look))),
                List.of(),
                List.of(),
                List.of());
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        return source.substring(source.indexOf("           DISPLAY"));
    }

    /** The text of statements in plain layout, from the first one on. */
    private static String printed(SourceStatement... statements) {
        SourceProgram program = new SourceProgram("TEST", SourceProgram.EmptyData.NOTHING, List.of(),
                List.of(statements), List.of(), List.of(), List.of());
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        return source.substring(source.indexOf("DIVISION.\n", source.indexOf("PROCEDURE")) + 10);
    }

    private static Arithmetic addOne(boolean period, SourceStatement.Phrase... phrases) {
        return new Arithmetic(
                new Calculation.Listing("ADD", List.of(new Term.Number("1")), "TO", Optional.empty(), Optional.empty()),
                List.of(new SourceStatement.Receiver("A", false)), List.of(phrases), false, period, List.of());
    }

    private static SourceStatement.Phrase phrase(boolean negated, SourceStatement... statements) {
        return new SourceStatement.Phrase(negated, true, List.of(statements));
    }

    @Test
    void anEndWordIsWrittenWhereItIsNeeded() {
        SourceStatement stop = new SourceStatement.Stop(true, List.of());
        assertEquals(
                """
                           ADD 1 TO A
                               ON SIZE ERROR
                                   STOP RUN
                           END-ADD
                           STOP RUN.
                """,
                printed(addOne(false, phrase(false, stop)), stop));
        // The inner ADD would take the second phrase. After it, the outer one has both.
        assertEquals(
                """
                           ADD 1 TO A
                               ON SIZE ERROR
                                   ADD 1 TO A
                                       ON SIZE ERROR
                                           STOP RUN
                                   END-ADD
                               NOT ON SIZE ERROR
                                   ADD 1 TO A
                                       ON SIZE ERROR
                                           STOP RUN.
                """,
                printed(addOne(true, phrase(false, addOne(true, phrase(false, stop))),
                        phrase(true, addOne(true, phrase(false, stop))))));
    }

    /** A COMPUTE whose tokens all have the same look. */
    private static String compute(Formula formula, Look look) {
        return printed(new Arithmetic(
                new Calculation.Computed(formula), List.of(new SourceStatement.Receiver("A", false)), List.of(), false,
                true, Collections.nCopies(50, look)));
    }

    @Test
    void aFormulaHasTheParenthesesAndSpacesItNeeds() {
        Formula b = new Formula.Value(new Term.Item("B"));
        Formula five = new Formula.Value(new Term.Number("5"));
        Formula minusFive = new Formula.Value(new Term.Number("-5"));
        Formula difference = new Formula.Operation('-', b, five);
        Formula formula = new Formula.Operation(
                '/',
                new Formula.Operation('*', difference, new Formula.Signed('-', b)),
                new Formula.Operation('*', minusFive, new Formula.Signed('-', difference)));
        Look plain = Look.PLAIN;
        assertEquals("           COMPUTE A = ( B - 5 ) * - B / ( -5 * - ( B - 5 ) ).\n", compute(formula, plain));
        Look tight = new Look(0, 0, true, Look.Letters.UPPER, false, 12, false, List.of(), "", "");
        assertEquals("           COMPUTE A=(B - 5)*-B/(-5*-(B - 5)).\n", compute(formula, tight));
        Formula sums = new Formula.Operation('-', b, new Formula.Operation('+', new Formula.Signed('-', five), five));
        assertEquals("           COMPUTE A=B -(- 5+ 5).\n", compute(sums, tight));
        assertEquals("           COMPUTE A=B - -5.\n", compute(new Formula.Operation('-', b, minusFive), tight));
    }

    private static Formula item(String name) {
        return new Formula.Value(new Term.Item(name));
    }

    private static SourceCondition equal(String left, String right) {
        return new SourceCondition.Relation(Optional.of(item(left)), "=", item(right));
    }

    private static If choice(SourceStatement statement, SourceStatement... otherwise) {
        return new If(
                equal("A", "B"), false, List.of(statement), List.of(otherwise), false, true, List.of());
    }

    @Test
    void anIfIsClosedWhereItHasToBe() {
        SourceStatement stop = new SourceStatement.Stop(true, List.of());
        SourceStatement nothing = new SourceStatement.Continue(true, List.of());
        // The inner IF would take the ELSE.
        assertEquals(
                """
                           IF A = B
                               IF A = B
                                   STOP RUN
                               END-IF
                           ELSE
                               IF A = B
                                   CONTINUE
                               ELSE
                                   CONTINUE.
                """,
                printed(choice(choice(stop), choice(nothing, nothing))));
        // The END-IF of the outer IF would go to the inner one.
        assertEquals(
                """
                           IF A = B
                               IF A = B
                                   STOP RUN
                               END-IF
                           END-IF
                           STOP RUN.
                """,
                printed(choice(choice(stop)).with(false, List.of()), stop));
        // No IF can have this phrase, so nothing has to be closed.
        assertEquals(
                """
                           ADD 1 TO A
                               ON SIZE ERROR
                                   IF A = B
                                       STOP RUN
                               NOT ON SIZE ERROR
                                   STOP RUN.
                """,
                printed(addOne(true, phrase(false, choice(stop)), phrase(true, stop))));
    }

    private static Selection value(String item) {
        return new Selection.Values(false, item(item), Optional.empty(), "THRU");
    }

    private static Evaluate evaluate(List<SourceStatement> other, SourceStatement... branches) {
        List<When> whens = new ArrayList<>();
        for (SourceStatement branch : branches) {
            whens.add(new When(List.of(List.of(value("B"))), List.of(branch)));
        }
        return new Evaluate(List.of(value("A")), whens, other, false, true, List.of());
    }

    @Test
    void anEvaluateIsClosedWhereItHasToBe() {
        SourceStatement stop = new SourceStatement.Stop(true, List.of());
        // The first inner EVALUATE would take the next WHEN. The second one has a WHEN OTHER and cannot.
        assertEquals(
                """
                           EVALUATE A
                               WHEN B
                                   EVALUATE A
                                       WHEN B
                                           STOP RUN
                                   END-EVALUATE
                               WHEN B
                                   EVALUATE A
                                       WHEN B
                                           STOP RUN
                                       WHEN OTHER
                                           STOP RUN
                               WHEN B
                                   IF A = B
                                       STOP RUN
                               WHEN OTHER
                                   STOP RUN.
                """,
                printed(evaluate(
                        List.of(stop), evaluate(List.of(), stop), evaluate(List.of(stop), stop), choice(stop))));
        assertEquals(
                """
                           EVALUATE A
                               WHEN B
                                   STOP RUN
                           END-EVALUATE
                           STOP RUN.
                """,
                printed(evaluate(List.of(), stop).with(false, List.of()), stop));
    }

    @Test
    void subjectsAndObjectsAreWrittenInEveryForm() {
        Selection range = new Selection.Values(true, item("B"), Optional.of(item("C")), "THROUGH");
        Selection condition = new Selection.Whole(equal("A", "B"));
        SourceStatement.Set set = new SourceStatement.Set(
                List.of(
                        new SourceStatement.Setting(List.of("N", "M"), true),
                        new SourceStatement.Setting(List.of("N"), false)),
                true,
                List.of());
        assertEquals(
                """
                           EVALUATE A ALSO TRUE ALSO A = B
                               WHEN NOT B THROUGH C ALSO A = B ALSO FALSE
                               WHEN ANY ALSO ANY ALSO TRUE
                                   SET N M TO TRUE N TO FALSE.
                """,
                printed(new Evaluate(
                        List.of(value("A"), new Selection.Truth(true), condition),
                        List.of(new When(
                                List.of(
                                        List.of(range, condition, new Selection.Truth(false)),
                                        List.of(new Selection.Any(), new Selection.Any(), new Selection.Truth(true))),
                                List.of(set))),
                        List.of(),
                        false,
                        true,
                        List.of())));
    }

    /** The condition of an IF whose tokens all have the same look. */
    private static String condition(SourceCondition condition, Look look) {
        String printed = printed(new If(condition, true, List.of(new SourceStatement.Continue(true, List.of())),
                List.of(), false, true, Collections.nCopies(50, look)));
        return printed.substring(printed.indexOf("IF") + 2, printed.indexOf("THEN")).strip();
    }

    @Test
    void aConditionHasTheParenthesesAndSpacesItNeeds() {
        SourceCondition a = equal("A", "B");
        SourceCondition six = new SourceCondition.Relation(
                Optional.empty(), "IS NOT >=", new Formula.Value(new Term.Number("6")));
        SourceCondition seven = new SourceCondition.Relation(
                Optional.empty(), "", new Formula.Value(new Term.Number("7")));
        SourceCondition either = new SourceCondition.Joined("OR", a, six);
        Look plain = Look.PLAIN;
        Look tight = new Look(0, 0, true, Look.Letters.UPPER, false, 12, false, List.of(), "", "");
        assertEquals("A = B OR IS NOT >= 6", condition(either, plain));
        assertEquals("A=B OR IS NOT>=6", condition(either, tight));
        assertEquals(
                "( A = B OR IS NOT >= 6 ) AND 7",
                condition(new SourceCondition.Joined("AND", either, seven), plain));
        assertEquals(
                "A = B OR ( A = B OR IS NOT >= 6 )",
                condition(new SourceCondition.Joined("OR", a, either), plain));
        assertEquals("NOT ( A = B OR IS NOT >= 6 )", condition(new SourceCondition.Negated(either), plain));
        assertEquals("NOT A = B", condition(new SourceCondition.Negated(a), plain));
        assertEquals("( A = B )", condition(new SourceCondition.Grouped(a), plain));
        assertEquals("A<(B OR 7)", condition(
                new SourceCondition.Distributed(item("A"), "<", new SourceCondition.Joined(
                        "OR", new SourceCondition.Relation(Optional.empty(), "", item("B")), seven)),
                tight));
        Formula text = new Formula.Value(new Term.Text("X", '"'));
        assertEquals("A > \"X\"", condition(
                new SourceCondition.Relation(Optional.of(item("A")), ">", text), plain));
        Formula sum = new Formula.Operation('+', item("A"), item("B"));
        assertEquals("( A + B ) * B IS POSITIVE", condition(
                new SourceCondition.Test(new Formula.Operation('*', sum, item("B")), "IS POSITIVE"), plain));
        assertEquals("N", condition(new SourceCondition.Name("N"), plain));
        // Some words of operators only count with a space behind them.
        Formula grouped = new Formula.Grouped(item("B"));
        for (String operator : List.of("GREATER", "EQUAL TO", "LESS THAN OR EQUAL", "> OR EQUAL TO")) {
            SourceCondition relation = new SourceCondition.Relation(Optional.of(item("A")), operator, grouped);
            assertEquals("A " + operator + "(B)", condition(relation, tight).replace("A>", "A >"));
        }
        for (String operator : List.of("GREATER THAN", "LESS OR EQUAL TO", "NOT LESS THAN OR EQUALS")) {
            assertEquals("A " + operator + " (B)", condition(
                    new SourceCondition.Relation(Optional.of(item("A")), operator, grouped), tight));
        }
    }

    @Test
    void conditionNamesStandBehindTheirItem() {
        SourceConditionName name = new SourceConditionName(
                "N",
                List.of(
                        new SourceConditionName.Range(new Term.Number("1"), Optional.of(new Term.Number("3"))),
                        new SourceConditionName.Range(new Term.Number("7"), Optional.empty())),
                Optional.of(new Term.Figurative("ZERO")),
                new SourceConditionName.Wording("VALUES ARE", "THROUGH", "WHEN SET TO FALSE IS"),
                List.of());
        SourceItem first = new SourceItem("01", "A", Picture.plainNumber(1, 0, false), Optional.empty(),
                List.of(name), SourceItem.Wording.PLAIN, List.of());
        SourceItem second = new SourceItem("01", "B", Picture.plainNumber(1, 0, false), Optional.empty(),
                List.of(), SourceItem.Wording.PLAIN, List.of());
        SourceProgram program = new SourceProgram("TEST", SourceProgram.EmptyData.NOTHING, List.of(first, second),
                List.of(new SourceStatement.Stop(true, List.of())), List.of(), List.of(), List.of());
        String source = new String(program.sourceWithStorageShown(), StandardCharsets.US_ASCII);
        assertEquals(
                """
                       01 A PIC 9.
                           88 N VALUES ARE 1 THROUGH 3 7 WHEN SET TO FALSE IS ZERO.
                       01 STORED-BYTES-1 REDEFINES A PIC X.
                       01 B PIC 9.
                """,
                source.substring(source.indexOf("       01 A"), source.indexOf("       01 STORED-BYTES-2")));
    }

    private static Look literalLook(int column, int continuationColumn, boolean dropsSpaces) {
        return new Look(column, 0, false, Look.Letters.UPPER, true, continuationColumn, dropsSpaces, List.of(), "", "");
    }

    /** The statement when its literal starts in {@code column}. */
    private static String display(int column, String firstLine, String continuation) {
        return "           DISPLAY\n" + " ".repeat(column - 1) + firstLine + "\n      -    " + continuation + ".\n";
    }

    @Test
    void aLiteralBreaksAtColumn72() {
        assertEquals(
                display(69, "\"ABC", "\"DEF\""),
                statement(new Term.Text("ABCDEF", '"'), literalLook(69, 12, false)));
    }

    @Test
    void aDoubledDelimiterIsNotTornApart() {
        // Its halves would stand in column 72 and on the next line, so the literal starts one column later.
        assertEquals(
                display(70, "\"AB", "\"\"\"C\""),
                statement(new Term.Text("AB\"C", '"'), literalLook(69, 12, false)));
    }

    @Test
    void spacesAtTheBreakCanBeLeftOut() {
        Term.Text text = new Term.Text("A     B", '"');
        assertEquals(display(68, "\"A   ", "\"  B\""), statement(text, literalLook(68, 12, false)));
        assertEquals(display(68, "\"A", "\"  B\""), statement(text, literalLook(68, 12, true)));
    }

    @Test
    void aWordThatDoesNotFitGoesToTheNextLine() {
        Look farRight = new Look(0, 50, false, Look.Letters.UPPER, false, 12, false, List.of(), "", "");
        assertEquals(
                "           DISPLAY\n           \"ABCDEF\".\n", statement(new Term.Text("ABCDEF", '"'), farRight));
    }
}
