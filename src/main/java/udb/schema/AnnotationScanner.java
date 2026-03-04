package udb.schema;

import udb.annotation.*;
import udb.exception.SchemaException;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class AnnotationScanner {

    private AnnotationScanner() {}

    public static ModelMeta scan(Class<?> clazz) {
        Model model = clazz.getAnnotation(Model.class);
        if (model == null) {
            throw new SchemaException("Class " + clazz.getName() + " is not annotated with @Model");
        }

        String tableName = model.table().isEmpty()
                ? toSnakeCase(clazz.getSimpleName()) + "s"
                : model.table();

        // Check for @MapName on class
        MapName mapName = clazz.getAnnotation(MapName.class);
        if (mapName != null) {
            tableName = mapName.value();
        }

        List<FieldMeta> fields = new ArrayList<>();
        List<RelationMeta> relations = new ArrayList<>();
        FieldMeta idField = null;

        for (Field f : getAllFields(clazz)) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (Modifier.isTransient(f.getModifiers())) continue;

            Class<?> fieldType = f.getType();

            // Skip relation fields (List<X> or @Model-annotated types)
            if (List.class.isAssignableFrom(fieldType)) {
                Class<?> elementType = getListElementType(f);
                if (elementType != null && elementType.isAnnotationPresent(Model.class)) {
                    relations.add(new RelationMeta(f, f.getName(), RelationType.ONE_TO_MANY,
                            elementType, null, null));
                    continue;
                }
            }
            if (fieldType.isAnnotationPresent(Model.class)) {
                boolean isUnique = f.isAnnotationPresent(Unique.class);
                RelationType relType = isUnique ? RelationType.ONE_TO_ONE : RelationType.MANY_TO_ONE;
                String fkCol = toSnakeCase(f.getName()) + "_id";
                relations.add(new RelationMeta(f, f.getName(), relType, fieldType, fkCol, null));
                continue;
            }

            FieldMeta fm = buildFieldMeta(f);
            fields.add(fm);

            if (fm.isId()) {
                if (idField != null) {
                    throw new SchemaException("Multiple @Id fields in " + clazz.getSimpleName());
                }
                idField = fm;
            }
        }

        if (idField == null) {
            throw new SchemaException("No @Id field found in " + clazz.getSimpleName());
        }

        return new ModelMeta(clazz, tableName, fields, idField, relations);
    }

    private static FieldMeta buildFieldMeta(Field f) {
        String name = f.getName();

        // Column name: @MapName or auto snake_case
        MapName mapName = f.getAnnotation(MapName.class);
        String columnName = mapName != null ? mapName.value() : toSnakeCase(name);

        Id id = f.getAnnotation(Id.class);
        boolean isId = id != null;
        boolean autoIncrement = isId && id.auto();

        boolean unique = f.isAnnotationPresent(Unique.class);
        boolean text = f.isAnnotationPresent(Text.class);
        boolean updatedAt = f.isAnnotationPresent(UpdatedAt.class);

        // Nullable: wrapper types (Integer, Long, etc.) or @Nullable annotation
        boolean nullable = f.isAnnotationPresent(Nullable.class) || isWrapperType(f.getType());

        Default def = f.getAnnotation(Default.class);
        String defaultValue = def != null ? def.value() : null;

        Length length = f.getAnnotation(Length.class);
        int lengthMin = length != null ? length.min() : 0;
        int lengthMax = length != null ? length.max() : 255;

        f.setAccessible(true);

        return new FieldMeta(f, name, columnName, f.getType(),
                isId, autoIncrement, unique, nullable, text, updatedAt,
                defaultValue, lengthMin, lengthMax);
    }

    private static List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            for (Field f : current.getDeclaredFields()) {
                fields.add(f);
            }
            current = current.getSuperclass();
        }
        return fields;
    }

    private static Class<?> getListElementType(Field f) {
        if (f.getGenericType() instanceof ParameterizedType pt) {
            var args = pt.getActualTypeArguments();
            if (args.length == 1 && args[0] instanceof Class<?> c) {
                return c;
            }
        }
        return null;
    }

    private static boolean isWrapperType(Class<?> type) {
        return type == Integer.class || type == Long.class || type == Double.class
                || type == Float.class || type == Boolean.class || type == Short.class
                || type == Byte.class || type == Character.class
                || type == String.class
                || type == LocalDateTime.class || type == LocalDate.class;
    }

    public static String toSnakeCase(String camelCase) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < camelCase.length(); i++) {
            char c = camelCase.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) sb.append('_');
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
