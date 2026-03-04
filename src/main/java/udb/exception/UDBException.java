package udb.exception;

public class UDBException extends RuntimeException {

    public UDBException(String message) {
        super(message);
    }

    public UDBException(String message, Throwable cause) {
        super(message, cause);
    }
}
