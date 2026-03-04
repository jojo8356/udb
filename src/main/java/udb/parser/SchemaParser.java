package udb.parser;

import udb.exception.SchemaException;
import udb.parser.Token.TokenType;
import udb.parser.SchemaAST.*;

import java.util.*;

public final class SchemaParser {

    private final List<Token> tokens;
    private int pos = 0;

    public SchemaParser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public static SchemaAST parse(String source) {
        Lexer lexer = new Lexer(source);
        List<Token> tokens = lexer.tokenize();
        SchemaParser parser = new SchemaParser(tokens);
        return parser.parseSchema();
    }

    private SchemaAST parseSchema() {
        SchemaAST ast = new SchemaAST();
        List<ModelDef> models = new ArrayList<>();
        List<EnumDef> enums = new ArrayList<>();

        while (!isAtEnd()) {
            skipNewlines();
            if (isAtEnd()) break;

            Token token = peek();
            switch (token.type()) {
                case MODEL -> models.add(parseModel());
                case ENUM -> enums.add(parseEnum());
                case DATASOURCE -> ast.setDatasource(parseDatasource());
                case GENERATOR -> ast.setGenerator(parseGenerator());
                default -> throw error("Expected 'model', 'enum', 'datasource', or 'generator'");
            }
        }

        ast.setModels(models);
        ast.setEnums(enums);
        return ast;
    }

    // -- Model --

    private ModelDef parseModel() {
        expect(TokenType.MODEL);
        String name = expect(TokenType.IDENTIFIER).value();

        String parent = null;
        if (check(TokenType.EXTENDS)) {
            advance();
            parent = expect(TokenType.IDENTIFIER).value();
        }

        expect(TokenType.LBRACE);
        skipNewlines();

        List<FieldDef> fields = new ArrayList<>();
        List<ModelAttribute> modelAttrs = new ArrayList<>();

        while (!check(TokenType.RBRACE)) {
            skipNewlines();
            if (check(TokenType.RBRACE)) break;

            if (check(TokenType.ATAT)) {
                modelAttrs.add(parseModelAttribute());
            } else {
                fields.add(parseField());
            }
            skipNewlines();
        }

        expect(TokenType.RBRACE);
        return new ModelDef(name, parent, fields, modelAttrs);
    }

    private FieldDef parseField() {
        String name = expect(TokenType.IDENTIFIER).value();
        String typeName = expect(TokenType.IDENTIFIER).value();

        boolean isList = false;
        if (check(TokenType.LBRACKET)) {
            advance();
            expect(TokenType.RBRACKET);
            isList = true;
        }

        boolean nullable = false;
        if (check(TokenType.QUESTION)) {
            advance();
            nullable = true;
        }

        List<FieldAttribute> attrs = new ArrayList<>();
        while (check(TokenType.AT)) {
            attrs.add(parseFieldAttribute());
        }

        return new FieldDef(name, typeName, nullable, isList, attrs);
    }

    private FieldAttribute parseFieldAttribute() {
        expect(TokenType.AT);
        String name = expect(TokenType.IDENTIFIER).value();

        List<String> args = new ArrayList<>();
        if (check(TokenType.LPAREN)) {
            advance();
            while (!check(TokenType.RPAREN)) {
                // Handle key:value pairs or plain values
                if (check(TokenType.IDENTIFIER) && peekNext() != null && peekNext().type() == TokenType.COLON) {
                    // key: value format — skip key and colon, take value
                    advance(); // key
                    advance(); // colon
                }
                Token val = advance();
                args.add(val.value());

                if (check(TokenType.COMMA)) advance();
            }
            expect(TokenType.RPAREN);
        }

        return new FieldAttribute(name, args);
    }

    private ModelAttribute parseModelAttribute() {
        expect(TokenType.ATAT);
        String name = expect(TokenType.IDENTIFIER).value();

        List<String> args = new ArrayList<>();
        if (check(TokenType.LPAREN)) {
            advance();
            if (check(TokenType.LBRACKET)) {
                // @@index([field1, field2])
                advance();
                while (!check(TokenType.RBRACKET)) {
                    args.add(expect(TokenType.IDENTIFIER).value());
                    if (check(TokenType.COMMA)) advance();
                }
                expect(TokenType.RBRACKET);
            } else {
                while (!check(TokenType.RPAREN)) {
                    args.add(advance().value());
                    if (check(TokenType.COMMA)) advance();
                }
            }
            expect(TokenType.RPAREN);
        }

        return new ModelAttribute(name, args);
    }

    // -- Enum --

    private EnumDef parseEnum() {
        expect(TokenType.ENUM);
        String name = expect(TokenType.IDENTIFIER).value();
        expect(TokenType.LBRACE);
        skipNewlines();

        List<String> values = new ArrayList<>();
        while (!check(TokenType.RBRACE)) {
            skipNewlines();
            if (check(TokenType.RBRACE)) break;
            values.add(expect(TokenType.IDENTIFIER).value());
            skipNewlines();
        }

        expect(TokenType.RBRACE);
        return new EnumDef(name, values);
    }

    // -- Datasource --

    private DatasourceDef parseDatasource() {
        expect(TokenType.DATASOURCE);
        String name = expect(TokenType.IDENTIFIER).value();
        Map<String, String> props = parseBlockProperties();
        return new DatasourceDef(name, props);
    }

    // -- Generator --

    private GeneratorDef parseGenerator() {
        expect(TokenType.GENERATOR);
        String name = expect(TokenType.IDENTIFIER).value();
        Map<String, String> props = parseBlockProperties();
        return new GeneratorDef(name, props);
    }

    private Map<String, String> parseBlockProperties() {
        expect(TokenType.LBRACE);
        skipNewlines();

        Map<String, String> props = new LinkedHashMap<>();
        while (!check(TokenType.RBRACE)) {
            skipNewlines();
            if (check(TokenType.RBRACE)) break;

            String key = expect(TokenType.IDENTIFIER).value();

            // Value can follow directly or after a colon
            String value;
            Token next = peek();
            if (next.type() == TokenType.STRING) {
                value = advance().value();
            } else if (next.type() == TokenType.IDENTIFIER) {
                // env("...") or plain identifier
                String ident = advance().value();
                if ("env".equals(ident) && check(TokenType.LPAREN)) {
                    advance();
                    value = "env(" + expect(TokenType.STRING).value() + ")";
                    expect(TokenType.RPAREN);
                } else {
                    value = ident;
                }
            } else {
                value = advance().value();
            }

            props.put(key, value);
            skipNewlines();
        }

        expect(TokenType.RBRACE);
        return props;
    }

    // -- Helpers --

    private Token peek() {
        return tokens.get(pos);
    }

    private Token peekNext() {
        return pos + 1 < tokens.size() ? tokens.get(pos + 1) : null;
    }

    private Token advance() {
        Token t = tokens.get(pos);
        pos++;
        return t;
    }

    private boolean check(TokenType type) {
        return !isAtEnd() && peek().type() == type;
    }

    private Token expect(TokenType type) {
        if (check(type)) return advance();
        throw error("Expected " + type + " but got " + peek().type() + " ('" + peek().value() + "')");
    }

    private void skipNewlines() {
        while (!isAtEnd() && peek().type() == TokenType.NEWLINE) {
            pos++;
        }
    }

    private boolean isAtEnd() {
        return pos >= tokens.size() || tokens.get(pos).type() == TokenType.EOF;
    }

    private SchemaException error(String message) {
        int line = pos < tokens.size() ? tokens.get(pos).line() : -1;
        return new SchemaException("schema.udb:" + line + " - " + message);
    }
}
