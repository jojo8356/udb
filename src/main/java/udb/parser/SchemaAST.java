package udb.parser;

import java.util.List;
import java.util.Map;

public final class SchemaAST {

    private List<ModelDef> models = List.of();
    private List<EnumDef> enums = List.of();
    private DatasourceDef datasource;
    private GeneratorDef generator;

    public List<ModelDef> models() { return models; }
    public List<EnumDef> enums() { return enums; }
    public DatasourceDef datasource() { return datasource; }
    public GeneratorDef generator() { return generator; }

    void setModels(List<ModelDef> models) { this.models = models; }
    void setEnums(List<EnumDef> enums) { this.enums = enums; }
    void setDatasource(DatasourceDef ds) { this.datasource = ds; }
    void setGenerator(GeneratorDef gen) { this.generator = gen; }

    // -- Model --

    public record ModelDef(String name, String parent, List<FieldDef> fields, List<ModelAttribute> attributes) {}

    public record FieldDef(String name, String typeName, boolean nullable, boolean isList,
                           List<FieldAttribute> attributes) {}

    public record FieldAttribute(String name, List<String> args) {
        public FieldAttribute(String name) {
            this(name, List.of());
        }
        public String arg(int index) {
            return index < args.size() ? args.get(index) : null;
        }
    }

    public record ModelAttribute(String name, List<String> args) {}

    // -- Enum --

    public record EnumDef(String name, List<String> values) {}

    // -- Datasource --

    public record DatasourceDef(String name, Map<String, String> properties) {
        public String driver() { return properties.getOrDefault("driver", ""); }
        public String url() { return properties.getOrDefault("url", ""); }
    }

    // -- Generator --

    public record GeneratorDef(String name, Map<String, String> properties) {
        public String output() { return properties.getOrDefault("output", ""); }
        public String packageName() { return properties.getOrDefault("package", ""); }
    }
}
