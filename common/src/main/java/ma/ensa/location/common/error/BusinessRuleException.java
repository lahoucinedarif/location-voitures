package ma.ensa.location.common.error;

/** Règle métier non respectée : 422. */
public class BusinessRuleException extends RuntimeException {
    public BusinessRuleException(String message) {
        super(message);
    }
}
