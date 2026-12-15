package com.cardguard.common;

public final class DomainException extends RuntimeException {
    public enum Kind {
        INVALID, NOT_FOUND, CONFLICT, UNAVAILABLE
    }

    private final Kind kind;
    private final String code;

    public DomainException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public Kind kind() {
        return kind;
    }

    public String code() {
        return code;
    }

    public static DomainException invalid(String message) {
        return new DomainException(Kind.INVALID, "INVALID_REQUEST", message);
    }

    public static DomainException missing(String resource) {
        return new DomainException(Kind.NOT_FOUND, "NOT_FOUND", resource + " was not found.");
    }

    public static DomainException conflict(String code, String message) {
        return new DomainException(Kind.CONFLICT, code, message);
    }
}
