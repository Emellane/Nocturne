package javax.management;

/**
 * Stub Android de `javax.management.MBeanException` (absent du framework Android).
 * Voir {@link ReflectionException} pour l'explication.
 */
public class MBeanException extends JMException {

    private final Exception targetException;

    public MBeanException(Exception e) {
        this(e, (e == null) ? null : e.getMessage());
    }

    public MBeanException(Exception e, String message) {
        super(message);
        if (e != null) {
            initCause(e);
        }
        this.targetException = e;
    }

    public Exception getTargetException() {
        return targetException;
    }
}
