package udb.parser;

import udb.exception.SchemaException;
import udb.parser.Token.TokenType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class Lexer {

    private static final Set<String> KEYWORDS = Set.of(
            "model", "enum", "datasource", "generator", "extends"
    );

    private final String source;
    private int pos = 0;
    private int line = 1;

    public Lexer(String source) {
        this.source = source;
    }

    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();

        while (pos < source.length()) {
            char c = source.charAt(pos);

            // Skip whitespace (except newlines)
            if (c == ' ' || c == '\t' || c == '\r') {
                pos++;
                continue;
            }

            // Newlines
            if (c == '\n') {
                tokens.add(new Token(TokenType.NEWLINE, "\n", line));
                line++;
                pos++;
                continue;
            }

            // Comments
            if (c == '/' && pos + 1 < source.length() && source.charAt(pos + 1) == '/') {
                while (pos < source.length() && source.charAt(pos) != '\n') pos++;
                continue;
            }

            // Strings
            if (c == '"') {
                tokens.add(readString());
                continue;
            }

            // Numbers
            if (Character.isDigit(c) || (c == '-' && pos + 1 < source.length() && Character.isDigit(source.charAt(pos + 1)))) {
                tokens.add(readNumber());
                continue;
            }

            // Identifiers & keywords
            if (Character.isLetter(c) || c == '_') {
                tokens.add(readIdentifier());
                continue;
            }

            // Symbols
            switch (c) {
                case '{' -> { tokens.add(new Token(TokenType.LBRACE, "{", line)); pos++; }
                case '}' -> { tokens.add(new Token(TokenType.RBRACE, "}", line)); pos++; }
                case '[' -> { tokens.add(new Token(TokenType.LBRACKET, "[", line)); pos++; }
                case ']' -> { tokens.add(new Token(TokenType.RBRACKET, "]", line)); pos++; }
                case '(' -> { tokens.add(new Token(TokenType.LPAREN, "(", line)); pos++; }
                case ')' -> { tokens.add(new Token(TokenType.RPAREN, ")", line)); pos++; }
                case ',' -> { tokens.add(new Token(TokenType.COMMA, ",", line)); pos++; }
                case ':' -> { tokens.add(new Token(TokenType.COLON, ":", line)); pos++; }
                case '?' -> { tokens.add(new Token(TokenType.QUESTION, "?", line)); pos++; }
                case '@' -> {
                    if (pos + 1 < source.length() && source.charAt(pos + 1) == '@') {
                        tokens.add(new Token(TokenType.ATAT, "@@", line));
                        pos += 2;
                    } else {
                        tokens.add(new Token(TokenType.AT, "@", line));
                        pos++;
                    }
                }
                default -> throw new SchemaException("schema.udb:" + line + " - Unexpected character: '" + c + "'");
            }
        }

        tokens.add(new Token(TokenType.EOF, "", line));
        return tokens;
    }

    private Token readString() {
        pos++; // skip opening quote
        StringBuilder sb = new StringBuilder();
        while (pos < source.length() && source.charAt(pos) != '"') {
            if (source.charAt(pos) == '\\' && pos + 1 < source.length()) {
                pos++;
                sb.append(source.charAt(pos));
            } else {
                sb.append(source.charAt(pos));
            }
            pos++;
        }
        if (pos >= source.length()) {
            throw new SchemaException("schema.udb:" + line + " - Unterminated string");
        }
        pos++; // skip closing quote
        return new Token(TokenType.STRING, sb.toString(), line);
    }

    private Token readNumber() {
        StringBuilder sb = new StringBuilder();
        if (source.charAt(pos) == '-') {
            sb.append('-');
            pos++;
        }
        while (pos < source.length() && (Character.isDigit(source.charAt(pos)) || source.charAt(pos) == '.')) {
            sb.append(source.charAt(pos));
            pos++;
        }
        return new Token(TokenType.NUMBER, sb.toString(), line);
    }

    private Token readIdentifier() {
        StringBuilder sb = new StringBuilder();
        while (pos < source.length() && (Character.isLetterOrDigit(source.charAt(pos)) || source.charAt(pos) == '_')) {
            sb.append(source.charAt(pos));
            pos++;
        }
        String value = sb.toString();

        // Boolean literals
        if ("true".equals(value) || "false".equals(value)) {
            return new Token(TokenType.BOOLEAN, value, line);
        }

        // Keywords
        if (KEYWORDS.contains(value)) {
            TokenType type = switch (value) {
                case "model" -> TokenType.MODEL;
                case "enum" -> TokenType.ENUM;
                case "datasource" -> TokenType.DATASOURCE;
                case "generator" -> TokenType.GENERATOR;
                case "extends" -> TokenType.EXTENDS;
                default -> TokenType.IDENTIFIER;
            };
            return new Token(type, value, line);
        }

        return new Token(TokenType.IDENTIFIER, value, line);
    }
}
