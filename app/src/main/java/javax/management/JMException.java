package javax.management;

/**
 * Stub léger pour Android (qui retire javax.management.* du runtime ART).
 * Permet à Apache MINA SSHD (ExceptionUtils.peelException) de charger sans NoClassDefFoundError.
 */
public class JMException extends Exception {
    private static final long serialVersionUID = 3573864024097722040L;

    public JMException() {
        super();
    }

    public JMException(String msg) {
        super(msg);
    }
}
