package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.SourceItem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The items of WORKING-STORAGE as a tree. A path leads to an item: the index of the entry at level 01 or 77, then
 * the index below each group on the way.
 */
final class ItemTree {
    private ItemTree() {}

    /** The path of every item, each group in front of the items below it. */
    static List<List<Integer>> paths(List<SourceItem> items) {
        List<List<Integer>> paths = new ArrayList<>();
        addPaths(items, List.of(), paths);
        return paths;
    }

    private static void addPaths(List<SourceItem> items, List<Integer> above, List<List<Integer>> paths) {
        for (int i = 0; i < items.size(); i++) {
            List<Integer> path = new ArrayList<>(above);
            path.add(i);
            paths.add(List.copyOf(path));
            addPaths(items.get(i).items(), path, paths);
        }
    }

    static SourceItem at(List<SourceItem> items, List<Integer> path) {
        return chain(items, path).getLast();
    }

    /** The items on the way to the one at the end of the path, the entry at level 01 or 77 first. */
    static List<SourceItem> chain(List<SourceItem> items, List<Integer> path) {
        List<SourceItem> chain = new ArrayList<>();
        List<SourceItem> level = items;
        for (int index : path) {
            SourceItem item = level.get(index);
            chain.add(item);
            level = item.items();
        }
        return chain;
    }

    /** The items with others in the place of the one at the end of the path. */
    static List<SourceItem> replaced(List<SourceItem> items, List<Integer> path, List<SourceItem> others) {
        List<SourceItem> changed = new ArrayList<>(items);
        int index = path.getFirst();
        if (path.size() == 1) {
            changed.remove(index);
            changed.addAll(index, others);
        } else {
            SourceItem group = items.get(index);
            changed.set(index, group.withItems(replaced(group.items(), path.subList(1, path.size()), others)));
        }
        return changed;
    }

    static List<SourceItem> with(List<SourceItem> items, List<Integer> path, SourceItem item) {
        return replaced(items, path, List.of(item));
    }

    static List<SourceItem> without(List<SourceItem> items, List<Integer> path) {
        return replaced(items, path, List.of());
    }

    /** Every item changed in the same way, each group before the items below it. */
    static List<SourceItem> changed(List<SourceItem> items, UnaryOperator<SourceItem> change) {
        return items.stream().map(item -> {
            SourceItem changed = change.apply(item);
            return changed.withItems(changed(changed.items(), change));
        }).toList();
    }

    /** The names of the item, of the items below it, and of their condition names, in source order. */
    static List<String> names(SourceItem item) {
        List<String> names = new ArrayList<>();
        if (item.isNamed()) {
            names.add(item.name());
        }
        item.conditionNames().forEach(name -> names.add(name.name()));
        item.items().forEach(below -> names.addAll(names(below)));
        return names;
    }

    static List<String> names(List<SourceItem> items) {
        return items.stream().flatMap(item -> names(item).stream()).toList();
    }

    /**
     * What a reference to the item at the path can name: the item, the items below it and their condition names, each
     * with every group around it as a qualifier, as in {@code B OF C OF G}. See {@link Reference#mentions}.
     */
    static List<String> qualifiedNames(List<SourceItem> items, List<Integer> path) {
        List<SourceItem> chain = chain(items, path);
        List<String> names = new ArrayList<>();
        addQualifiedNames(chain.getLast(), groupNames(chain.subList(0, chain.size() - 1)), names);
        return names;
    }

    /** A condition name of the item at the path, with the item and every group around it as qualifiers. */
    static String qualifiedConditionName(List<SourceItem> items, List<Integer> path, String name) {
        return qualified(name, groupNames(chain(items, path)));
    }

    /** The names of the items, the innermost first. An item without a name cannot be a qualifier. */
    private static List<String> groupNames(List<SourceItem> around) {
        List<String> names = new ArrayList<>();
        for (SourceItem item : around.reversed()) {
            if (item.isNamed()) {
                names.add(item.name());
            }
        }
        return names;
    }

    private static void addQualifiedNames(SourceItem item, List<String> groups, List<String> names) {
        List<String> inner = new ArrayList<>();
        if (item.isNamed()) {
            names.add(qualified(item.name(), groups));
            inner.add(item.name());
        }
        inner.addAll(groups);
        item.conditionNames().forEach(name -> names.add(qualified(name.name(), inner)));
        item.items().forEach(below -> addQualifiedNames(below, inner, names));
    }

    private static String qualified(String name, List<String> groups) {
        StringBuilder written = new StringBuilder(name);
        groups.forEach(group -> written.append(" OF ").append(group));
        return written.toString();
    }

    /**
     * The path of the item that a reference names, or of the item that has the condition name it names, if there is
     * exactly one.
     */
    static Optional<List<Integer>> resolve(List<SourceItem> items, Reference reference) {
        List<List<Integer>> found = new ArrayList<>();
        for (List<Integer> path : paths(items)) {
            List<SourceItem> chain = chain(items, path);
            SourceItem item = chain.getLast();
            boolean namesTheItem = item.isNamed() && item.name().equalsIgnoreCase(reference.name());
            boolean namesACondition = item.conditionNames().stream().map(SourceConditionName::name)
                    .anyMatch(name -> name.equalsIgnoreCase(reference.name()));
            // A condition name can also be qualified by the item it belongs to.
            if (namesTheItem && qualifies(chain.subList(0, chain.size() - 1), reference.qualifierNames())
                    || namesACondition && qualifies(chain, reference.qualifierNames())) {
                found.add(path);
            }
        }
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /** Whether each qualifier names a group around the item, each one further out than the one before. */
    private static boolean qualifies(List<SourceItem> around, List<String> qualifiers) {
        int at = around.size() - 1;
        for (String qualifier : qualifiers) {
            while (at >= 0 && !around.get(at).name().equalsIgnoreCase(qualifier)) {
                at--;
            }
            if (at < 0) {
                return false;
            }
            at--;
        }
        return true;
    }

    /**
     * The items with each REDEFINES naming an item that it can redefine: the one in front of it, or the one that the
     * redefinitions in front of it redefine. Where that item is gone, the first redefinition behind it takes its place
     * without REDEFINES, and the next ones redefine that one instead.
     */
    static List<SourceItem> mended(List<SourceItem> items) {
        List<SourceItem> mended = new ArrayList<>();
        // The name of the item that the ones behind it can redefine, if it has one
        Optional<String> original = Optional.empty();
        // For each item that is gone, in upper case: the one in its place
        Map<String, String> inPlaceOf = new HashMap<>();
        for (SourceItem item : items) {
            SourceItem changed = item.withItems(mended(item.items()));
            if (changed.redefines().isPresent()) {
                String written = changed.redefines().get();
                String target = inPlaceOf.getOrDefault(written.toUpperCase(Locale.ROOT), written);
                if (original.filter(name -> name.equalsIgnoreCase(target)).isPresent()) {
                    changed = changed.withRedefines(Optional.of(target));
                } else {
                    changed = changed.withRedefines(Optional.empty());
                    if (changed.isNamed()) {
                        inPlaceOf.put(written.toUpperCase(Locale.ROOT), changed.name());
                    }
                }
            }
            if (changed.redefines().isEmpty()) {
                original = changed.isNamed() ? Optional.of(changed.name()) : Optional.empty();
            }
            mended.add(changed);
        }
        return mended;
    }
}
