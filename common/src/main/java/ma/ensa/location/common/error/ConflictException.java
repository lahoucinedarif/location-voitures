package ma.ensa.location.common.error;

/** Conflit avec l'état existant (doublon, période déjà réservée) : 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
