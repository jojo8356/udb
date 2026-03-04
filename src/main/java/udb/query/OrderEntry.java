package udb.query;

public record OrderEntry(String columnName, Direction direction) {

    public enum Direction {
        ASC, DESC
    }
}
