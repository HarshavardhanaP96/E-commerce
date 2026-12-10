package com.sixpack.product.domain;

import com.sixpack.shared.ApiException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** One line of the product page's Specifications tab, e.g. {@code Material: Cotton}. */
public record ProductSpec(String name, String value) {

    public static final int MAX_ENTRIES = 30;
    public static final int MAX_NAME = 60;
    public static final int MAX_VALUE = 300;

    /** Trims, drops entries with both fields blank, and rejects the rest of the bad input in plain words. */
    public static List<ProductSpec> normalize(List<ProductSpec> input) {
        List<ProductSpec> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ProductSpec s : input == null ? List.<ProductSpec>of() : input) {
            String name = s == null || s.name() == null ? "" : s.name().trim();
            String value = s == null || s.value() == null ? "" : s.value().trim();
            if (name.isEmpty() && value.isEmpty()) {
                continue;
            }
            if (name.isEmpty() || value.isEmpty()) {
                throw bad("every row needs both a name and a value");
            }
            if (name.length() > MAX_NAME) {
                throw bad("a name can be at most " + MAX_NAME + " characters");
            }
            if (value.length() > MAX_VALUE) {
                throw bad("a value can be at most " + MAX_VALUE + " characters");
            }
            if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                throw bad("\"" + name + "\" is listed twice");
            }
            out.add(new ProductSpec(name, value));
        }
        if (out.size() > MAX_ENTRIES) {
            throw bad("at most " + MAX_ENTRIES + " rows");
        }
        return out;
    }

    private static ApiException bad(String message) {
        return ApiException.badRequest("specifications: " + message);
    }
}
