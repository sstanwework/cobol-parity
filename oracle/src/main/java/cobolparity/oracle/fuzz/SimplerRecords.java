package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceItem.Occurs;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.Statements;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/** Simpler records: fewer levels, occurrences and redefinitions, and plainer references. */
final class SimplerRecords {
    private SimplerRecords() {}

    /**
     * Without some of the items below a group, with everything that mentions them, then each group that is not a
     * table with the items below it in its place, then each group with one of them in its place.
     */
    static List<SourceProgram> fewerLevels(SourceProgram program) {
        List<SourceItem> items = program.items();
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(items)) {
            SourceItem group = ItemTree.at(items, path);
            for (Part part : Part.allOf(group.items().size())) {
                if (part.to() - part.from() == group.items().size()) {
                    // A group needs an item below it.
                    continue;
                }
                List<String> gone = IntStream.range(part.from(), part.to())
                        .mapToObj(i -> ItemTree.qualifiedNames(items, below(path, i)))
                        .flatMap(List::stream)
                        .toList();
                SourceItem fewer = group.withItems(part.removedFrom(group.items()));
                candidates.add(withoutNames(program.withItems(ItemTree.with(items, path, fewer)), gone));
            }
        }
        for (List<Integer> path : ItemTree.paths(items)) {
            flattened(program, path).ifPresent(candidates::add);
        }
        for (List<Integer> path : ItemTree.paths(items)) {
            candidates.addAll(inPlaceOfTheGroup(program, path));
        }
        return candidates;
    }

    /**
     * Each item right below a named group, if it is neither a group nor a table, in the place of the group, with its
     * name, level, REDEFINES and OCCURS. References to anything below the group name the group instead, or keep the
     * name of a condition name of that item, and lose the qualifiers that are gone. What mentions the condition names
     * of the group or of the other items below it goes. So a statement that names the group itself can stay.
     */
    private static List<SourceProgram> inPlaceOfTheGroup(SourceProgram program, List<Integer> path) {
        List<SourceItem> items = program.items();
        SourceItem group = ItemTree.at(items, path);
        List<SourceProgram> candidates = new ArrayList<>();
        if (!group.isGroup() || !group.isNamed()) {
            return candidates;
        }
        for (int i = 0; i < group.items().size(); i++) {
            SourceItem item = group.items().get(i);
            if (item.isGroup() || item.occurs().isPresent()) {
                continue;
            }
            List<Integer> kept = below(path, i);
            SourceItem single = item.withName(group.name())
                    .withLevel(group.level())
                    .withRedefines(group.redefines())
                    .withOccurs(group.occurs());
            List<String> gone = ItemTree.paths(items).stream()
                    .filter(other -> isWithin(other, path) && !other.equals(kept))
                    .flatMap(other -> ItemTree.at(items, other).conditionNames().stream()
                            .map(name -> ItemTree.qualifiedConditionName(items, other, name.name())))
                    .toList();
            SourceProgram fewer = withoutNames(program.withItems(ItemTree.with(items, path, single)), gone);
            candidates.add(withReferences(fewer, written -> namingTheGroup(items, path, written)));
        }
        return candidates;
    }

    /** A reference to something below the group at the path as a reference to the group, or to its condition name. */
    private static String namingTheGroup(List<SourceItem> items, List<Integer> path, String written) {
        Reference reference = Reference.read(written);
        Optional<List<Integer>> found = ItemTree.resolve(items, reference);
        if (found.isEmpty() || found.get().size() == path.size() || !isWithin(found.get(), path)) {
            return written;
        }
        List<SourceItem> chain = ItemTree.chain(items, found.get());
        SourceItem named = chain.getLast();
        boolean namesTheItem = named.isNamed() && named.name().equalsIgnoreCase(reference.name());
        // The qualifiers are written innermost first, so those that name the group or what is below it come first.
        List<String> inner = chain.subList(path.size() - 1, chain.size()).stream().map(SourceItem::name).toList();
        List<String> qualifiers = new ArrayList<>(reference.qualifiers());
        while (!qualifiers.isEmpty()
                && inner.stream().anyMatch(name -> name.equalsIgnoreCase(qualifiers.getFirst().substring(3)))) {
            qualifiers.removeFirst();
        }
        String name = namesTheItem ? ItemTree.at(items, path).name() : reference.name();
        return new Reference(name, qualifiers, reference.subscripts(), reference.part()).written();
    }

    /** Whether the path is that of the item at the other path, or of an item below it. */
    private static boolean isWithin(List<Integer> path, List<Integer> other) {
        return path.size() >= other.size() && path.subList(0, other.size()).equals(other);
    }

    /**
     * The items below a group in its place, at its level. References lose the group as a qualifier, and what mentions
     * its condition names goes. Not for a table, or for a group that redefines another or is redefined, or a
     * record with an item without a name below it.
     */
    private static Optional<SourceProgram> flattened(SourceProgram program, List<Integer> path) {
        List<SourceItem> items = program.items();
        SourceItem group = ItemTree.at(items, path);
        List<SourceItem> siblings = path.size() == 1
                ? items
                : ItemTree.at(items, path.subList(0, path.size() - 1)).items();
        boolean redefined = siblings.stream()
                .anyMatch(other -> other.redefines().filter(name -> name.equalsIgnoreCase(group.name())).isPresent());
        // At level 01, each item needs a name, so that the bytes of its record can be shown through it.
        boolean unnamed = path.size() == 1 && !group.items().stream().allMatch(SourceItem::isNamed);
        if (!group.isGroup() || group.occurs().isPresent() || group.redefines().isPresent() || redefined || unnamed) {
            return Optional.empty();
        }
        List<SourceItem> below = group.items().stream().map(item -> item.withLevel(group.level())).toList();
        SourceProgram flat = program.withItems(ItemTree.replaced(items, path, below));
        List<String> names = group.conditionNames().stream()
                .map(name -> ItemTree.qualifiedConditionName(items, path, name.name()))
                .toList();
        SourceProgram unqualified = withReferences(withoutNames(flat, names), written -> {
            Reference reference = Reference.read(written);
            List<String> qualifiers = reference.qualifiers().stream()
                    .filter(qualifier -> !qualifier.substring(3).equalsIgnoreCase(group.name()))
                    .toList();
            return reference.withQualifiers(qualifiers).written();
        });
        return Optional.of(unqualified);
    }

    /** Each table with fewer occurrences, then without OCCURS, and references to it without their subscript. */
    static List<SourceProgram> fewerOccurrences(SourceProgram program) {
        List<SourceItem> items = program.items();
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(items)) {
            SourceItem table = ItemTree.at(items, path);
            if (table.occurs().isEmpty()) {
                continue;
            }
            Occurs occurs = table.occurs().get();
            for (int count : new LinkedHashSet<>(List.of(1, occurs.count() / 2, occurs.count() - 1))) {
                if (count >= 1 && count < occurs.count()) {
                    SourceItem fewer = table.withOccurs(Optional.of(new Occurs(count, occurs.times())));
                    candidates.add(program.withItems(ItemTree.with(items, path, fewer)));
                }
            }
            candidates.add(withoutOccurs(program, path));
        }
        return candidates;
    }

    private static SourceProgram withoutOccurs(SourceProgram program, List<Integer> path) {
        List<SourceItem> items = program.items();
        // The subscript of the table is the one after those of the tables around it.
        int position = (int) ItemTree.chain(items, path).stream()
                .filter(item -> item.occurs().isPresent())
                .count() - 1;
        SourceItem table = ItemTree.at(items, path);
        SourceProgram without = program.withItems(ItemTree.with(items, path, table.withOccurs(Optional.empty())));
        return withReferences(without, written -> {
            Reference reference = Reference.read(written);
            boolean inTable = ItemTree.resolve(items, reference)
                    .filter(found -> found.size() >= path.size() && found.subList(0, path.size()).equals(path))
                    .isPresent();
            if (!inTable || reference.subscripts().size() <= position) {
                return written;
            }
            List<String> subscripts = new ArrayList<>(reference.subscripts());
            subscripts.remove(position);
            return reference.withSubscripts(subscripts).written();
        });
    }

    /** Each item that redefines another without REDEFINES, so that it takes bytes of its own. */
    static List<SourceProgram> fewerRedefinitions(SourceProgram program) {
        List<SourceItem> items = program.items();
        List<SourceProgram> candidates = new ArrayList<>();
        for (List<Integer> path : ItemTree.paths(items)) {
            SourceItem item = ItemTree.at(items, path);
            if (item.redefines().isPresent()) {
                candidates.add(program.withItems(ItemTree.with(items, path, item.withRedefines(Optional.empty()))));
            }
        }
        return candidates;
    }

    /**
     * Each reference with less between its parentheses, as {@link Reference#plainer} has it, wherever the program
     * writes it in the same way.
     */
    static List<SourceProgram> plainerReferences(SourceProgram program) {
        Set<String> references = new LinkedHashSet<>();
        withReferences(program, written -> {
            references.add(written);
            return written;
        });
        List<SourceProgram> candidates = new ArrayList<>();
        for (String reference : references) {
            for (String plainer : Reference.plainer(reference)) {
                candidates.add(withReferences(program, written -> written.equals(reference) ? plainer : written));
            }
        }
        return candidates;
    }

    /** The path of an item right below the one at the path. */
    private static List<Integer> below(List<Integer> path, int index) {
        List<Integer> below = new ArrayList<>(path);
        below.add(index);
        return below;
    }

    /** Without everything in the statements that mentions an item or condition name. */
    static SourceProgram withoutNames(SourceProgram program, List<String> names) {
        if (names.isEmpty()) {
            return program;
        }
        return program.withEachList(statements -> Simplifications.neverNothing(program, Statements.changed(
                statements, statement -> SimplerStatements.withoutItems(statement, names))));
    }

    /** Every reference to an item or condition name changed, wherever it stands. */
    static SourceProgram withReferences(SourceProgram program, UnaryOperator<String> change) {
        UnaryOperator<Term> terms =
                term -> term instanceof Term.Item item ? new Term.Item(change.apply(item.name())) : term;
        return program.withChangedStatements(
                statement -> Optional.of(SimplerStatements.replaced(statement, terms, change)));
    }
}
