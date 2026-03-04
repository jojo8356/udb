package udb.codegen;

import udb.parser.SchemaAST;
import udb.parser.SchemaAST.*;

import java.util.*;

public final class CodeGenerator {

    private final SchemaAST ast;
    private final String packageName;

    public CodeGenerator(SchemaAST ast, String packageName) {
        this.ast = ast;
        this.packageName = packageName;
    }

    public Map<String, String> generate() {
        Map<String, String> files = new LinkedHashMap<>();

        // Generate model classes
        for (ModelDef model : ast.models()) {
            files.put(model.name() + ".java", generateModel(model));
        }

        // Generate enum classes
        for (EnumDef enumDef : ast.enums()) {
            files.put(enumDef.name() + ".java", generateEnum(enumDef));
        }

        // Generate UDBClient
        files.put("UDBClient.java", generateClient());

        return files;
    }

    // -- Model class --

    private String generateModel(ModelDef model) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(packageName).append(";\n\n");
        sb.append("import udb.annotation.*;\n\n");

        // Model annotation
        String tableName = toSnakeCase(model.name()) + "s";
        for (ModelAttribute attr : model.attributes()) {
            if ("map".equals(attr.name()) && !attr.args().isEmpty()) {
                tableName = attr.args().getFirst();
            }
        }
        sb.append("@Model(table = \"").append(tableName).append("\")\n");

        // Class declaration
        sb.append("public class ").append(model.name());
        if (model.parent() != null) {
            sb.append(" extends ").append(model.parent());
        }
        sb.append(" {\n\n");

        // Fields
        for (FieldDef field : model.fields()) {
            generateFieldAnnotations(sb, field);
            String javaType = mapType(field.typeName(), field.nullable(), field.isList());
            sb.append("    ").append(javaType).append(" ").append(field.name()).append(";\n");
        }

        // No-arg constructor
        sb.append("\n    public ").append(model.name()).append("() {}\n");

        // Getters and setters
        for (FieldDef field : model.fields()) {
            if (field.isList()) continue; // Skip relation lists
            String javaType = mapType(field.typeName(), field.nullable(), false);
            String capName = capitalize(field.name());

            // Getter
            sb.append("\n    public ").append(javaType).append(" get").append(capName).append("() { return ").append(field.name()).append("; }");
            // Setter
            sb.append("\n    public void set").append(capName).append("(").append(javaType).append(" ").append(field.name()).append(") { this.").append(field.name()).append(" = ").append(field.name()).append("; }");
        }

        sb.append("\n}\n");
        return sb.toString();
    }

    private void generateFieldAnnotations(StringBuilder sb, FieldDef field) {
        for (FieldAttribute attr : field.attributes()) {
            switch (attr.name()) {
                case "id" -> sb.append("    @Id");
                case "auto" -> { /* handled with @Id */ }
                case "unique" -> sb.append("    @Unique");
                case "text" -> sb.append("    @Text");
                case "updatedAt" -> sb.append("    @UpdatedAt");
                case "default" -> {
                    String val = attr.arg(0);
                    if (val != null) sb.append("    @Default(\"").append(val).append("\")");
                }
                case "length" -> {
                    String max = attr.arg(0);
                    if (max != null) sb.append("    @Length(max = ").append(max).append(")");
                }
                case "map" -> {
                    String name = attr.arg(0);
                    if (name != null) sb.append("    @MapName(\"").append(name).append("\")");
                }
                default -> { /* ignore unknown attributes */ }
            }
            sb.append("\n");
        }
        if (field.nullable()) {
            sb.append("    @Nullable\n");
        }
    }

    // -- Enum class --

    private String generateEnum(EnumDef enumDef) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(packageName).append(";\n\n");
        sb.append("public enum ").append(enumDef.name()).append(" {\n");
        sb.append("    ").append(String.join(", ", enumDef.values()));
        sb.append("\n}\n");
        return sb.toString();
    }

    // -- UDBClient --

    private String generateClient() {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(packageName).append(";\n\n");
        sb.append("import udb.UDB;\n");
        sb.append("import udb.UDBConfig;\n");
        sb.append("import udb.query.ModelAccessor;\n\n");
        sb.append("public final class UDBClient extends UDB {\n\n");

        // Model accessor fields
        for (ModelDef model : ast.models()) {
            String fieldName = Character.toLowerCase(model.name().charAt(0)) + model.name().substring(1);
            sb.append("    public final ModelAccessor<").append(model.name()).append("> ").append(fieldName).append(";\n");
        }

        // Constructor
        sb.append("\n    private UDBClient(UDBConfig config) {\n");
        sb.append("        super(config);\n");
        for (ModelDef model : ast.models()) {
            String fieldName = Character.toLowerCase(model.name().charAt(0)) + model.name().substring(1);
            sb.append("        this.").append(fieldName).append(" = model(").append(model.name()).append(".class);\n");
        }
        sb.append("    }\n");

        // Factory method
        sb.append("\n    public static UDBClient connect(UDBConfig config) {\n");
        sb.append("        return new UDBClient(config);\n");
        sb.append("    }\n");

        sb.append("}\n");
        return sb.toString();
    }

    // -- Type mapping --

    private String mapType(String udbType, boolean nullable, boolean isList) {
        if (isList) {
            String inner = mapType(udbType, false, false);
            return "java.util.List<" + inner + ">";
        }

        return switch (udbType) {
            case "Int" -> nullable ? "Integer" : "int";
            case "Long" -> nullable ? "Long" : "long";
            case "Float" -> nullable ? "Float" : "float";
            case "Double" -> nullable ? "Double" : "double";
            case "Boolean" -> nullable ? "Boolean" : "boolean";
            case "String" -> "String";
            case "DateTime" -> "java.time.LocalDateTime";
            case "Date" -> "java.time.LocalDate";
            case "Bytes" -> "byte[]";
            case "Json" -> "String";
            default -> udbType; // Model reference or enum
        };
    }

    // -- Utilities --

    private static String toSnakeCase(String camelCase) {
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

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
