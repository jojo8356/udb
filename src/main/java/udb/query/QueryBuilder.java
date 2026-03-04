package udb.query;

import udb.schema.ModelMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class QueryBuilder<T> {

    private final ModelMeta meta;
    private Condition whereCondition;
    private List<OrderEntry> orderEntries = new ArrayList<>();
    private Integer takeLimit;
    private Integer skipOffset;
    private List<String> includes = new ArrayList<>();
    private List<String> selectFields;

    QueryBuilder(ModelMeta meta) {
        this.meta = meta;
    }

    public QueryBuilder<T> where(Function<WhereBuilder, Condition> whereFn) {
        WhereBuilder wb = new WhereBuilder(meta);
        this.whereCondition = whereFn.apply(wb);
        return this;
    }

    public QueryBuilder<T> orderBy(Consumer<OrderBuilder> orderFn) {
        OrderBuilder ob = new OrderBuilder(meta);
        orderFn.accept(ob);
        this.orderEntries = ob.build();
        return this;
    }

    public QueryBuilder<T> take(int limit) {
        this.takeLimit = limit;
        return this;
    }

    public QueryBuilder<T> skip(int offset) {
        this.skipOffset = offset;
        return this;
    }

    public QueryBuilder<T> include(String... relations) {
        this.includes.addAll(List.of(relations));
        return this;
    }

    public QueryBuilder<T> select(String... fields) {
        this.selectFields = List.of(fields);
        return this;
    }

    // -- Getters for SQLBuilder --

    public Condition whereCondition() { return whereCondition; }
    public List<OrderEntry> orderEntries() { return orderEntries; }
    public Integer takeLimit() { return takeLimit; }
    public Integer skipOffset() { return skipOffset; }
    public List<String> includes() { return includes; }
    public List<String> selectFields() { return selectFields; }
}
