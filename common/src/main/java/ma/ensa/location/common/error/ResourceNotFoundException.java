package ma.ensa.location.common.error;

/** Ressource absente : 404. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
