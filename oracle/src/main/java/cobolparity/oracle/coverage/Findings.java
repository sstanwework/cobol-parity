package cobolparity.oracle.coverage;

import cobolparity.ir.Statement;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** The rules that a program exercises, as far as they are found. */
final class Findings {
    private final WhatIf whatIf;
    private final Set<Rule> rules = EnumSet.noneOf(Rule.class);

    Findings(WhatIf whatIf) {
        this.whatIf = whatIf;
    }

    Set<Rule> rules() {
        return rules;
    }

    WhatIf whatIf() {
        return whatIf;
    }

    void add(Rule rule) {
        rules.add(rule);
    }

    void addIf(boolean found, Rule rule) {
        if (found) {
            rules.add(rule);
        }
    }

    /** Adds the rule if the answer is yes. Nobody asks when it is there already, because the answer takes two runs. */
    void addIf(Rule rule, BooleanSupplier matters) {
        if (rules.contains(rule)) {
            return;
        }
        try {
            addIf(matters.getAsBoolean(), rule);
        } catch (IllegalStateException e) {
            // A long number has a byte that GnuCOBOL cannot read. The front end makes sure that this does not happen
            // in the program itself, but without the rule it would. Nobody knows what would come out, so it does not
            // count.
        }
    }

    /** Adds the rule if the run ends in another way when {@code item} holds something else before {@code rest} runs. */
    void addUnlessSame(Rule rule, State now, String item, byte[] otherwise, List<Statement> rest) {
        addIf(rule, () -> whatIf.matters(now, now.with(item, otherwise), rest));
    }
}
