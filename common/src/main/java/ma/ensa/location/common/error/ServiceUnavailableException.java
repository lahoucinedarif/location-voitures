package ma.ensa.location.common.error;

/** Service dépendant injoignable : 503. */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
