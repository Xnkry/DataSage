package com.datasage.model;

public record ColumnMetadata(String name, Type type, boolean sensitive) {
    public enum Type { NUMBER, BOOLEAN, DATE, TEXT }
}
