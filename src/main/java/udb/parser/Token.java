package udb.parser;

public record Token(TokenType type, String value, int line) {

    public enum TokenType {
        // Keywords
        MODEL, ENUM, DATASOURCE, GENERATOR, EXTENDS,

        // Identifiers & literals
        IDENTIFIER, STRING, NUMBER, BOOLEAN,

        // Symbols
        LBRACE, RBRACE, LBRACKET, RBRACKET, LPAREN, RPAREN,
        AT, ATAT, COMMA, COLON, QUESTION,

        // Special
        NEWLINE, EOF
    }
}
