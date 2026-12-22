package javax.management;

/**
 * Stub Android : `javax.management` n'existe pas sur Android alors que
 * `org.apache.sshd.common.util.ExceptionUtils` référence ces deux types dans `peelException()`
 * (branche normalement ignorée quand `OsUtils.isAndroid()` vaut true).
 *
 * Fournir ces classes évite tout `NoClassDefFoundError` lors de la vérification / exécution
 * du bytecode Apache MINA SSHD sur l'ART d'Android.
 */
public class ReflectionException extends JMException {

    private final Exception targetException;

    public ReflectionException(Exception e) {
        this(e, (e == null) ? null : e.getMessage());
    }

    public ReflectionException(Exception e, String message) {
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
