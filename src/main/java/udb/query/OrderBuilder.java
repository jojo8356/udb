package udb.query;

import udb.schema.FieldMeta;
import udb.schema.ModelMeta;

import java.util.ArrayList;
import java.util.List;

public final class OrderBuilder {

    private final ModelMeta meta;
    private final List<OrderEntry> entries = new ArrayList<>();

    OrderBuilder(ModelMeta meta) {
        this.meta = meta;
    }

    public OrderFieldRef field(String name) {
        FieldMeta fm = meta.fieldByName(name);
        return new OrderFieldRef(fm.columnName());
    }

    List<OrderEntry> build() {
        return List.copyOf(entries);
    }

    public final class OrderFieldRef {
        private final String columnName;

        OrderFieldRef(String columnName) {
            this.columnName = columnName;
        }

        public OrderBuilder asc() {
            entries.add(new OrderEntry(columnName, OrderEntry.Direction.ASC));
            return OrderBuilder.this;
        }

        public OrderBuilder desc() {
            entries.add(new OrderEntry(columnName, OrderEntry.Direction.DESC));
            return OrderBuilder.this;
        }
    }
}
