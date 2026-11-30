package at.fhtw.swen.batch.service.exception;

public class InvalidAccessLogException extends RuntimeException {

    public InvalidAccessLogException(String message) {
        super(message);
    }

    public InvalidAccessLogException(String message, Throwable cause) {
        super(message, cause);
    }
}