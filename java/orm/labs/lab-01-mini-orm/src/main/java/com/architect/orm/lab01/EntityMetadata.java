package com.architect.orm.lab01;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/** Metadata mapping: everything the session needs to know about a class, read once by reflection. */
// shortcut: column name == field name and no primitive fields; add a @Column annotation when names must differ
record EntityMetadata<T>(String table, Constructor<T> constructor, Field id, List<Field> columns) {

    static <T> EntityMetadata<T> of(Class<T> type) {
        Table table = type.getAnnotation(Table.class);
        if (table == null) {
            throw new IllegalArgumentException(type.getName() + " is not annotated with @Table");
        }
        List<Field> columns = Arrays.stream(type.getDeclaredFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                .peek(f -> f.setAccessible(true))
                .toList();
        Field id = columns.stream()
                .filter(f -> f.isAnnotationPresent(Id.class))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(type.getName() + " has no @Id field"));
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return new EntityMetadata<>(table.value(), constructor, id, columns);
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException(type.getName() + " needs a no-arg constructor", e);
        }
    }

    Object idOf(Object entity) {
        return read(id, entity);
    }

    /** Field values in column order: this array is the snapshot used for dirty checking. */
    Object[] stateOf(Object entity) {
        return columns.stream().map(f -> read(f, entity)).toArray();
    }

    private static Object read(Field field, Object entity) {
        try {
            return field.get(entity);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
