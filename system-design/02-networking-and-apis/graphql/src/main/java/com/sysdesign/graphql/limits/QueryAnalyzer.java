package com.sysdesign.graphql.limits;

import com.sysdesign.graphql.exec.Schema;
import com.sysdesign.graphql.exec.Schema.FieldDef;
import com.sysdesign.graphql.parser.Field;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Static checks that run before any resolver: schema validation, depth and cost.
 * One request can ask for an exponential amount of work, so limits are mandatory for a public GraphQL API.
 */
public final class QueryAnalyzer {

    /** Assumed size of list fields without an explicit limit argument. */
    static final int DEFAULT_LIST_SIZE = 10;

    private QueryAnalyzer() {
    }

    public static List<String> validate(List<Field> fields) {
        List<String> errors = new ArrayList<>();
        validate(fields, "Query", errors);
        return errors;
    }

    private static void validate(List<Field> fields, String type, List<String> errors) {
        Map<String, FieldDef> defs = Schema.TYPES.get(type);
        for (Field f : fields) {
            FieldDef def = defs.get(f.name());
            if (def == null) {
                errors.add("Cannot query field '" + f.name() + "' on type '" + type + "'");
                continue;
            }
            def.requiredArgs().stream().filter(a -> !f.args().containsKey(a))
                    .forEach(a -> errors.add("Field '" + f.name() + "' requires argument '" + a + "'"));
            boolean scalar = Schema.SCALARS.contains(def.type());
            if (scalar && !f.isLeaf()) {
                errors.add("Field '" + f.name() + "' is a " + def.type() + " and cannot have a selection");
            } else if (!scalar && f.isLeaf()) {
                errors.add("Field '" + f.name() + "' of type '" + def.type() + "' must have a selection of subfields");
            } else if (!scalar) {
                validate(f.selections(), def.type(), errors);
            }
        }
    }

    /** Nesting depth; {@code { users { name } }} is 2. */
    public static int depth(List<Field> fields) {
        return fields.stream().mapToInt(f -> 1 + depth(f.selections())).max().orElse(0);
    }

    /** Estimated cost: every field costs 1, and list fields multiply the cost of their subtree by the list size. */
    public static long cost(List<Field> fields) {
        return cost(fields, "Query");
    }

    private static long cost(List<Field> fields, String type) {
        long total = 0;
        for (Field f : fields) {
            FieldDef def = Schema.TYPES.get(type).get(f.name());
            if (def == null) {
                continue;
            }
            long below = Schema.SCALARS.contains(def.type()) ? 0 : cost(f.selections(), def.type());
            long multiplier = def.list() ? ((Long) f.args().getOrDefault("limit", (long) DEFAULT_LIST_SIZE)) : 1;
            total += multiplier * (1 + below);
        }
        return total;
    }
}
