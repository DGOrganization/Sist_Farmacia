package configuracion;

/** Versión de la aplicación y de la base de datos que espera. */
public final class Version {

    /**
     * Versión de las funciones de la base de datos que necesita esta aplicación: la función
     * versionbd() del script de mejoras devuelve el mismo texto cuando el script está al día.
     */
    public static final String BASE_DATOS = "2026.13";

    private Version() {
    }

    /** Versión del programa (del manifiesto del .jar; "desarrollo" al ejecutarse desde el IDE). */
    public static String aplicacion() {
        String v = Version.class.getPackage().getImplementationVersion();
        return v == null ? "desarrollo" : v;
    }
}
