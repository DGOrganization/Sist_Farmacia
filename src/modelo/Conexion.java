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
    private static final BasicDataSource pool = new BasicDataSource();
    static {     
        pool.setDriverClassName("org.postgresql.Driver");
        pool.setUrl(ConfigConexion.url());
        pool.setUsername(ConfigConexion.usuario());
        pool.setPassword(ConfigConexion.clave());
        pool.setInitialSize(1);
        pool.setMaxTotal(8);
        pool.setMaxIdle(4);
        pool.setMaxWait(Duration.ofSeconds(10));
        pool.setValidationQuery("SELECT 1");
        pool.setTestOnBorrow(true);
        pool.setConnectionProperties("ApplicationName=SistFarmacia-Escritorio");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                pool.close();
            } catch (SQLException ex) {
                System.err.println("Error al cerrar el pool: " + ex.getMessage());
            }
        }));
    }
    
    public Conexion(){
    }

    public Connection getConnection() throws SQLException {
        return pool.getConnection();
    }
}
