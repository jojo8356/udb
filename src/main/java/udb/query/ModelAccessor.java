package udb.query;

import udb.UDB;
import udb.exception.UDBException;
import udb.exception.UniqueConstraintException;
import udb.schema.AnnotationScanner;
import udb.schema.FieldMeta;
import udb.schema.ModelMeta;
import udb.schema.RelationMeta;
import udb.schema.RelationType;
import udb.sql.ResultMapper;
import udb.sql.SQLBuilder;
import udb.sql.SQLBuilder.PreparedSQL;
import udb.sql.SQLDialect;
import utools.UStr;
import utools.UTime;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

public final class ModelAccessor<T> {

    private final UDB db;
    private final ModelMeta meta;
    private final Class<T> modelClass;

    public ModelAccessor(UDB db, ModelMeta meta, Class<T> modelClass) {
        this.db = db;
        this.meta = meta;
        this.modelClass = modelClass;
    }

    // -- DDL --

    public void createTable() {
        String sql = SQLBuilder.buildCreateTable(meta, dialect());
        Connection conn = db.acquireConnection();
        try {
            if (db.logQueries()) System.out.println("[UDB] " + sql);
            Statement stmt = conn.createStatement();
            stmt.execute(sql);
            stmt.close();
        } catch (SQLException e) {
            throw new UDBException("SQL execution failed: " + sql, e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    public void dropTable() {
        String sql = "DROP TABLE IF EXISTS " + dialect().quote(meta.tableName());
        Connection conn = db.acquireConnection();
        try {
            Statement stmt = conn.createStatement();
            stmt.execute(sql);
            stmt.close();
        } catch (SQLException e) {
            throw new UDBException("Drop table failed", e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    // -- CREATE --

    public T create(Consumer<DataBuilder> dataFn) {
        DataBuilder builder = new DataBuilder(meta);
        dataFn.accept(builder);
        return doCreate(builder.build());
    }

    public T create(Map<String, Object> data) {
        for (String key : data.keySet()) meta.validateField(key);
        return doCreate(data);
    }

    @SafeVarargs
    public final List<T> createMany(Consumer<DataBuilder>... dataFns) {
        List<T> results = new ArrayList<>();
        for (var fn : dataFns) results.add(create(fn));
        return results;
    }

    @SafeVarargs
    public final List<T> createMany(Map<String, Object>... dataMaps) {
        List<T> results = new ArrayList<>();
        for (var data : dataMaps) results.add(create(data));
        return results;
    }

    private T doCreate(Map<String, Object> values) {
        Map<String, Object> finalValues = new LinkedHashMap<>(values);
        addUpdatedAt(finalValues);

        PreparedSQL insertPs = SQLBuilder.buildInsert(meta, finalValues, dialect());
        Connection conn = db.acquireConnection();
        try {
            // INSERT
            PreparedStatement stmt = conn.prepareStatement(insertPs.sql(), Statement.RETURN_GENERATED_KEYS);
            setParams(stmt, insertPs.params());
            logQuery(insertPs);
            stmt.executeUpdate();

            ResultSet keys = stmt.getGeneratedKeys();
            Object genId = keys.next() ? keys.getObject(1) : null;
            keys.close();
            stmt.close();

            // Re-fetch on same connection
            Object lookupId = genId != null ? genId : finalValues.get(meta.idField().name());
            return fetchByIdOnConn(conn, lookupId);
        } catch (SQLException e) {
            if (isUniqueViolation(e)) {
                throw new UniqueConstraintException("Unique constraint failed: " + e.getMessage(), e);
            }
            throw new UDBException("Failed to create " + modelClass.getSimpleName(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    // -- FIND --

    public List<T> findMany() {
        PreparedSQL ps = SQLBuilder.buildSelectAll(meta, dialect());
        return executeQuery(ps);
    }

    public List<T> findMany(Consumer<QueryBuilder<T>> queryFn) {
        QueryBuilder<T> qb = new QueryBuilder<>(meta);
        queryFn.accept(qb);
        List<T> results = executeQuery(SQLBuilder.buildSelect(meta, qb, dialect()));
        if (!qb.includes().isEmpty()) {
            loadIncludes(results, qb.includes());
        }
        return results;
    }

    public List<T> findMany(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);
        return executeQuery(SQLBuilder.buildSelectWithMap(meta, where, dialect()));
    }

    public T findFirst(Consumer<QueryBuilder<T>> queryFn) {
        QueryBuilder<T> qb = new QueryBuilder<>(meta);
        queryFn.accept(qb);
        qb.take(1);
        List<T> results = executeQuery(SQLBuilder.buildSelect(meta, qb, dialect()));
        if (!results.isEmpty() && !qb.includes().isEmpty()) {
            loadIncludes(results, qb.includes());
        }
        return results.isEmpty() ? null : results.getFirst();
    }

    public T findFirst(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);
        List<T> results = executeQuery(SQLBuilder.buildSelectWithMap(meta, where, dialect()));
        return results.isEmpty() ? null : results.getFirst();
    }

    public T findUnique(Function<WhereBuilder, Condition> whereFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);
        QueryBuilder<T> qb = new QueryBuilder<>(meta);
        qb.where(w -> cond);
        List<T> results = executeQuery(SQLBuilder.buildSelect(meta, qb, dialect()));
        if (results.isEmpty()) return null;
        if (results.size() > 1) {
            throw new UDBException("findUnique expected 1 result, got " + results.size());
        }
        return results.getFirst();
    }

    public T findUnique(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);
        List<T> results = executeQuery(SQLBuilder.buildSelectWithMap(meta, where, dialect()));
        if (results.isEmpty()) return null;
        if (results.size() > 1) {
            throw new UDBException("findUnique expected 1 result, got " + results.size());
        }
        return results.getFirst();
    }

    // -- UPDATE --

    public T update(Function<WhereBuilder, Condition> whereFn, Consumer<DataBuilder> dataFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);
        DataBuilder builder = new DataBuilder(meta);
        dataFn.accept(builder);
        Map<String, Object> data = builder.build();
        addUpdatedAt(data);

        Connection conn = db.acquireConnection();
        try {
            doUpdateOnConn(conn, SQLBuilder.buildUpdate(meta, cond, data, dialect()));
            // Re-fetch
            return fetchOnConn(conn, cond);
        } finally {
            db.releaseConnection(conn);
        }
    }

    public T update(Map<String, Object> where, Map<String, Object> data) {
        for (String key : where.keySet()) meta.validateField(key);
        for (String key : data.keySet()) meta.validateField(key);
        Map<String, Object> mutableData = new LinkedHashMap<>(data);
        addUpdatedAt(mutableData);

        Connection conn = db.acquireConnection();
        try {
            doUpdateOnConn(conn, SQLBuilder.buildUpdateWithMap(meta, where, mutableData, dialect()));
            return fetchOnConn(conn, SQLBuilder.buildSelectWithMap(meta, where, dialect()));
        } finally {
            db.releaseConnection(conn);
        }
    }

    public int updateMany(Function<WhereBuilder, Condition> whereFn, Consumer<DataBuilder> dataFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);
        DataBuilder builder = new DataBuilder(meta);
        dataFn.accept(builder);
        Map<String, Object> data = builder.build();
        addUpdatedAt(data);
        return executeUpdate(SQLBuilder.buildUpdate(meta, cond, data, dialect()));
    }

    public int updateMany(Map<String, Object> where, Map<String, Object> data) {
        for (String key : where.keySet()) meta.validateField(key);
        for (String key : data.keySet()) meta.validateField(key);
        Map<String, Object> mutableData = new LinkedHashMap<>(data);
        addUpdatedAt(mutableData);
        return executeUpdate(SQLBuilder.buildUpdateWithMap(meta, where, mutableData, dialect()));
    }

    // -- UPSERT --

    public T upsert(Function<WhereBuilder, Condition> whereFn,
                    Consumer<DataBuilder> createFn,
                    Consumer<DataBuilder> updateFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);

        Connection conn = db.acquireConnection();
        try {
            T existing = fetchOnConn(conn, cond);
            if (existing != null) {
                DataBuilder builder = new DataBuilder(meta);
                updateFn.accept(builder);
                Map<String, Object> data = builder.build();
                addUpdatedAt(data);
                doUpdateOnConn(conn, SQLBuilder.buildUpdate(meta, cond, data, dialect()));
                return fetchOnConn(conn, cond);
            }
            db.releaseConnection(conn);
            return create(createFn);
        } catch (Exception e) {
            db.releaseConnection(conn);
            throw e;
        }
    }

    public T upsert(Map<String, Object> where, Map<String, Object> createData, Map<String, Object> updateData) {
        for (String key : where.keySet()) meta.validateField(key);

        Connection conn = db.acquireConnection();
        try {
            T existing = fetchOnConn(conn, SQLBuilder.buildSelectWithMap(meta, where, dialect()));
            if (existing != null) {
                Map<String, Object> mutableData = new LinkedHashMap<>(updateData);
                addUpdatedAt(mutableData);
                doUpdateOnConn(conn, SQLBuilder.buildUpdateWithMap(meta, where, mutableData, dialect()));
                return fetchOnConn(conn, SQLBuilder.buildSelectWithMap(meta, where, dialect()));
            }
            db.releaseConnection(conn);
            return create(createData);
        } catch (Exception e) {
            db.releaseConnection(conn);
            throw e;
        }
    }

    // -- DELETE --

    public T delete(Function<WhereBuilder, Condition> whereFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);

        Connection conn = db.acquireConnection();
        try {
            T record = fetchOnConn(conn, cond);
            if (record == null) return null;
            doUpdateOnConn(conn, SQLBuilder.buildDelete(meta, cond, dialect()));
            return record;
        } finally {
            db.releaseConnection(conn);
        }
    }

    public T delete(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);

        Connection conn = db.acquireConnection();
        try {
            T record = fetchOnConn(conn, SQLBuilder.buildSelectWithMap(meta, where, dialect()));
            if (record == null) return null;
            doUpdateOnConn(conn, SQLBuilder.buildDeleteWithMap(meta, where, dialect()));
            return record;
        } finally {
            db.releaseConnection(conn);
        }
    }

    public int deleteMany(Function<WhereBuilder, Condition> whereFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);
        return executeUpdate(SQLBuilder.buildDelete(meta, cond, dialect()));
    }

    public int deleteMany(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);
        return executeUpdate(SQLBuilder.buildDeleteWithMap(meta, where, dialect()));
    }

    public int deleteAll() {
        return executeUpdate(SQLBuilder.buildDelete(meta, null, dialect()));
    }

    // -- AGGREGATE --

    public long count() {
        return executeScalar(SQLBuilder.buildCount(meta, null, dialect()));
    }

    public long count(Function<WhereBuilder, Condition> whereFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        Condition cond = whereFn.apply(wb);
        return executeScalar(SQLBuilder.buildCount(meta, cond, dialect()));
    }

    public long count(Map<String, Object> where) {
        for (String key : where.keySet()) meta.validateField(key);
        return executeScalar(SQLBuilder.buildCountWithMap(meta, where, dialect()));
    }

    public boolean exists(Function<WhereBuilder, Condition> whereFn) {
        return count(whereFn) > 0;
    }

    public boolean exists(Map<String, Object> where) {
        return count(where) > 0;
    }

    // -- AGGREGATE --

    public double avg(String fieldName) {
        return avg(fieldName, null);
    }

    public double avg(String fieldName, Function<WhereBuilder, Condition> whereFn) {
        meta.validateField(fieldName);
        FieldMeta fm = meta.fieldByName(fieldName);
        return executeAggregateDouble("AVG", fm.columnName(), whereFn);
    }

    public double sum(String fieldName) {
        return sum(fieldName, null);
    }

    public double sum(String fieldName, Function<WhereBuilder, Condition> whereFn) {
        meta.validateField(fieldName);
        FieldMeta fm = meta.fieldByName(fieldName);
        return executeAggregateDouble("SUM", fm.columnName(), whereFn);
    }

    public Object min(String fieldName) {
        return min(fieldName, null);
    }

    public Object min(String fieldName, Function<WhereBuilder, Condition> whereFn) {
        meta.validateField(fieldName);
        FieldMeta fm = meta.fieldByName(fieldName);
        return executeAggregateObject("MIN", fm.columnName(), whereFn);
    }

    public Object max(String fieldName) {
        return max(fieldName, null);
    }

    public Object max(String fieldName, Function<WhereBuilder, Condition> whereFn) {
        meta.validateField(fieldName);
        FieldMeta fm = meta.fieldByName(fieldName);
        return executeAggregateObject("MAX", fm.columnName(), whereFn);
    }

    private double executeAggregateDouble(String func, String columnName,
                                           Function<WhereBuilder, Condition> whereFn) {
        StringBuilder sql = new StringBuilder("SELECT ").append(func).append("(")
                .append(dialect().quote(columnName)).append(") FROM ")
                .append(dialect().quote(meta.tableName()));

        List<Object> params = new ArrayList<>();
        if (whereFn != null) {
            WhereBuilder wb = new WhereBuilder(meta);
            Condition cond = whereFn.apply(wb);
            sql.append(" WHERE ");
            appendConditionToSQL(sql, params, cond);
        }

        PreparedSQL ps = new PreparedSQL(sql.toString(), params);
        Connection conn = db.acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            double result = rs.next() ? rs.getDouble(1) : 0.0;
            rs.close();
            stmt.close();
            return result;
        } catch (SQLException e) {
            throw new UDBException("Aggregate query failed: " + ps.sql(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    private Object executeAggregateObject(String func, String columnName,
                                           Function<WhereBuilder, Condition> whereFn) {
        StringBuilder sql = new StringBuilder("SELECT ").append(func).append("(")
                .append(dialect().quote(columnName)).append(") FROM ")
                .append(dialect().quote(meta.tableName()));

        List<Object> params = new ArrayList<>();
        if (whereFn != null) {
            WhereBuilder wb = new WhereBuilder(meta);
            Condition cond = whereFn.apply(wb);
            sql.append(" WHERE ");
            appendConditionToSQL(sql, params, cond);
        }

        PreparedSQL ps = new PreparedSQL(sql.toString(), params);
        Connection conn = db.acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            Object result = rs.next() ? rs.getObject(1) : null;
            rs.close();
            stmt.close();
            return result;
        } catch (SQLException e) {
            throw new UDBException("Aggregate query failed: " + ps.sql(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    @SuppressWarnings("unchecked")
    private void appendConditionToSQL(StringBuilder sql, List<Object> params, Condition condition) {
        switch (condition) {
            case Condition.FieldCondition fc -> {
                sql.append(dialect().quote(fc.columnName()));
                switch (fc.op()) {
                    case IS_NULL -> sql.append(" IS NULL");
                    case IS_NOT_NULL -> sql.append(" IS NOT NULL");
                    case IN, NOT_IN -> {
                        sql.append(" ").append(fc.op().sql()).append(" (");
                        List<Object> values = (List<Object>) fc.value();
                        for (int i = 0; i < values.size(); i++) {
                            if (i > 0) sql.append(", ");
                            sql.append("?");
                            params.add(values.get(i));
                        }
                        sql.append(")");
                    }
                    default -> {
                        sql.append(" ").append(fc.op().sql()).append(" ?");
                        params.add(fc.value());
                    }
                }
            }
            case Condition.LogicalGroup lg -> {
                switch (lg.operator()) {
                    case NOT -> {
                        sql.append("NOT (");
                        appendConditionToSQL(sql, params, lg.children().getFirst());
                        sql.append(")");
                    }
                    case AND, OR -> {
                        sql.append("(");
                        for (int i = 0; i < lg.children().size(); i++) {
                            if (i > 0) sql.append(" ").append(lg.operator().name()).append(" ");
                            appendConditionToSQL(sql, params, lg.children().get(i));
                        }
                        sql.append(")");
                    }
                }
            }
        }
    }

    // -- Include loading --

    private void loadIncludes(List<T> results, List<String> includes) {
        if (results.isEmpty()) return;

        for (String includePath : includes) {
            // Support nested: "posts.comments" → first level "posts", then "comments" on each post
            String[] parts = includePath.split("\\.", 2);
            String relationName = parts[0];

            RelationMeta rel = findRelation(relationName);
            if (rel == null) {
                throw new UDBException("Unknown relation: " + relationName + " on " + modelClass.getSimpleName());
            }

            ModelMeta targetMeta = db.metaFor(rel.targetModel());

            switch (rel.type()) {
                case ONE_TO_MANY -> loadOneToMany(results, rel, targetMeta, parts.length > 1 ? parts[1] : null);
                case MANY_TO_ONE, ONE_TO_ONE -> loadManyToOne(results, rel, targetMeta);
                default -> { /* ManyToMany not yet supported */ }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void loadOneToMany(List<T> results, RelationMeta rel, ModelMeta targetMeta, String nestedInclude) {
        // Collect parent IDs
        List<Object> parentIds = new ArrayList<>();
        for (T result : results) {
            try {
                Object id = meta.idField().field().get(result);
                parentIds.add(id);
            } catch (IllegalAccessException e) {
                throw new UDBException("Failed to read id", e);
            }
        }

        if (parentIds.isEmpty()) return;

        // Find FK column on target that points back to this model
        String fkColumn = findForeignKeyColumn(targetMeta, modelClass);
        if (fkColumn == null) {
            throw new UDBException("No FK found on " + targetMeta.modelClass().getSimpleName()
                    + " pointing to " + modelClass.getSimpleName());
        }

        // SELECT * FROM target WHERE fk_column IN (?, ?, ...)
        FieldMeta fkField = targetMeta.fieldByColumn(fkColumn);
        if (fkField == null) {
            // FK is a relation column, not a regular field — query by column name directly
            fkField = findFieldByColumn(targetMeta, fkColumn);
        }

        List<Object> childResults = fetchChildrenByFk(targetMeta, fkColumn, parentIds);

        // Group children by FK value
        Map<Object, List<Object>> grouped = new LinkedHashMap<>();
        for (Object child : childResults) {
            try {
                // Read the FK value from the child — it's stored in a field named like "authorId" or the fk column
                Object fkValue = readFkValue(child, targetMeta, fkColumn);
                grouped.computeIfAbsent(fkValue, k -> new ArrayList<>()).add(child);
            } catch (Exception e) {
                throw new UDBException("Failed to read FK value", e);
            }
        }

        // Set on parent objects
        for (T result : results) {
            try {
                Object id = meta.idField().field().get(result);
                List<Object> children = grouped.getOrDefault(id, List.of());

                // Handle nested includes
                if (nestedInclude != null && !children.isEmpty()) {
                    // Create a temporary accessor for the target model to load nested includes
                    loadNestedIncludes(children, targetMeta, nestedInclude);
                }

                rel.field().setAccessible(true);
                rel.field().set(result, children);
            } catch (IllegalAccessException e) {
                throw new UDBException("Failed to set relation field", e);
            }
        }
    }

    private void loadManyToOne(List<T> results, RelationMeta rel, ModelMeta targetMeta) {
        // Collect FK values from parent objects
        String fkColumn = rel.fkColumn();
        FieldMeta fkField = null;
        for (FieldMeta f : meta.fields()) {
            if (f.columnName().equals(fkColumn)) {
                fkField = f;
                break;
            }
        }
        if (fkField == null) return;

        Set<Object> fkValues = new LinkedHashSet<>();
        for (T result : results) {
            try {
                Object val = fkField.field().get(result);
                if (val != null) fkValues.add(val);
            } catch (IllegalAccessException e) {
                throw new UDBException("Failed to read FK field", e);
            }
        }

        if (fkValues.isEmpty()) return;

        // Fetch all target objects by ID
        Map<Object, Object> targetById = new LinkedHashMap<>();
        String idCol = targetMeta.idField().columnName();
        List<Object> targets = fetchChildrenByFk(targetMeta, idCol, new ArrayList<>(fkValues));
        for (Object target : targets) {
            try {
                Object id = targetMeta.idField().field().get(target);
                targetById.put(id, target);
            } catch (IllegalAccessException e) {
                throw new UDBException("Failed to read id", e);
            }
        }

        // Set on parent objects
        for (T result : results) {
            try {
                Object fkVal = fkField.field().get(result);
                if (fkVal != null) {
                    Object target = targetById.get(fkVal);
                    if (target != null) {
                        rel.field().setAccessible(true);
                        rel.field().set(result, target);
                    }
                }
            } catch (IllegalAccessException e) {
                throw new UDBException("Failed to set relation field", e);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<Object> fetchChildrenByFk(ModelMeta targetMeta, String fkColumn, List<Object> fkValues) {
        // Build: SELECT * FROM target WHERE fk_col IN (?, ?, ...)
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ");
        sql.append(targetMeta.fields().stream()
                .map(f -> dialect().quote(f.columnName()))
                .collect(java.util.stream.Collectors.joining(", ")));
        sql.append(" FROM ").append(dialect().quote(targetMeta.tableName()));
        sql.append(" WHERE ").append(dialect().quote(fkColumn)).append(" IN (");
        for (int i = 0; i < fkValues.size(); i++) {
            if (i > 0) sql.append(", ");
            sql.append("?");
            params.add(fkValues.get(i));
        }
        sql.append(")");

        PreparedSQL ps = new PreparedSQL(sql.toString(), params);
        Connection conn = db.acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            List<?> results = ResultMapper.mapAll(rs, targetMeta, targetMeta.modelClass());
            rs.close();
            stmt.close();
            return (List<Object>) results;
        } catch (SQLException e) {
            throw new UDBException("Failed to load relation: " + ps.sql(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    private RelationMeta findRelation(String name) {
        for (RelationMeta rel : meta.relations()) {
            if (rel.name().equals(name)) return rel;
        }
        return null;
    }

    private String findForeignKeyColumn(ModelMeta targetMeta, Class<?> sourceClass) {
        for (RelationMeta rel : targetMeta.relations()) {
            if (rel.targetModel() == sourceClass && rel.fkColumn() != null) {
                return rel.fkColumn();
            }
        }
        // Convention: sourceClassName_id → e.g. user_id
        return UStr.toSnakeCase(sourceClass.getSimpleName()) + "_id";
    }

    private FieldMeta findFieldByColumn(ModelMeta meta, String columnName) {
        for (FieldMeta f : meta.fields()) {
            if (f.columnName().equals(columnName)) return f;
        }
        return null;
    }

    private Object readFkValue(Object obj, ModelMeta targetMeta, String fkColumn) {
        // Try to find a field whose column name matches fkColumn
        for (FieldMeta f : targetMeta.fields()) {
            if (f.columnName().equals(fkColumn)) {
                try {
                    return f.field().get(obj);
                } catch (IllegalAccessException e) {
                    throw new UDBException("Failed to read FK value", e);
                }
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private void loadNestedIncludes(List<Object> results, ModelMeta targetMeta, String nestedInclude) {
        // Reuse the include logic for the nested model
        String[] parts = nestedInclude.split("\\.", 2);
        String relationName = parts[0];

        RelationMeta rel = null;
        for (RelationMeta r : targetMeta.relations()) {
            if (r.name().equals(relationName)) {
                rel = r;
                break;
            }
        }
        if (rel == null) return;

        ModelMeta nestedMeta = db.metaFor(rel.targetModel());

        if (rel.type() == RelationType.ONE_TO_MANY) {
            // Collect IDs from results
            List<Object> ids = new ArrayList<>();
            for (Object result : results) {
                try {
                    ids.add(targetMeta.idField().field().get(result));
                } catch (IllegalAccessException e) {
                    throw new UDBException("Failed to read id", e);
                }
            }

            String fkColumn = findForeignKeyColumn(nestedMeta, targetMeta.modelClass());
            List<Object> children = fetchChildrenByFk(nestedMeta, fkColumn, ids);

            Map<Object, List<Object>> grouped = new LinkedHashMap<>();
            for (Object child : children) {
                Object fkVal = readFkValue(child, nestedMeta, fkColumn);
                grouped.computeIfAbsent(fkVal, k -> new ArrayList<>()).add(child);
            }

            for (Object result : results) {
                try {
                    Object id = targetMeta.idField().field().get(result);
                    List<Object> nestedChildren = grouped.getOrDefault(id, List.of());
                    rel.field().setAccessible(true);
                    rel.field().set(result, nestedChildren);
                } catch (IllegalAccessException e) {
                    throw new UDBException("Failed to set nested relation", e);
                }
            }
        }
    }

    // -- Internal: connection-scoped operations --

    private T fetchByIdOnConn(Connection conn, Object id) {
        String idFieldName = meta.idField().name();
        Condition cond = new FieldRef(idFieldName, meta.idField().columnName()).eq(id);
        return fetchOnConn(conn, cond);
    }

    private T fetchOnConn(Connection conn, Condition cond) {
        QueryBuilder<T> qb = new QueryBuilder<>(meta);
        qb.where(w -> cond);
        PreparedSQL ps = SQLBuilder.buildSelect(meta, qb, dialect());
        return fetchOnConn(conn, ps);
    }

    private T fetchOnConn(Connection conn, PreparedSQL ps) {
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            List<T> results = ResultMapper.mapAll(rs, meta, modelClass);
            rs.close();
            stmt.close();
            return results.isEmpty() ? null : results.getFirst();
        } catch (SQLException e) {
            throw new UDBException("Query failed: " + ps.sql(), e);
        }
    }

    private int doUpdateOnConn(Connection conn, PreparedSQL ps) {
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            int affected = stmt.executeUpdate();
            stmt.close();
            return affected;
        } catch (SQLException e) {
            if (isUniqueViolation(e)) {
                throw new UniqueConstraintException("Unique constraint failed: " + e.getMessage(), e);
            }
            throw new UDBException("Update failed: " + ps.sql(), e);
        }
    }

    // -- Internal: pool-managed operations --

    private List<T> executeQuery(PreparedSQL ps) {
        Connection conn = db.acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            List<T> results = ResultMapper.mapAll(rs, meta, modelClass);
            rs.close();
            stmt.close();
            return results;
        } catch (SQLException e) {
            throw new UDBException("Query failed: " + ps.sql(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    private int executeUpdate(PreparedSQL ps) {
        Connection conn = db.acquireConnection();
        try {
            return doUpdateOnConn(conn, ps);
        } finally {
            db.releaseConnection(conn);
        }
    }

    private long executeScalar(PreparedSQL ps) {
        Connection conn = db.acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(ps.sql());
            setParams(stmt, ps.params());
            logQuery(ps);
            ResultSet rs = stmt.executeQuery();
            long result = rs.next() ? rs.getLong(1) : 0;
            rs.close();
            stmt.close();
            return result;
        } catch (SQLException e) {
            throw new UDBException("Scalar query failed: " + ps.sql(), e);
        } finally {
            db.releaseConnection(conn);
        }
    }

    private void setParams(PreparedStatement stmt, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object val = params.get(i);
            if (val == null) {
                stmt.setNull(i + 1, Types.NULL);
            } else if (val instanceof String s) {
                stmt.setString(i + 1, s);
            } else if (val instanceof Integer n) {
                stmt.setInt(i + 1, n);
            } else if (val instanceof Long n) {
                stmt.setLong(i + 1, n);
            } else if (val instanceof Double n) {
                stmt.setDouble(i + 1, n);
            } else if (val instanceof Float n) {
                stmt.setFloat(i + 1, n);
            } else if (val instanceof Boolean b) {
                stmt.setBoolean(i + 1, b);
            } else if (val instanceof LocalDateTime dt) {
                stmt.setString(i + 1, dt.toString());
            } else if (val instanceof LocalDate d) {
                stmt.setString(i + 1, d.toString());
            } else if (val instanceof byte[] bytes) {
                stmt.setBytes(i + 1, bytes);
            } else {
                stmt.setObject(i + 1, val);
            }
        }
    }

    private void addUpdatedAt(Map<String, Object> data) {
        for (FieldMeta f : meta.fields()) {
            if (f.isUpdatedAt() && !data.containsKey(f.name())) {
                data.put(f.name(), UTime.now());
            }
        }
    }

    private SQLDialect dialect() {
        return db.dialect();
    }

    private void logQuery(PreparedSQL ps) {
        if (db.logQueries()) {
            System.out.println("[UDB] " + ps.sql() + " " + ps.params());
        }
    }

    private static boolean isUniqueViolation(SQLException e) {
        String msg = e.getMessage();
        if (msg == null) return false;
        msg = msg.toLowerCase();
        return msg.contains("unique") || msg.contains("duplicate");
    }

    // -- Data Builder --

    public static final class DataBuilder {
        private final ModelMeta meta;
        private final Map<String, Object> data = new LinkedHashMap<>();

        DataBuilder(ModelMeta meta) {
            this.meta = meta;
        }

        public DataBuilder set(String field, Object value) {
            meta.validateField(field);
            data.put(field, value);
            return this;
        }

        Map<String, Object> build() {
            return data;
        }
    }
}
