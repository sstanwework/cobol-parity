package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.Exit;
import cobolparity.oracle.generator.SourceStatement.GoTo;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Setting;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.SourceStatement.When;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Makes a program of the supported subset from a seed. Every program is meant to be accepted by the front
 * end and by GnuCOBOL. The rules for that are written out here and not taken from the front end, so a
 * mistake on either side shows.
 */
public final class ProgramGenerator {
    /**
     * Changes whenever the same seed and recipe give another program than before. A test pins the hashes of a
     * few programs, and they are updated together with this number.
     */
    public static final int VERSION = 10;

    /** A generated program that takes more steps is taken for one that does not end. */
    public static final long MOST_STEPS = 1_000_000;

    private static final int MAX_DIGITS = NumberChoices.MAX_DIGITS;
    private static final int MAX_LITERAL = 8191;
    private static final int MAX_NAME = 63;
    /** How deep statements can be nested, in SIZE ERROR phrases and in branches together. */
    private static final int MAX_DEPTH = 100;
    private static final int MAX_DEPTH_OF_PASSAGES = MAX_DEPTH - 5;
    /** What a loop takes for each pass, besides its statements. */
    private static final int STEPS_PER_PASS = 8;

    private static final int MOST_STATEMENTS_IN_LOOP = 8;
    private static final int SPARE_STEPS_AT_END = 100;
    /** Displaying this many bytes counts as a step, so that the output stays short as well. */
    private static final int BYTES_PER_STEP = 200;
    /** The most items of a program, apart from those that its size adds. */
    private static final int MAX_ITEMS = 2;
    private static final int LONGEST_ENDING = 6;
    /** How many passages are tried in one place. */
    private static final int ATTEMPTS = 3;
    /** How deep EVALUATE can be nested. This is the limit of GnuCOBOL. */
    private static final int MAX_EVALUATES = 31;

    private static final String DIGITS = "0123456789";
    private static final String SPECIAL = "+-.,/ \"'()<>=;:*$&%#@!?{}[]|~^_`\\";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    /** Characters that mean something in the last byte of a number, after its point, or when displayed. */
    private static final String MEANINGFUL = "0123456789pqrstuvwxyPQY+-,./B ";

    private static final List<String> STEMS =
            List.of("WS-AMOUNT", "TOTAL", "CUSTOMER-NAME", "X", "F", "REC", "OLD-BALANCE", "K9", "LINE-TEXT");
    private static final List<String> PROCEDURE_STEMS =
            List.of("MAIN", "READ-INPUT", "CHECK", "WRITE-LINE", "P", "END-OF-JOB", "TOTALS", "NEXT-ONE", "S");
    /** Words GnuCOBOL knows but does not reserve. */
    private static final List<String> FREE_WORDS = List.of("CONSOLE", "PRINTER", "MAX");

    private final Choices choices;
    private final Profile profile;
    private final int size;
    private final String programName;
    private final Layout layout;
    private final NumberChoices literals;
    private final Limits limits = new Limits();
    private final List<SourceItem> items = new ArrayList<>();
    /** Those of the items that are numeric. */
    private final List<SourceItem> numbers = new ArrayList<>();
    /** Items that only the loop or the passage changes to which they belong. */
    private final List<SourceItem> reserved = new ArrayList<>();
    private final CalculationGenerator calculations;
    private final ConditionGenerator conditions;
    private final LoopGenerator loops;
    private final Passages passages;
    private final LoopPassages loopPassages;
    private final ParagraphPassages paragraphPassages;
    private final Set<String> names = new HashSet<>();
    /** The item a statement used last. Using it again makes statements depend on each other. */
    private SourceItem recent;
    /** How many more statements the program can get, counting those in phrases and branches. */
    private int remaining;
    /** How many EVALUATE statements the next statement stands in. */
    private int evaluates;

    // Where the next statement stands, and how many steps it can take
    private Outline outline;
    /** Whether the statements in front of the first header end with EXIT SECTION. */
    private boolean leavesForSection;
    private int part;
    /** How many steps the part can take besides a few for each of its statements. */
    private long stepsLeft;
    /** How often the next statement can run each time the run gets to the part. */
    private long passes;
    /** How many inline PERFORMs the next statement stands in. */
    private int openLoops;

    private ProgramGenerator(long seed, Recipe recipe) {
        this.choices = new Choices(seed);
        this.profile = recipe.profile();
        this.size = recipe.size();
        this.programName = "GENERATED-" + Long.toUnsignedString(seed);
        this.layout = new Layout(choices.split());
        this.literals = new NumberChoices(choices);
        this.calculations = new CalculationGenerator(choices, literals, limits, numbers);
        this.conditions = new ConditionGenerator(choices, literals, limits, calculations, items, numbers);
        this.loops = new LoopGenerator(choices, limits, conditions, items, numbers, this::reserve);
        this.passages = new Passages(choices, literals, this::item);
        this.loopPassages = new LoopPassages(choices, literals, this::item);
        this.paragraphPassages = new ParagraphPassages(choices, literals, this::item, forParagraphs);
    }

    private final OutlineGenerator.Program forParagraphs = new OutlineGenerator.Program() {
        @Override
        public String paragraph() {
            return procedureName(choices.below(10));
        }

        @Override
        public String paragraphLike(String section) {
            return procedureName(Outline.isNumber(section) ? choices.below(3) : choices.between(3, 9));
        }

        @Override
        public Optional<String> counter() {
            return loops.counter();
        }

        @Override
        public Optional<List<SourceProcedure>> passage(int mostStatements) {
            return profile == Profile.REALISTIC
                    ? Optional.empty()
                    : paragraphPassages.passage().flatMap(text -> procedures(text, mostStatements));
        }
    };

    /** @param seed any number */
    public static SourceProgram generate(long seed, Recipe recipe) {
        return new ProgramGenerator(seed, recipe).program();
    }

    /** A program for rare rules, with at most {@code size} statements. */
    public static SourceProgram generate(long seed, int size) {
        return generate(seed, new Recipe(Profile.RULES, size));
    }

    private SourceProgram program() {
        // About half of the room for items is left for the passages.
        for (int i = choices.oneIn(25) ? 0 : choices.between(1, 1 + size / 6); i > 0; i--) {
            Picture picture = picture();
            add(item(picture, choices.oneIn(5) ? Optional.empty() : Optional.of(value(picture)), List.of()));
        }
        boolean isRealistic = profile == Profile.REALISTIC;
        int statements = isRealistic
                ? choices.between(Math.max(1, size / 3), size)
                : choices.between(choices.oneIn(5) ? 1 : 1 + size * 2 / 3, size);
        int kept = isRealistic || choices.oneIn(3) ? 0 : Math.min(statements, LONGEST_ENDING);
        int others = statements - kept;

        long mostSteps = 50_000 + 100L * size;
        long stepsAtEnd = SPARE_STEPS_AT_END + (long) Outline.STEPS_PER_STATEMENT * (kept + mostItems() + 1);
        OutlineGenerator.Drawn drawn = others == 0 || !isRealistic && choices.oneIn(5)
                ? OutlineGenerator.withoutParagraphs(choices, others, mostSteps, stepsAtEnd)
                : new OutlineGenerator(choices, profile, forParagraphs).draw(others, mostSteps, stepsAtEnd);
        outline = drawn.outline();
        leavesForSection = drawn.calls().isEmpty() && outline.sectionIsNear() && choices.below(3) < 2;
        List<List<SourceStatement>> written = written();
        // The end of the run is behind the last part, or behind the statements that perform all the others.
        List<SourceStatement> last = drawn.calls().isEmpty() ? written.getLast() : written.getFirst();
        startPart(drawn.calls().isEmpty() ? written.size() - 1 : 0, kept, SPARE_STEPS_AT_END);
        drawn.calls().forEach(call -> last.add(perform(call, new SourceLoop.Once(), 0)));
        addEnd(last, kept);
        List<SourceProcedure> procedures = new ArrayList<>();
        for (int i = 1; i < written.size(); i++) {
            Outline.Part header = outline.parts().get(i);
            procedures.add(new SourceProcedure(header.name(), header.isSection(), written.get(i), layout.looks(3)));
        }
        List<SourceItem> all = new ArrayList<>(items);
        all.addAll(reserved);
        return new SourceProgram(
                programName,
                choices.pick(List.of(EmptyData.values())),
                all,
                written.getFirst(),
                procedures,
                layout.looks(16),
                layout.looks(3),
                layout.wholeLines());
    }

    /** The statements of each part. */
    private List<List<SourceStatement>> written() {
        List<List<SourceStatement>> written = new ArrayList<>();
        List<Outline.Part> parts = outline.parts();
        int later = parts.stream().mapToInt(Outline.Part::statements).sum();
        // How many statements earlier parts have more than they should.
        int over = 0;
        for (int i = 0; i < parts.size(); i++) {
            int wanted = parts.get(i).statements();
            later -= wanted;
            int own = Math.max(0, wanted - over);
            over -= wanted - own;
            int extra = Math.min(Outline.EXTRA_STATEMENTS, later - over);
            startPart(i, own + extra, outline.spareSteps(i));
            List<SourceStatement> statements =
                    new ArrayList<>(parts.get(i).passage().orElseGet(() -> statements(extra)));
            over += parts.get(i).passage().isPresent() ? 0 : extra - remaining;
            if (i == 0 && over < later && leavesForSection) {
                over++;
                statements.add(exit("SECTION", 0));
            }
            written.add(statements);
        }
        return written;
    }

    private void startPart(int index, int statements, long spareSteps) {
        part = index;
        remaining = statements;
        passes = 1;
        stepsLeft = spareSteps;
    }

    /** Draws statements for the current part until {@code extra} are left. A passage can take some of these too. */
    private List<SourceStatement> statements(int extra) {
        List<SourceStatement> statements = new ArrayList<>();
        outline.parts().get(part).counter()
                .ifPresent(counter -> statements.add(withLooks(LoopGenerator.addOne(counter), period(0))));
        while (remaining > extra) {
            if (remaining == extra + 1 && !statements.isEmpty() && choices.oneIn(4)) {
                remaining--;
                statements.add(jump(0));
            } else {
                statements.addAll(next(0, 0));
            }
        }
        return statements;
    }

    /** Adds what stands at the end of the run. */
    private void addEnd(List<SourceStatement> statements, int kept) {
        remaining = kept;
        if (kept > 0) {
            statements.addAll(read(passages.ending(), 0).orElseGet(() -> next(0, 0)));
        }
        if (!items.isEmpty() && choices.oneIn(3)) {
            for (SourceItem item : items) {
                statements.add(display(List.of(new Term.Item(item.name())), "", 0));
            }
        }
        if (!choices.oneIn(3)) {
            statements.add(stop(0));
        }
    }

    // Items

    private void add(SourceItem item) {
        items.add(item);
        limits.add(item);
        if (!item.picture().text()) {
            numbers.add(item);
        }
    }

    /** An item for a passage, as {@link PassageWriter.Stock} says. */
    private Optional<SourceItem> item(SourceItem wanted, Set<String> others, boolean fresh) {
        List<SourceItem> same = items.stream()
                .filter(item -> !fresh && item.picture().sameTypeAs(wanted.picture()) && !others.contains(item.name()))
                .toList();
        if (!same.isEmpty() && (!hasRoom() || choices.oneIn(2))) {
            return Optional.of(choices.pick(same));
        }
        if (!hasRoom()) {
            return Optional.empty();
        }
        Picture picture = wanted.picture().written(choices.pick(Picture.FORMS));
        Optional<Term> value = wanted.value().isPresent() || choices.oneIn(5)
                ? wanted.value()
                : Optional.of(value(picture));
        SourceItem item = item(picture, value, wanted.conditionNames());
        add(item);
        return Optional.of(item);
    }

    private boolean hasRoom() {
        return items.size() + reserved.size() < mostItems();
    }

    private int mostItems() {
        return MAX_ITEMS + size / 2;
    }

    /** An item for a loop, as {@link LoopGenerator.Reserve} says. */
    private Optional<SourceItem> reserve(Picture picture, Optional<Term> value) {
        if (!hasRoom()) {
            return Optional.empty();
        }
        SourceItem item = item(picture.written(choices.pick(Picture.FORMS)), value, List.of());
        reserved.add(item);
        limits.add(item);
        return Optional.of(item);
    }

    /** @param conditionNames what the names are to stand for. If there are none, the item can get some all the same */
    private SourceItem item(Picture picture, Optional<Term> value, List<SourceConditionName> conditionNames) {
        SourceItem.Wording wording = new SourceItem.Wording(
                choices.oneIn(3) ? choices.below(6) : 0,
                choices.pick(List.of("PIC", "PIC", "PIC", "PICTURE", "PIC IS", "PICTURE IS")),
                choices.pick(List.of("VALUE", "VALUE", "VALUE IS")),
                choices.pick(List.of("", "", "", "DISPLAY", "USAGE DISPLAY", "USAGE IS DISPLAY")));
        String level = choices.pick(List.of("01", "01", "1", "77"));
        SourceItem item =
                new SourceItem(level, name(names.size()), picture, value, List.of(), wording, layout.looks(12));
        List<SourceConditionName> names = new ArrayList<>();
        for (SourceConditionName given : conditionNames) {
            names.add(conditionName(given.values(), given.whenFalse()));
        }
        for (int i = names.isEmpty() && choices.oneIn(5) ? choices.between(1, 2) : 0; i > 0; i--) {
            names.add(conditionName(
                    conditions.values(item),
                    choices.oneIn(2) ? Optional.of(conditions.value(item)) : Optional.empty()));
        }
        return item.withConditionNames(names);
    }

    private SourceConditionName conditionName(List<SourceConditionName.Range> values, Optional<Term> whenFalse) {
        SourceConditionName.Wording wording = new SourceConditionName.Wording(
                choices.pick(List.of("VALUE", "VALUE", "VALUES", "VALUE IS", "VALUES ARE")),
                choices.pick(List.of("THRU", "THRU", "THROUGH")),
                choices.pick(List.of("FALSE", "FALSE IS", "WHEN SET TO FALSE", "WHEN SET TO FALSE IS")));
        return new SourceConditionName(conditionNameName(), values, whenFalse, wording, layout.looks(12));
    }

    private String conditionNameName() {
        int index = names.size();
        String name = switch (choices.below(8)) {
            case 0 -> index + "-IS-" + index;
            case 1 -> longName(index);
            default -> "IS-" + choices.pick(STEMS) + "-" + index;
        };
        return names.add(name) ? name : unusedName(index);
    }

    private String name(int index) {
        String name = switch (choices.below(12)) {
            case 0 -> index + "-ITEM";
            case 1 -> index + "E" + index;
            case 2 -> "A--" + index;
            case 3 -> choices.pick(FREE_WORDS);
            case 4 -> programName;
            case 5 -> longName(index);
            default -> choices.pick(STEMS) + "-" + index;
        };
        return names.add(name) ? name : unusedName(index);
    }

    /**
     * A name for a paragraph or section. It can have digits only, and then a zero in front makes another name.
     *
     * @param kind below 10. Up to 2 it has digits only
     */
    private String procedureName(int kind) {
        int index = names.size();
        String name = switch (kind) {
            case 0 -> String.valueOf(100 * index);
            case 1 -> "0" + index;
            case 2 -> String.valueOf(index);
            case 3 -> index + "-" + choices.pick(PROCEDURE_STEMS);
            case 4 -> longName(index);
            default -> choices.pick(PROCEDURE_STEMS) + "-" + index;
        };
        while (kind < 3 && names.contains(name)) {
            name = "0" + name;
        }
        return names.add(name) ? name : unusedName(index);
    }

    private String unusedName(int index) {
        String name = "ITEM-" + index;
        while (!names.add(name)) {
            name = "X" + name;
        }
        return name;
    }

    private static String longName(int index) {
        String end = "-" + index;
        return "LONGEST-NAME-".repeat(5).substring(0, MAX_NAME - end.length() - 1) + "X" + end;
    }

    private Picture picture() {
        // An equal picture sends a MOVE down a path of its own.
        if (!items.isEmpty() && choices.oneIn(5)) {
            return choices.pick(items).picture();
        }
        Picture.Form form = choices.oneIn(2) ? Picture.Form.COUNTED : choices.pick(Picture.FORMS);
        if (choices.oneIn(3)) {
            int length = switch (choices.below(30)) {
                case 0 -> choices.between(1000, 5000);
                case 1, 2, 3 -> choices.between(11, 200);
                default -> choices.between(1, 10);
            };
            return new Picture(true, length, 0, false, false, form);
        }
        int digits = switch (choices.below(16)) {
            case 0 -> MAX_DIGITS;
            case 1, 2 -> choices.between(10, MAX_DIGITS);
            // Adding an item of nine digits works differently from adding one of ten.
            case 3 -> choices.between(9, 10);
            default -> choices.between(1, 8);
        };
        int scale = choices.oneIn(2) ? 0 : choices.between(1, digits);
        boolean idlePoint = scale == 0 && choices.oneIn(6);
        return new Picture(false, digits - scale, scale, !choices.oneIn(3), idlePoint, form);
    }

    // Literals and figurative constants

    /** A VALUE that GnuCOBOL compiles for an item with this picture. */
    private Term value(Picture picture) {
        int kind = choices.below(10);
        if (kind == 0) {
            return figurative(picture.text());
        }
        if (kind < (picture.text() ? 8 : 3)) {
            return valueText(picture.length());
        }
        if (picture.signed() && kind < 6) {
            return new Term.Text(storedNumber(picture.length()), '"');
        }
        return literals.near(picture, picture.text() || picture.signed(), !picture.text());
    }

    /**
     * A text for an item. GnuCOBOL writes a text of one repeated character past the end of an item that is
     * shorter, so such a text is cut to fit.
     */
    private Term.Text valueText(int length) {
        Term.Text text = text(length);
        String value = text.value();
        if (value.length() > length && value.chars().distinct().count() == 1) {
            return new Term.Text(value.substring(0, length), text.quote());
        }
        return text;
    }

    private Term.Figurative figurative(boolean spaceAllowed) {
        boolean space = spaceAllowed && choices.oneIn(2);
        return new Term.Figurative(
                choices.pick(space ? List.of("SPACE", "SPACES") : List.of("ZERO", "ZEROS", "ZEROES")));
    }

    /** A literal whose length has something to do with {@code near}, the length of the item it is for. */
    private Term.Text text(int near) {
        int length = switch (choices.below(200)) {
            case 0 -> MAX_LITERAL;
            case 1, 2, 3 -> choices.between(200, 1000);
            default -> switch (choices.below(8)) {
                case 0 -> 0;
                case 1 -> Math.min(near, 100);
                case 2 -> Math.min(near, 100) + choices.between(1, 4);
                case 3 -> choices.between(30, 130);
                default -> choices.between(1, 12);
            };
        };
        String content = switch (choices.below(11)) {
            case 0 -> literals.digits(length);
            case 1 -> " ".repeat(length);
            case 2 -> String.valueOf(choices.pick(choices.oneIn(2) ? "0 9-A" : MEANINGFUL)).repeat(length);
            case 3, 4 -> spelledNumber();
            case 5 -> characters(length, DIGITS + DIGITS + MEANINGFUL);
            case 6 -> characters(length, LETTERS + "        ");
            case 7 -> words(length);
            case 8, 9 -> storedNumber(Math.clamp(near, 1, MAX_DIGITS));
            default -> characters(length, LETTERS + DIGITS + SPECIAL);
        };
        return new Term.Text(content, choices.oneIn(3) ? '\'' : '"');
    }

    private String characters(int length, String from) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append(choices.pick(from));
        }
        return text.toString();
    }

    /** Short words with long gaps, so that a line often breaks inside a gap. */
    private String words(int length) {
        StringBuilder text = new StringBuilder();
        while (text.length() < length) {
            text.append(characters(choices.between(1, 5), LETTERS)).repeat(' ', choices.between(1, 15));
        }
        return text.substring(0, length);
    }

    /** What a negative item holds in storage, or what it would hold if some bytes were no digits. */
    private String storedNumber(int length) {
        String from = choices.pick(List.of("0", "0 ", DIGITS + " ", DIGITS + MEANINGFUL, MEANINGFUL));
        return characters(length - 1, from) + choices.pick("pppqrstuvwxy");
    }

    /** A number as a person would write it into a text, sometimes with a mistake in it. */
    private String spelledNumber() {
        StringBuilder text = new StringBuilder(" ".repeat(choices.below(3)));
        text.append(choices.pick(List.of("", "", "+", "-", "-"))).append(literals.digits(choices.below(6)));
        if (choices.oneIn(2)) {
            text.append('.').append(literals.digits(choices.below(4)));
        }
        text.repeat(' ', choices.below(3));
        if (!text.isEmpty() && choices.oneIn(3)) {
            text.insert(choices.below(text.length() + 1), choices.pick(" ,,.-+A0"));
        }
        return text.toString();
    }

    // Statements

    /**
     * The next statement, or a passage of several.
     *
     * @param depth how many phrases and branches the statement stands in
     * @param chain how many more statements are to be nested in each other from here on, if there is room
     */
    private List<SourceStatement> next(int depth, int chain) {
        if (chain == 0 && choices.oneIn(depth == 0 ? 5 : 8)) {
            Optional<List<SourceStatement>> flow = flow(depth);
            if (flow.isPresent()) {
                return flow.get();
            }
        }
        if (profile == Profile.RULES && chain == 0 && depth < MAX_DEPTH_OF_PASSAGES && evaluates < MAX_EVALUATES - 2
                && choices.below(100) < (depth == 0 ? 80 : 15)) {
            switch (choices.below(11)) {
                case 0 -> {
                    if (take(2 * MAX_LITERAL / BYTES_PER_STEP)) {
                        return List.of(tornLiterals(depth));
                    }
                }
                case 1 -> {
                    if (!items.isEmpty()) {
                        return moves(depth);
                    }
                }
                case 2, 3 -> {
                    Optional<List<SourceStatement>> passage =
                            take(LoopPassages.MOST_STEPS) ? passage(loopPassages, depth) : Optional.empty();
                    if (passage.isPresent()) {
                        return passage.get();
                    }
                }
                default -> {
                    Optional<List<SourceStatement>> passage = passage(passages, depth);
                    if (passage.isPresent()) {
                        return passage.get();
                    }
                }
            }
        }
        return List.of(statement(depth, chain));
    }

    /** A passage that fits, if one turns up. */
    private Optional<List<SourceStatement>> passage(PassageWriter from, int depth) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Optional<List<SourceStatement>> passage = read(from.passage(), depth);
            if (passage.isPresent()) {
                return passage;
            }
        }
        return Optional.empty();
    }

    /** The statements of a passage with a layout, or nothing if it is too long or would leave the subset. */
    private Optional<List<SourceStatement>> read(Optional<String> passage, int depth) {
        if (passage.isEmpty()) {
            return Optional.empty();
        }
        List<SourceStatement> statements = SourceReader.statements(passage.get(), conditionNames());
        int count = Statements.count(statements);
        if (count > remaining || !limits.allow(statements)) {
            return Optional.empty();
        }
        remaining -= count;
        return Optional.of(laidOut(statements, depth));
    }

    private Set<String> conditionNames() {
        Set<String> conditionNames = new HashSet<>();
        items.forEach(item -> item.conditionNames().forEach(name -> conditionNames.add(name.name())));
        return conditionNames;
    }

    private List<SourceStatement> laidOut(List<SourceStatement> statements, int depth) {
        List<SourceStatement> written = new ArrayList<>();
        for (SourceStatement statement : Statements.changed(
                statements, one -> Optional.of(withLooks(conditions.inOtherWords(one), one.period())))) {
            written.add(statement.with(depth == 0 && (statement.period() || period(depth)), statement.looks()));
        }
        return written;
    }

    /** The paragraphs of a passage with a layout, or nothing if it is too long or would leave the subset. */
    private Optional<List<SourceProcedure>> procedures(String passage, int mostStatements) {
        List<SourceProcedure> procedures = SourceReader.procedures(passage, conditionNames());
        List<SourceStatement> all =
                procedures.stream().flatMap(procedure -> procedure.statements().stream()).toList();
        if (Statements.count(all) > mostStatements || !limits.allow(all)) {
            return Optional.empty();
        }
        return Optional.of(procedures.stream()
                .map(procedure -> procedure.withStatements(laidOut(procedure.statements(), 0)))
                .toList());
    }

    // Loops, jumps and exits

    /** Takes steps from those that the part has left. Returns whether there are enough. */
    private boolean take(long steps) {
        if (steps * passes > stepsLeft) {
            return false;
        }
        stepsLeft -= steps * passes;
        return true;
    }

    /** A loop, a PERFORM or a jump with what it needs in front, or nothing if it does not fit here. */
    private Optional<List<SourceStatement>> flow(int depth) {
        return switch (choices.below(10)) {
            case 0, 1, 2 -> inlinePerform(depth);
            case 3, 4, 5, 6 -> perform(depth);
            case 7 -> depending(depth);
            default -> {
                if (depth == 0 && !choices.oneIn(8)) {
                    yield Optional.empty();
                }
                remaining--;
                yield Optional.of(List.of(depth == 0 || choices.oneIn(4) ? exit("", depth) : jump(depth)));
            }
        };
    }

    private Optional<List<SourceStatement>> inlinePerform(int depth) {
        Optional<LoopGenerator.Drawn> drawn = depth < MAX_DEPTH ? loops.inline() : Optional.empty();
        if (drawn.isEmpty()) {
            return Optional.empty();
        }
        LoopGenerator.Drawn loop = drawn.get();
        int first = loop.first().size();
        int room = remaining - 1 - loop.before().size() - first;
        long stepsPerPass = stepsLeft / passes / loop.passes() - STEPS_PER_PASS;
        int most = (int) Math.min(
                Math.min(choices.between(1, MOST_STATEMENTS_IN_LOOP), room),
                stepsPerPass / Outline.STEPS_PER_STATEMENT - first);
        if (most < 1
                || !take((long) loop.passes() * (Outline.STEPS_PER_STATEMENT * (most + first) + STEPS_PER_PASS))) {
            return Optional.empty();
        }
        remaining = most;
        long passesOutside = passes;
        passes *= loop.passes();
        openLoops++;
        List<SourceStatement> body = new ArrayList<>();
        loop.first().forEach(statement -> body.add(withLooks(statement, true)));
        if (!loop.items().isEmpty() && choices.oneIn(2)) {
            remaining--;
            body.add(display(loop.items().stream().<Term>map(Term.Item::new).toList(), "", depth + 1));
        }
        if (remaining > 0) {
            body.addAll(body(depth, 0));
        }
        openLoops--;
        passes = passesOutside;
        remaining += room - most;
        List<SourceStatement> statements = inFront(loop, depth);
        statements.add(withLooks(new InlinePerform(loop.loop(), body, false, List.of()), period(depth)));
        return Optional.of(statements);
    }

    private List<SourceStatement> inFront(LoopGenerator.Drawn loop, int depth) {
        List<SourceStatement> statements = new ArrayList<>();
        loop.before().forEach(statement -> statements.add(withLooks(statement, period(depth))));
        return statements;
    }

    private Optional<List<SourceStatement>> perform(int depth) {
        Optional<Outline.Range> range = outline.range(part, stepsLeft / Math.max(1, passes));
        Optional<LoopGenerator.Drawn> drawn =
                range.flatMap(one -> loops.ofRange(outline.parts().get(one.first()).counter()));
        if (drawn.isEmpty() || drawn.get().before().size() >= remaining
                || !take(drawn.get().passes() * (outline.steps(range.get()) + STEPS_PER_PASS))) {
            return Optional.empty();
        }
        LoopGenerator.Drawn loop = drawn.get();
        remaining -= 1 + loop.before().size();
        List<SourceStatement> statements = inFront(loop, depth);
        statements.add(perform(range.get(), loop.loop(), depth));
        return Optional.of(statements);
    }

    private SourceStatement perform(Outline.Range range, SourceLoop loop, int depth) {
        Optional<SourceProcedure.Name> last = range.last() == range.first()
                ? Optional.empty()
                : Optional.of(outline.name(range.last(), part));
        return withLooks(
                new Perform(
                        outline.name(range.first(), part), last, choices.pick(List.of("THRU", "THRU", "THROUGH")), loop,
                        false, List.of()),
                period(depth));
    }

    /** GO TO ... DEPENDING ON, mostly behind a MOVE of a number that is near those of the targets. */
    private Optional<List<SourceStatement>> depending(int depth) {
        List<SourceProcedure.Name> targets = new ArrayList<>();
        for (int i = choices.between(1, 4); i > 0; i--) {
            outline.target(part).ifPresent(target -> targets.add(outline.name(target, part)));
        }
        if (targets.isEmpty() || numbers.isEmpty()) {
            return Optional.empty();
        }
        SourceItem number = choices.pick(numbers);
        List<SourceStatement> statements = new ArrayList<>();
        if (remaining > 1 && number.picture().whole() > 0 && !choices.oneIn(4)) {
            remaining--;
            String value = choices.below(targets.size() + 2) + (choices.oneIn(3) ? "." + choices.between(1, 9) : "");
            statements.add(withLooks(
                    new Move(new Term.Number(value), List.of(number.name()), false, List.of()), period(depth)));
        }
        remaining--;
        String depending = choices.pick(List.of("DEPENDING ON", "DEPENDING ON", "DEPENDING"));
        statements.add(withLooks(
                new GoTo(goTo(), targets, depending, number.name(), false, List.of()), period(depth)));
        return Optional.of(statements);
    }

    private String goTo() {
        return choices.pick(List.of("GO TO", "GO TO", "GO"));
    }

    /** A statement behind which the run does not go on. */
    private SourceStatement jump(int depth) {
        if (openLoops > 0 && choices.below(3) < 2) {
            return exit(choices.oneIn(2) ? "PERFORM" : "PERFORM CYCLE", depth);
        }
        Optional<Integer> target = outline.target(part);
        if (target.isPresent() && choices.below(3) < 2) {
            return withLooks(
                    new GoTo(goTo(), List.of(outline.name(target.get(), part)), "", "", false, List.of()),
                    period(depth));
        }
        return exit(outline.parts().get(part).leavesSection() && choices.oneIn(3) ? "SECTION" : "PARAGRAPH", depth);
    }

    private SourceStatement exit(String what, int depth) {
        return withLooks(new Exit(what, false, List.of()), period(depth));
    }

    private SourceStatement withLooks(SourceStatement statement, boolean period) {
        return statement.with(period, layout.looksFor(statement));
    }

    /**
     * @param depth how many phrases and branches the statement stands in
     * @param chain how many more statements are to be nested in each other from here on, if there is room
     */
    private SourceStatement statement(int depth, int chain) {
        remaining--;
        if (choices.oneIn(depth == 0 ? 80 : 15)) {
            return new SourceStatement.Continue(period(depth), layout.looks(2));
        }
        int kind = choices.below(100);
        if (items.isEmpty() || chain == 0 && kind < 25) {
            return display(depth);
        }
        // In a phrase or branch that may not run, it does less harm.
        boolean mayStop = chain == 0 && (profile == Profile.RULES || depth > 0 && choices.oneIn(10));
        if (mayStop && choices.oneIn(depth == 0 ? 150 : 25)) {
            return stop(depth);
        }
        // A branch needs a statement.
        if (depth < MAX_DEPTH && remaining > 0 && (chain > 0 ? choices.oneIn(2) : kind < 45)) {
            return evaluates < MAX_EVALUATES && choices.oneIn(3) ? evaluate(depth, chain) : choice(depth, chain);
        }
        if (!numbers.isEmpty() && (chain > 0 || kind < 72)) {
            return arithmetic(depth, chain);
        }
        return choices.oneIn(8) ? set(depth) : move(depth);
    }

    /** Inside a phrase or branch there is no period. */
    private boolean period(int depth) {
        return depth > 0 || !choices.oneIn(6);
    }

    /** An item, often the one used last. */
    private SourceItem anItem() {
        if (recent == null || !choices.oneIn(3)) {
            recent = choices.pick(items);
        }
        return recent;
    }

    private SourceItem aNumber() {
        if (recent == null || recent.picture().text() || !choices.oneIn(3)) {
            recent = choices.pick(numbers);
        }
        return recent;
    }

    private Display display(int depth) {
        List<Term> operands = new ArrayList<>();
        for (int i = choices.oneIn(3) ? choices.between(2, 6) : 1; i > 0; i--) {
            operands.add(switch (items.isEmpty() ? choices.below(2) : choices.below(6)) {
                case 0 -> text(8);
                case 1 -> literals.near(
                        choices.oneIn(2) ? Picture.plainNumber(3, 2, true) : Picture.plainNumber(1, 0, true),
                        true,
                        true);
                default -> new Term.Item(anItem().name());
            });
        }
        int length = operands.stream().mapToInt(this::length).sum();
        if (!take(length / BYTES_PER_STEP)) {
            operands = List.of(new Term.Number(String.valueOf(choices.below(10))));
        }
        String advancing = choices.oneIn(6) ? choices.pick(List.of("NO ADVANCING", "WITH NO ADVANCING")) : "";
        return display(operands, advancing, depth);
    }

    /** About as many bytes as it takes to display the operand. */
    private int length(Term operand) {
        return switch (operand) {
            case Term.Text text -> text.value().length();
            case Term.Item(String name) -> items.stream()
                    .filter(item -> item.name().equals(name))
                    .mapToInt(item -> item.picture().length())
                    .sum();
            case Term.Number number -> number.written().length();
            case Term.Figurative constant -> 1;
        };
    }

    private Display display(List<Term> operands, String advancing, int depth) {
        return new Display(operands, advancing, period(depth), layout.looks(operands.size() + 5));
    }

    /** Two literals that do not fit on their lines and go on in different ways. */
    private Display tornLiterals(int depth) {
        remaining--;
        List<Integer> ways = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        List<Term> operands = new ArrayList<>();
        List<Look> looks = new ArrayList<>(layout.looks(1));
        if (looks.isEmpty()) {
            looks.add(Look.PLAIN);
        }
        for (int i = 0; i < 2; i++) {
            int way = ways.remove(choices.below(ways.size()));
            String content = switch (way) {
                // Wherever such a line ends, there are spaces in front.
                case 0, 1 -> characters(choices.between(1, 5), LETTERS) + " ".repeat(choices.between(65, 80))
                        + characters(choices.between(1, 5), LETTERS);
                case 2 -> characters(MAX_LITERAL, LETTERS + DIGITS + " ");
                default -> characters(choices.between(60, 75), LETTERS);
            };
            operands.add(new Term.Text(content, choices.oneIn(3) ? '\'' : '"'));
            looks.add(layout.torn(way == 3 ? 71 : choices.between(8, way == 4 ? 11 : 14), way == 0));
        }
        looks.addAll(layout.looks(4));
        return new Display(operands, "", period(depth), looks);
    }

    private Stop stop(int depth) {
        return new Stop(period(depth), layout.looks(3));
    }

    /** Some moves between any items. There are more ways to pair a sender with a receiver than the passages have. */
    private List<SourceStatement> moves(int depth) {
        List<SourceStatement> moves = new ArrayList<>();
        for (int i = Math.min(remaining, choices.between(2, 5)); i > 0; i--) {
            remaining--;
            moves.add(move(depth));
        }
        return moves;
    }

    private SourceStatement move(int depth) {
        SourceItem first = anItem();
        Term sender;
        boolean toTextAllowed = true;
        boolean toNumberAllowed = true;
        switch (choices.below(10)) {
            case 0 -> {
                Term.Figurative constant = figurative(first.picture().text());
                toNumberAllowed = !constant.isSpace();
                sender = constant;
            }
            case 1, 2 -> sender = text(first.picture().length());
            case 3, 4 -> {
                Term.Number number = literals.near(first.picture(), true, !first.picture().text());
                toTextAllowed = !number.hasDecimals();
                sender = number;
            }
            default -> {
                SourceItem from = anItem();
                toTextAllowed = from.picture().scale() == 0;
                sender = new Term.Item(from.name());
            }
        }
        List<String> receivers = new ArrayList<>();
        int wanted = choices.oneIn(4) ? choices.between(2, 5) : 1;
        for (int attempt = 0; attempt < 12 && receivers.size() < wanted; attempt++) {
            SourceItem receiver = attempt == 0 ? first : choices.pick(items);
            if (receiver.picture().text() ? toTextAllowed : toNumberAllowed) {
                receivers.add(receiver.name());
                recent = receiver;
            }
        }
        if (receivers.isEmpty()) {
            // Every item with decimal places can go to itself.
            receivers.add(((Term.Item) sender).name());
        }
        if (!limits.allowMove(sender, receivers)) {
            return display(depth);
        }
        return new Move(sender, receivers, period(depth), layout.looks(receivers.size() + 5));
    }

    private SourceStatement arithmetic(int depth, int chain) {
        Optional<Arithmetic> drawn = calculations.arithmetic(aNumber());
        if (drawn.isEmpty()) {
            return display(depth);
        }
        int links = links(depth, chain);
        Arithmetic statement = drawn.get().withPhrases(phrases(depth, links));
        boolean endWord = choices.oneIn(statement.phrases().isEmpty() ? 6 : 2);
        return withLooks(
                new Arithmetic(
                        statement.calculation(), statement.receivers(), statement.phrases(), endWord, false, List.of()),
                period(depth));
    }

    private List<Phrase> phrases(int depth, int chain) {
        List<Phrase> phrases = new ArrayList<>();
        if (depth == MAX_DEPTH || chain == 0 && choices.below(5) < 3) {
            return phrases;
        }
        boolean negated = choices.oneIn(2);
        for (int i = choices.oneIn(3) ? 2 : 1; i > 0 && remaining > 0; i--) {
            phrases.add(new Phrase(negated, choices.oneIn(2), body(depth, chain)));
            negated = !negated;
        }
        return phrases;
    }

    /** Now and then a statement at the top starts a long chain, but nobody writes one into a real program. */
    private int links(int depth, int chain) {
        boolean starts = profile == Profile.RULES && depth == 0 && choices.oneIn(10);
        return starts ? choices.between(3, MAX_DEPTH - 1) : chain;
    }

    /** The statements of a phrase or branch: one, and sometimes more. */
    private List<SourceStatement> body(int depth, int chain) {
        List<SourceStatement> statements = new ArrayList<>();
        do {
            statements.addAll(next(depth + 1, statements.isEmpty() ? Math.max(0, chain - 1) : 0));
        } while (remaining > 0 && choices.oneIn(3));
        return statements;
    }

    /** The statements of a branch that need not be there. */
    private List<SourceStatement> maybeBody(int depth, int chain) {
        return remaining > 0 && choices.oneIn(2) ? body(depth, chain) : List.of();
    }

    private SourceStatement choice(int depth, int chain) {
        int links = links(depth, chain);
        SourceCondition condition = conditions.condition();
        // Only one branch goes on with the chain.
        boolean first = choices.oneIn(2);
        If choice = new If(
                condition,
                choices.oneIn(3),
                body(depth, first ? links : 0),
                maybeBody(depth, first ? 0 : links),
                choices.oneIn(2),
                false,
                List.of());
        return withLooks(choice, period(depth));
    }

    private SourceStatement evaluate(int depth, int chain) {
        int links = links(depth, chain);
        List<Selection> subjects = conditions.subjects();
        evaluates++;
        List<When> whens = new ArrayList<>();
        int wanted = choices.between(1, 4);
        do {
            List<List<Selection>> alternatives = new ArrayList<>();
            for (int i = choices.oneIn(4) ? choices.between(2, 3) : 1; i > 0; i--) {
                alternatives.add(conditions.objects(subjects));
            }
            whens.add(new When(alternatives, body(depth, whens.isEmpty() ? links : 0)));
        } while (whens.size() < wanted && remaining > 0);
        List<SourceStatement> other = maybeBody(depth, 0);
        evaluates--;
        return withLooks(new Evaluate(subjects, whens, other, choices.oneIn(2), false, List.of()), period(depth));
    }

    /** SET for names whose values can be moved to their items. If there is none, it becomes a MOVE. */
    private SourceStatement set(int depth) {
        List<Setting> settings = new ArrayList<>();
        int tokens = 2;
        for (int i = choices.oneIn(5) ? 2 : 1; i > 0; i--) {
            boolean value = choices.below(3) < 2;
            List<String> set = new ArrayList<>();
            for (int j = choices.oneIn(4) ? choices.between(2, 3) : 1; j > 0; j--) {
                conditionNameToSet(value).ifPresent(set::add);
            }
            if (!set.isEmpty()) {
                settings.add(new Setting(set, value));
                tokens += set.size() + 2;
            }
        }
        return settings.isEmpty()
                ? move(depth)
                : new SourceStatement.Set(settings, period(depth), layout.looks(tokens));
    }

    private Optional<String> conditionNameToSet(boolean value) {
        SourceItem item = anItem();
        for (int attempt = 0; attempt < 10 && item.conditionNames().isEmpty(); attempt++) {
            item = choices.pick(items);
        }
        if (item.conditionNames().isEmpty()) {
            return Optional.empty();
        }
        SourceConditionName name = choices.pick(item.conditionNames());
        Optional<Term> moved = value ? Optional.of(name.values().getFirst().low()) : name.whenFalse();
        if (moved.isEmpty() || !compiles(moved.get(), item.picture())
                || !limits.allowMove(moved.get(), List.of(item.name()))) {
            return Optional.empty();
        }
        recent = item;
        return Optional.of(name.name());
    }

    /** Whether GnuCOBOL compiles a MOVE of a literal to an item with this picture. */
    private static boolean compiles(Term literal, Picture to) {
        return switch (literal) {
            case Term.Number number -> !to.text() || !number.hasDecimals();
            case Term.Figurative constant -> to.text() || !constant.isSpace();
            default -> true;
        };
    }
}
