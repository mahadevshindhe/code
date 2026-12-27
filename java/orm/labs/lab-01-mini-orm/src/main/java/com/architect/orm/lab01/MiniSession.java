package com.architect.orm.lab01;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A toy EntityManager: identity map + unit of work + dirty checking over one JDBC connection.
 * Like the real thing it is not thread-safe and should live as long as one transaction.
 */
public final class MiniSession {

    private record EntityKey(Class<?> type, Object id) {
    }

    private final Connection connection;
    private final Map<Class<?>, EntityMetadata<?>> metadata = new HashMap<>();
    private final Map<EntityKey, Object> identityMap = new LinkedHashMap<>();
    private final Map<EntityKey, Object[]> snapshots = new HashMap<>();
    private final Set<EntityKey> inserts = new LinkedHashSet<>();
    private final Set<EntityKey> deletes = new LinkedHashSet<>();
    private final List<String> executedSql = new ArrayList<>();

    public MiniSession(Connection connection) throws SQLException {
        this.connection = connection;
        connection.setAutoCommit(false);
    }

    /** Returns the one instance this session holds for the row, or null if there is no such row. */
    public <T> T find(Class<T> type, Object id) throws SQLException {
        EntityKey key = new EntityKey(type, id);
        if (deletes.contains(key)) {
            return null;
        }
        Object managed = identityMap.get(key);
        if (managed != null) {
            return type.cast(managed);
        }
        EntityMetadata<T> meta = metadataOf(type);
        String sql = "select " + columnNames(meta.columns()) + " from " + meta.table()
                + " where " + meta.id().getName() + " = ?";
        try (PreparedStatement statement = prepare(sql, List.of(id)); ResultSet row = statement.executeQuery()) {
            if (!row.next()) {
                return null;
            }
            T entity = hydrate(meta, row);
            identityMap.put(key, entity);
            snapshots.put(key, meta.stateOf(entity));
            return entity;
        }
    }

    /** Schedules an insert. No SQL runs until flush. */
    public void persist(Object entity) {
        EntityKey key = keyOf(entity);
        if (key.id() == null) {
            throw new IllegalArgumentException("Entity needs an assigned id");
        }
        if (identityMap.putIfAbsent(key, entity) != null) {
            throw new IllegalStateException("Already managed: " + key);
        }
        inserts.add(key);
    }

    /** Schedules a delete of a managed entity. */
    public void remove(Object entity) {
        EntityKey key = keyOf(entity);
        if (identityMap.get(key) != entity) {
            throw new IllegalArgumentException("Not managed by this session: " + key);
        }
        if (inserts.remove(key)) {
            identityMap.remove(key);
        } else {
            deletes.add(key);
        }
    }

    /** Turns in-memory changes into SQL: inserts, then updates found by comparing snapshots, then deletes. */
    public void flush() throws SQLException {
        for (EntityKey key : List.copyOf(inserts)) {
            insert(key);
        }
        for (EntityKey key : snapshots.keySet()) {
            if (!deletes.contains(key)) {
                updateIfDirty(key);
            }
        }
        for (EntityKey key : List.copyOf(deletes)) {
            delete(key);
        }
    }

    public void commit() throws SQLException {
        try {
            flush();
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        }
    }

    public List<String> executedSql() {
        return Collections.unmodifiableList(executedSql);
    }

    private void insert(EntityKey key) throws SQLException {
        EntityMetadata<?> meta = metadataOf(key.type());
        Object[] state = meta.stateOf(identityMap.get(key));
        String placeholders = String.join(", ", Collections.nCopies(state.length, "?"));
        execute("insert into " + meta.table() + " (" + columnNames(meta.columns()) + ") values (" + placeholders + ")",
                Collections.unmodifiableList(Arrays.asList(state)));
        inserts.remove(key);
        snapshots.put(key, state);
    }

    private void updateIfDirty(EntityKey key) throws SQLException {
        EntityMetadata<?> meta = metadataOf(key.type());
        Object entity = identityMap.get(key);
        if (!key.id().equals(meta.idOf(entity))) {
            throw new IllegalStateException("Identifier of a managed entity was altered: " + key);
        }
        Object[] before = snapshots.get(key);
        Object[] now = meta.stateOf(entity);
        List<String> assignments = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();
        for (int i = 0; i < now.length; i++) {
            if (!Objects.equals(before[i], now[i])) {
                assignments.add(meta.columns().get(i).getName() + " = ?");
                parameters.add(now[i]);
            }
        }
        if (assignments.isEmpty()) {
            return;
        }
        parameters.add(key.id());
        execute("update " + meta.table() + " set " + String.join(", ", assignments)
                + " where " + meta.id().getName() + " = ?", parameters);
        snapshots.put(key, now);
    }

    private void delete(EntityKey key) throws SQLException {
        EntityMetadata<?> meta = metadataOf(key.type());
        execute("delete from " + meta.table() + " where " + meta.id().getName() + " = ?", List.of(key.id()));
        deletes.remove(key);
        identityMap.remove(key);
        snapshots.remove(key);
    }

    private static <T> T hydrate(EntityMetadata<T> meta, ResultSet row) throws SQLException {
        try {
            T entity = meta.constructor().newInstance();
            for (Field column : meta.columns()) {
                column.set(entity, row.getObject(column.getName(), column.getType()));
            }
            return entity;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate entity for " + meta.table(), e);
        }
    }

    private void execute(String sql, List<Object> parameters) throws SQLException {
        try (PreparedStatement statement = prepare(sql, parameters)) {
            statement.executeUpdate();
        }
    }

    private PreparedStatement prepare(String sql, List<Object> parameters) throws SQLException {
        executedSql.add(sql);
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < parameters.size(); i++) {
            statement.setObject(i + 1, parameters.get(i));
        }
        return statement;
    }

    private EntityKey keyOf(Object entity) {
        return new EntityKey(entity.getClass(), metadataOf(entity.getClass()).idOf(entity));
    }

    @SuppressWarnings("unchecked")
    private <T> EntityMetadata<T> metadataOf(Class<T> type) {
        return (EntityMetadata<T>) metadata.computeIfAbsent(type, EntityMetadata::of);
    }

    private static String columnNames(List<Field> columns) {
        return columns.stream().map(Field::getName).collect(Collectors.joining(", "));
    }
}
