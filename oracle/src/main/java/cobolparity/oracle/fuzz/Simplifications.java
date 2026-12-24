package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.SourceConditionName.Range;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceItem.Wording;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.Statements;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The ways to make a program simpler. Each one lists the programs to try for a given program, the most
 * promising first, always in the same order. Some of them are not smaller or not in the subset. The
 * shrinker sorts those out.
 */
final class Simplifications {
    /** In the order in which they are used: first what removes most, last what is only about looks. */
    static final List<Function<SourceProgram, List<SourceProgram>>> ALL = List.of(
            program -> List.of(program.withPlainLayout()),
            SimplerProcedures::fewer,
            Simplifications::fewerStatements,
            Simplifications::fewerItems,
            SimplerRecords::fewerLevels,
            SimplerRecords::fewerOccurrences,
            SimplerRecords::fewerRedefinitions,
            SimplerRecords::plainerReferences,
            Simplifications::fewerConditionNames,
            Simplifications::fewerTerms,
            Simplifications::shorterLiterals,
            Simplifications::smallerPictures,
            Simplifications::shorterNames,
            Simplifications::plainerWording,
            Simplifications::plainerLayout);

    private static final int ASPECTS_OF_A_LOOK = 10;

    private Simplifications() {}

    /** The first one is a STOP RUN and nothing else, for a difference that needs no statement. */
    private static List<SourceProgram> fewerStatements(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>(withOtherLists(program, statements ->
                Part.allOf(statements.size()).stream().map(part -> part.removedFrom(statements)).toList()));
        candidates.addAll(withOtherStatements(program, SimplerStatements::takenApart));
        return candidates;
    }

    /**
     * One program for each way to put another list in the place of the statements in front of the first header, or of
     * those behind one.
     */
    private static List<SourceProgram> withOtherLists(
            SourceProgram program, Function<List<SourceStatement>, List<List<SourceStatement>>> others) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<SourceStatement> other : others.apply(program.statements())) {
            candidates.add(program.withStatements(neverNothing(program, other)));
        }
        for (int i = 0; i < program.procedures().size(); i++) {
            SourceProcedure procedure = program.procedures().get(i);
            for (List<SourceStatement> other : others.apply(procedure.statements())) {
                candidates.add(program.withProcedures(
                        SimplerFormulas.with(program.procedures(), i, procedure.withStatements(other))));
            }
        }
        return candidates;
    }

    /** Without any paragraph there has to be a statement, so it is a STOP RUN if none is left. */
    static List<SourceStatement> neverNothing(SourceProgram program, List<SourceStatement> statements) {
        return statements.isEmpty() && program.procedures().isEmpty()
                ? List.of(new Stop(true, List.of()))
                : statements;
    }

    /** One program for each way to put other statements in the place of a statement. */
    private static List<SourceProgram> withOtherStatements(
            SourceProgram program, Function<SourceStatement, List<List<SourceStatement>>> others) {
        return withOtherLists(program, statements -> SimplerStatements.variants(statements, others));
    }

    /** One program for each way to put one other statement in the place of a statement. */
    private static List<SourceProgram> withOtherStatement(
            SourceProgram program, Function<SourceStatement, List<SourceStatement>> others) {
        return withOtherStatements(program, statement -> others.apply(statement).stream().map(List::of).toList());
    }

    /**
     * Without some items: first without everything that mentions them, then with a number where one is used, and
     * at last with the item next to it in its place.
     */
    static List<SourceProgram> fewerItems(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (Part part : Part.allOf(program.items().size())) {
            List<String> names = IntStream.range(part.from(), part.to())
                    .mapToObj(i -> ItemTree.qualifiedNames(program.items(), List.of(i)))
                    .flatMap(List::stream)
                    .toList();
            candidates.add(withoutItems(program.withItems(part.removedFrom(program.items())), names));
        }
        for (int i = 0; i < program.items().size(); i++) {
            SourceItem item = program.items().get(i);
            Term number = item.value().filter(Term.Number.class::isInstance).orElse(new Term.Number("1"));
            candidates.add(withoutItem(program, i, number, item.name()));
        }
        for (int i = 1; i < program.items().size(); i++) {
            String first = program.items().get(i - 1).name();
            String second = program.items().get(i).name();
            candidates.add(withoutItem(program, i, new Term.Item(first), first));
            candidates.add(withoutItem(program, i - 1, new Term.Item(second), second));
        }
        return candidates;
    }

    /** Without one item, with {@code term} where it is used and {@code receiver} where it gets something. */
    private static SourceProgram withoutItem(SourceProgram program, int index, Term term, String receiver) {
        String name = program.items().get(index).name();
        SourceProgram without = withEachStatement(
                program.withItems(new Part(index, index + 1).removedFrom(program.items())),
                statement -> SimplerStatements.replaced(
                        statement,
                        used -> used.equals(new Term.Item(name)) ? term : used,
                        used -> used.equals(name) ? receiver : used));
        // Statements that still mention the item go with it.
        return withoutItems(without, ItemTree.qualifiedNames(program.items(), List.of(index)));
    }

    private static SourceProgram withEachStatement(SourceProgram program, UnaryOperator<SourceStatement> change) {
        return program.withChangedStatements(statement -> Optional.of(change.apply(statement)));
    }

    /**
     * Without a condition name: first without everything that mentions it, then with a comparison where it stands.
     * After that, with fewer values.
     */
    private static List<SourceProgram> fewerConditionNames(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(program.items())) {
            SourceItem item = ItemTree.at(program.items(), path);
            for (int j = 0; j < item.conditionNames().size(); j++) {
                SourceConditionName name = item.conditionNames().get(j);
                SourceItem without =
                        item.withConditionNames(new Part(j, j + 1).removedFrom(item.conditionNames()));
                List<String> gone = List.of(ItemTree.qualifiedConditionName(program.items(), path, name.name()));
                candidates.add(withoutItems(withItem(program, path, without), gone));
                SourceCondition comparison = new SourceCondition.Relation(
                        Optional.of(new Formula.Value(new Term.Item(item.name()))),
                        "=",
                        new Formula.Value(name.values().getFirst().low()));
                SourceProgram compared = withEachStatement(withItem(program, path, without), statement ->
                        SimplerStatements.withCondition(statement, name.name(), comparison));
                candidates.add(withoutItems(compared, gone));
                for (SourceConditionName less : withFewerValues(name)) {
                    candidates.add(withItem(program, path, withConditionName(item, j, less)));
                }
            }
        }
        return candidates;
    }

    private static List<SourceConditionName> withFewerValues(SourceConditionName name) {
        List<SourceConditionName> others = new ArrayList<>();
        for (Part part : Part.allOf(name.values().size())) {
            List<Range> rest = part.removedFrom(name.values());
            if (!rest.isEmpty()) {
                others.add(withValues(name, rest, name.whenFalse()));
            }
        }
        for (int i = 0; i < name.values().size(); i++) {
            Range range = name.values().get(i);
            for (Term end : range.high().map(high -> List.of(range.low(), high)).orElse(List.of())) {
                Range single = new Range(end, Optional.empty());
                others.add(withValues(name, SimplerFormulas.with(name.values(), i, single), name.whenFalse()));
            }
        }
        others.add(withValues(name, name.values(), Optional.empty()));
        return others;
    }

    private static SourceConditionName withValues(
            SourceConditionName name, List<Range> values, Optional<Term> whenFalse) {
        return new SourceConditionName(name.name(), values, whenFalse, name.wording(), name.looks());
    }

    private static SourceItem withConditionName(SourceItem item, int index, SourceConditionName name) {
        return item.withConditionNames(SimplerFormulas.with(item.conditionNames(), index, name));
    }

    /** Without everything in the statements that mentions an item or condition name. */
    private static SourceProgram withoutItems(SourceProgram program, List<String> names) {
        return program.withEachList(statements -> neverNothing(program, Statements.changed(
                statements, statement -> SimplerStatements.withoutItems(statement, names))));
    }

    /** Fewer operands and receivers, and items without a value. */
    private static List<SourceProgram> fewerTerms(SourceProgram program) {
        List<SourceProgram> candidates =
                new ArrayList<>(withOtherStatement(program, SimplerStatements::withFewerTerms));
        for (List<Integer> path : ItemTree.paths(program.items())) {
            candidates.add(withItem(program, path, withValue(ItemTree.at(program.items(), path), Optional.empty())));
        }
        return candidates;
    }

    private static List<SourceProgram> shorterLiterals(SourceProgram program) {
        return withOtherTerms(program, Simplifications::shorter);
    }

    private static List<Term> shorter(Term term) {
        return switch (term) {
            case Term.Text text -> Part.allOf(text.content().length()).stream()
                    .map(part -> part.removedFrom(text.content()))
                    .filter(content -> !content.isEmpty())
                    .<Term>map(content -> new Term.Text(content, text.quote()))
                    .toList();
            case Term.Number number -> Part.allOf(number.written().length()).stream()
                    .map(part -> part.removedFrom(number.written()))
                    .filter(written -> written.matches("[+-]?[0-9]+(\\.[0-9]+)?|[+-]?\\.[0-9]+"))
                    .<Term>map(Term.Number::new)
                    .toList();
            case Term.Figurative constant -> List.of(new Term.Figurative(constant.isSpace() ? "SPACE" : "ZERO"));
            case Term.Item item -> List.of();
        };
    }

    /** One program for each other way to write a term, wherever the term stands. */
    private static List<SourceProgram> withOtherTerms(SourceProgram program, Function<Term, List<Term>> others) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(program.items())) {
            SourceItem item = ItemTree.at(program.items(), path);
            for (Term value : item.value().map(others).orElse(List.of())) {
                candidates.add(withItem(program, path, withValue(item, Optional.of(value))));
            }
            for (int j = 0; j < item.conditionNames().size(); j++) {
                for (SourceConditionName name : withOtherValues(item.conditionNames().get(j), others)) {
                    candidates.add(withItem(program, path, withConditionName(item, j, name)));
                }
            }
        }
        candidates.addAll(withOtherStatement(
                program, statement -> SimplerStatements.withOtherTerms(statement, others)));
        return candidates;
    }

    private static List<SourceConditionName> withOtherValues(
            SourceConditionName name, Function<Term, List<Term>> others) {
        List<SourceConditionName> variants = new ArrayList<>();
        for (int i = 0; i < name.values().size(); i++) {
            Range range = name.values().get(i);
            List<Range> ranges = new ArrayList<>();
            others.apply(range.low()).forEach(low -> ranges.add(new Range(low, range.high())));
            range.high().map(others).orElse(List.of())
                    .forEach(high -> ranges.add(new Range(range.low(), Optional.of(high))));
            for (Range other : ranges) {
                variants.add(withValues(name, SimplerFormulas.with(name.values(), i, other), name.whenFalse()));
            }
        }
        for (Term whenFalse : name.whenFalse().map(others).orElse(List.of())) {
            variants.add(withValues(name, name.values(), Optional.of(whenFalse)));
        }
        return variants;
    }

    private static List<SourceProgram> smallerPictures(SourceProgram program) {
        List<UnaryOperator<Picture>> steps = List.of(
                picture -> withDigits(picture, 0, picture.scale()),
                picture -> withDigits(picture, picture.whole(), 0),
                picture -> withDigits(picture, picture.whole() + picture.scale(), 0),
                picture -> withDigits(picture, picture.whole() / 2, picture.scale()),
                picture -> withDigits(picture, picture.whole(), picture.scale() / 2),
                picture -> withDigits(picture, picture.whole() - 1, picture.scale()),
                picture -> withDigits(picture, picture.whole(), picture.scale() - 1),
                picture -> new Picture(
                        picture.text(), picture.whole(), picture.scale(), false, picture.idlePoint(), picture.form()),
                picture -> new Picture(
                        picture.text(), picture.whole(), picture.scale(), picture.signed(), false, picture.form()));
        return withOtherItems(program, steps.stream()
                .<UnaryOperator<SourceItem>>map(step -> item -> withPicture(item, step))
                .toList());
    }

    /** The picture with another length, or as it is if nothing would be left of it. */
    private static Picture withDigits(Picture picture, int whole, int scale) {
        if (whole < 0 || scale < 0 || whole + scale == 0) {
            return picture;
        }
        return new Picture(picture.text(), whole, scale, picture.signed(), picture.idlePoint(), picture.form());
    }

    /**
     * Each name of an item or condition name, in the order in which they first appear, with the plainest name for it:
     * A, B and so on for items, N0, N1 and so on for condition names.
     */
    static List<Map.Entry<String, String>> plainNames(List<SourceItem> items) {
        List<String> itemNames = new ArrayList<>();
        List<String> conditionNames = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(items)) {
            SourceItem item = ItemTree.at(items, path);
            if (item.isNamed() && !itemNames.contains(item.name())) {
                itemNames.add(item.name());
            }
            item.conditionNames().stream()
                    .map(SourceConditionName::name)
                    .filter(name -> !conditionNames.contains(name))
                    .forEach(conditionNames::add);
        }
        List<Map.Entry<String, String>> plain = new ArrayList<>();
        for (int i = 0; i < itemNames.size(); i++) {
            plain.add(Map.entry(itemNames.get(i), (char) ('A' + i % 26) + (i < 26 ? "" : String.valueOf(i / 26))));
        }
        for (int i = 0; i < conditionNames.size(); i++) {
            plain.add(Map.entry(conditionNames.get(i), "N" + i));
        }
        return plain;
    }

    static List<SourceProgram> shorterNames(SourceProgram program) {
        List<Map.Entry<String, String>> plain = plainNames(program.items());
        List<String> old = plain.stream().map(Map.Entry::getKey).toList();
        List<String> shorter = plain.stream().map(Map.Entry::getValue).toList();
        List<SourceProgram> candidates = new ArrayList<>();
        SourceProgram allRenamed = program;
        for (int i = 0; i < old.size(); i++) {
            allRenamed = renamed(allRenamed, old.get(i), shorter.get(i));
        }
        candidates.add(allRenamed);
        for (int i = 0; i < old.size(); i++) {
            candidates.add(renamed(program, old.get(i), shorter.get(i)));
        }
        candidates.addAll(SimplerProcedures.withShorterNames(program, ItemTree.names(program.items())));
        candidates.add(program.withName("SMALL"));
        return candidates;
    }

    /**
     * The program with another name for an item or condition name, or as it is if that name is taken. Items in
     * several groups can have the name, and all of them get the new one.
     */
    private static SourceProgram renamed(SourceProgram program, String old, String name) {
        if (isTaken(program, name)) {
            return program;
        }
        UnaryOperator<String> rename = used -> used.equals(old) ? name : used;
        List<SourceItem> items = ItemTree.changed(program.items(), item -> item
                .withName(rename.apply(item.name()))
                .withRedefines(item.redefines().map(rename))
                .withConditionNames(item.conditionNames().stream()
                        .map(condition -> new SourceConditionName(rename.apply(condition.name()), condition.values(),
                                condition.whenFalse(), condition.wording(), condition.looks()))
                        .toList()));
        return SimplerRecords.withReferences(program.withItems(items), written -> Reference.renamed(written, rename));
    }

    private static boolean isTaken(SourceProgram program, String name) {
        return ItemTree.names(program.items()).contains(name)
                || program.procedures().stream().anyMatch(procedure -> procedure.name().equals(name));
    }

    static List<SourceProgram> plainerWording(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>(withOtherItems(program, List.of(
                item -> plainLevel(withWording(withPicture(item, Simplifications::counted), Wording.PLAIN)),
                Simplifications::plainLevel,
                item -> withPicture(item, Simplifications::counted),
                item -> withWording(item, new Wording(
                        0, item.wording().picture(), item.wording().value(), item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), "PIC", item.wording().value(), item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), item.wording().picture(), "VALUE", item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), item.wording().picture(), item.wording().value(), "")),
                item -> item.withConditionNames(item.conditionNames().stream()
                        .map(name -> new SourceConditionName(
                                name.name(),
                                name.values(),
                                name.whenFalse(),
                                SourceConditionName.Wording.PLAIN,
                                name.looks()))
                        .toList()))));
        candidates.addAll(withOtherTerms(program, term ->
                term instanceof Term.Text text ? List.of(new Term.Text(text.content(), '"')) : List.of()));
        candidates.add(withEachStatement(program, SimplerStatements::plain));
        candidates.addAll(withOtherStatement(program, statement -> List.of(SimplerStatements.plain(statement))));
        candidates.add(program.withEmptyData(EmptyData.NOTHING));
        return candidates;
    }

    private static Picture counted(Picture picture) {
        return new Picture(
                picture.text(),
                picture.whole(),
                picture.scale(),
                picture.signed(),
                picture.idlePoint(),
                Picture.Form.COUNTED);
    }

    /** For a difference that needs some of the layout: plain for fewer and fewer of the tokens. */
    private static List<SourceProgram> plainerLayout(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (Part part : Part.allOf(program.linesAtEnd().size())) {
            candidates.add(program.withLooks(
                    program.openingLooks(), program.procedureLooks(), part.removedFrom(program.linesAtEnd())));
        }
        List<Look> looks = looks(program);
        for (Part part : Part.allOf(looks.size())) {
            List<Look> plainer = new ArrayList<>(looks);
            plainer.subList(part.from(), part.to()).replaceAll(look -> Look.PLAIN);
            candidates.add(withLooks(program, plainer));
        }
        for (int i = 0; i < looks.size(); i++) {
            for (int aspect = 0; aspect < ASPECTS_OF_A_LOOK; aspect++) {
                List<Look> plainer = new ArrayList<>(looks);
                plainer.set(i, plainer(looks.get(i), aspect));
                candidates.add(withLooks(program, plainer));
            }
        }
        return candidates;
    }

    /** The look with one of its aspects plain. */
    private static Look plainer(Look look, int aspect) {
        Look plain = Look.PLAIN;
        return new Look(
                (aspect == 0 ? plain : look).column(),
                (aspect == 1 ? plain : look).extraSpaces(),
                (aspect == 2 ? plain : look).tight(),
                (aspect == 3 ? plain : look).letters(),
                (aspect == 4 ? plain : look).runsOn(),
                (aspect == 5 ? plain : look).continuationColumn(),
                (aspect == 6 ? plain : look).dropsSpaces(),
                (aspect == 7 ? plain : look).linesBefore(),
                (aspect == 8 ? plain : look).sequence(),
                (aspect == 9 ? plain : look).beyond());
    }

    /** All looks of the program, in the order of the source. */
    private static List<Look> looks(SourceProgram program) {
        List<Look> looks = new ArrayList<>(program.openingLooks());
        addLooks(program.items(), looks);
        looks.addAll(program.procedureLooks());
        Statements.visit(program.statements(), statement -> looks.addAll(statement.looks()));
        for (SourceProcedure procedure : program.procedures()) {
            looks.addAll(procedure.looks());
            Statements.visit(procedure.statements(), statement -> looks.addAll(statement.looks()));
        }
        return looks;
    }

    /** The reverse of {@link #looks}. */
    private static SourceProgram withLooks(SourceProgram program, List<Look> looks) {
        Iterator<Look> next = looks.iterator();
        List<Look> opening = next(next, program.openingLooks().size());
        List<SourceItem> items = itemsWithLooks(program.items(), next);
        List<Look> division = next(next, program.procedureLooks().size());
        List<SourceStatement> statements = withLooks(program.statements(), next);
        List<SourceProcedure> procedures = new ArrayList<>();
        for (SourceProcedure procedure : program.procedures()) {
            SourceProcedure changed = procedure.withLooks(next(next, procedure.looks().size()));
            procedures.add(changed.withStatements(withLooks(procedure.statements(), next)));
        }
        return program.withItems(items)
                .withStatements(statements)
                .withProcedures(procedures)
                .withLooks(opening, division, program.linesAtEnd());
    }

    /** The looks of the items, each one followed by those of its condition names and of the items below it. */
    private static void addLooks(List<SourceItem> items, List<Look> looks) {
        for (SourceItem item : items) {
            looks.addAll(item.looks());
            item.conditionNames().forEach(name -> looks.addAll(name.looks()));
            addLooks(item.items(), looks);
        }
    }

    private static List<SourceItem> itemsWithLooks(List<SourceItem> items, Iterator<Look> looks) {
        List<SourceItem> changed = new ArrayList<>();
        for (SourceItem item : items) {
            SourceItem own = item.withLooks(next(looks, item.looks().size()));
            List<SourceConditionName> names = new ArrayList<>();
            for (SourceConditionName name : item.conditionNames()) {
                names.add(name.withLooks(next(looks, name.looks().size())));
            }
            changed.add(own.withConditionNames(names).withItems(itemsWithLooks(item.items(), looks)));
        }
        return changed;
    }

    private static List<SourceStatement> withLooks(List<SourceStatement> statements, Iterator<Look> looks) {
        return Statements.changed(statements, statement ->
                Optional.of(statement.with(statement.period(), next(looks, statement.looks().size()))));
    }

    private static List<Look> next(Iterator<Look> looks, int count) {
        List<Look> next = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            next.add(looks.next());
        }
        return next;
    }

    /** Each step for all items at once, because a difference can need two that are alike, then for each. */
    private static List<SourceProgram> withOtherItems(SourceProgram program, List<UnaryOperator<SourceItem>> steps) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (UnaryOperator<SourceItem> step : steps) {
            candidates.add(program.withItems(ItemTree.changed(program.items(), step)));
        }
        for (List<Integer> path : ItemTree.paths(program.items())) {
            for (UnaryOperator<SourceItem> step : steps) {
                candidates.add(withItem(program, path, step.apply(ItemTree.at(program.items(), path))));
            }
        }
        return candidates;
    }

    private static SourceProgram withItem(SourceProgram program, List<Integer> path, SourceItem item) {
        return program.withItems(ItemTree.with(program.items(), path, item));
    }

    private static SourceItem plainLevel(SourceItem item) {
        return item.withLevel(ProgramSize.plainLevel(item.level()));
    }

    private static SourceItem withValue(SourceItem item, Optional<Term> value) {
        return item.withValue(value);
    }

    /** The item with another picture, or as it is if it is a group. */
    private static SourceItem withPicture(SourceItem item, UnaryOperator<Picture> change) {
        return item.pictureClause().map(picture -> item.withPicture(change.apply(picture))).orElse(item);
    }

    private static SourceItem withWording(SourceItem item, Wording wording) {
        return item.withWording(wording);
    }
}
