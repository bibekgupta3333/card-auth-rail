package com.cardguard.common;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

public final class Inputs {
    public static final long MAX_MINOR = 1_000_000_000_000L;
    private static final Pattern SYNTHETIC_ID = Pattern.compile("SYN-[A-Za-z0-9_-]{1,48}");
    private static final Pattern MERCHANT_ID = Pattern.compile("(SYN-|merchant_)[A-Za-z0-9_-]{1,48}");
    private static final Pattern EXTERNAL_ID = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,63}");
    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final Pattern MCC = Pattern.compile("[0-9]{4}");

    private Inputs() {
    }

    public static void syntheticId(String value, String field) {
        requirePattern(value, field, SYNTHETIC_ID);
    }

    public static void externalId(String value, String field) {
        requirePattern(value, field, EXTERNAL_ID);
    }

    public static void merchantId(String value) {
        requirePattern(value, "merchantId", MERCHANT_ID);
    }

    public static void currency(String value) {
        requirePattern(value, "currency", CURRENCY);
    }

    public static void country(String value) {
        requirePattern(value, "country", COUNTRY);
    }

    public static void mcc(String value) {
        requirePattern(value, "merchantCategoryCode", MCC);
    }

    public static void amount(long value, String field) {
        if (value <= 0 || value > MAX_MINOR) {
            throw DomainException.invalid(field + " must be between 1 and " + MAX_MINOR + " minor units.");
        }
    }

    public static void openingBalance(long value) {
        if (value < 0 || value > MAX_MINOR) {
            throw DomainException.invalid("Opening balance is out of range.");
        }
    }

    public static <T> Set<T> collection(Set<T> values) {
        if (values == null) {
            return Set.of();
        }
        if (values.size() > 100 || values.stream().anyMatch(Objects::isNull)) {
            throw DomainException.invalid("Policy lists require at most 100 non-null values.");
        }
        return Set.copyOf(values);
    }

    private static void requirePattern(String value, String field, Pattern pattern) {
        if (value == null || !pattern.matcher(value).matches()) {
            throw DomainException.invalid(field + " has an invalid format.");
        }
    }
}
