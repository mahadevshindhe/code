package com.example.reactivecommerce.shared.paging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.example.reactivecommerce.platform.error.RequestValidationException;
import com.example.reactivecommerce.platform.error.RequestValidationException.Violation;

/**
 * A validated offset-pagination request, shared by annotated controllers and functional handlers.
 *
 * <p>This is a trust boundary. The page size is capped, so a client cannot ask for a million
 * rows. Sorting is limited to an allow-list per resource, so a client cannot sort by an
 * unindexed column or probe column names.
 *
 * @param sortField property name of the domain model (the adapter maps it to a column)
 */
public record PageQuery(int page, int size, String sortField, boolean ascending) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public long offset() {
        return (long) page * size;
    }

    /**
     * @param sort "field" or "field,asc|desc"; {@code null} means {@code defaultSort}
     */
    public static PageQuery of(Integer page, Integer size, String sort, Set<String> sortable, String defaultSort) {
        List<Violation> violations = new ArrayList<>();
        int p = page == null ? 0 : page;
        int s = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            violations.add(new Violation("page", "must be greater than or equal to 0"));
        }
        if (s < 1 || s > MAX_SIZE) {
            violations.add(new Violation("size", "must be between 1 and " + MAX_SIZE));
        }
        String[] parts = (sort == null || sort.isBlank() ? defaultSort : sort).split(",", 2);
        String field = parts[0].trim();
        String direction = parts.length > 1 ? parts[1].trim().toLowerCase(Locale.ROOT) : "asc";
        if (!sortable.contains(field)) {
            violations.add(new Violation("sort", "must be one of " + sortable.stream().sorted().toList()));
        }
        if (!direction.equals("asc") && !direction.equals("desc")) {
            violations.add(new Violation("sort", "direction must be asc or desc"));
        }
        if (!violations.isEmpty()) {
            throw new RequestValidationException(violations);
        }
        return new PageQuery(p, s, field, direction.equals("asc"));
    }
}
