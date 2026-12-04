/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.ConfigConexion;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import org.apache.commons.dbcp2.BasicDataSource;


/**
 * Pool de conexiones a PostgreSQL.
 *
 * Mejoras 2026: las credenciales ya no están en el código (ver ConfigConexion y
 * sistfarmacia.properties.ejemplo), el pool tiene límites, valida las conexiones
 * antes de entregarlas y no deja esperando la interfaz indefinidamente.
 *
 * @author dakrpastiursSennin
 */
public final class Conexion {
    private static volatile BasicDataSource pool = crear();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> cerrar(pool)));
    }

    private static BasicDataSource crear() {
        BasicDataSource ds = new BasicDataSource();
        ds.setDriverClassName("org.postgresql.Driver");
        ds.setUrl(ConfigConexion.url());
        ds.setUsername(ConfigConexion.usuario());
        ds.setPassword(ConfigConexion.clave());
        ds.setInitialSize(1);
        ds.setMaxTotal(8);
        ds.setMaxIdle(4);
        ds.setMaxWait(Duration.ofSeconds(10));
        ds.setValidationQuery("SELECT 1");
        ds.setTestOnBorrow(true);
        ds.setConnectionProperties("ApplicationName=SistFarmacia-Escritorio");
        return ds;
    }

    private static void cerrar(BasicDataSource ds) {
        try {
            ds.close();
        } catch (SQLException ex) {
            System.err.println("Error al cerrar el pool: " + ex.getMessage());
        }
    }

    /** Vuelve a crear el pool con la configuración actual (tras cambiarla en el asistente o restaurar). */
    public static synchronized void reiniciar() {
        BasicDataSource anterior = pool;
        pool = crear();
        cerrar(anterior);
    }

    public Conexion(){
    }

    public Connection getConnection() throws SQLException {
        return pool.getConnection();
    }
}
