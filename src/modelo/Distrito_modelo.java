/*
 * Sistema Farmacia - división territorial vigente (Ley Especial para la
 * Reestructuración Municipal, en vigor desde el 1 de mayo de 2024).
 */
package modelo;

import configuracion.Gestionar;
import entidades.Departamento;
import entidades.Distrito;
import entidades.Municipio;
import entidades.Persona;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;

/**
 * División territorial: 14 departamentos, 44 municipios y 262 distritos.
 * Se carga completa con una sola consulta y se conserva en memoria (cambia solo por ley).
 */
public class Distrito_modelo {

    private static List<Departamento> division;
    private static final Map<Integer, Distrito> distritosPorId = new HashMap<>();

    /** Departamentos con sus municipios y distritos, ordenados por código oficial. */
    public synchronized List<Departamento> ListarDivision() {
        if (division == null) {
            division = cargar();
        }
        return Collections.unmodifiableList(division);
    }

    public synchronized Distrito Buscar(int idDistrito) {
        ListarDivision();
        return distritosPorId.get(idDistrito);
    }

    /** Distrito de residencia de una persona (cliente o empleado), enlazado al catálogo en memoria. */
    public Distrito ListarDistrito(Persona pPersona) {
        Distrito distrito = null;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerdistritopersona(?) }")) {
            cmd.setInt(1, pPersona.getIdPersona());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    if (resultado.next()) {
                        distrito = Buscar(resultado.getInt("codigo"));
                    }
                }
            }
        } catch (SQLException ex) {
            mostrarError(ex);
        }
        return distrito;
    }

    private List<Departamento> cargar() {
        Map<Integer, Departamento> deptos = new LinkedHashMap<>();
        Map<Integer, Municipio> municipios = new HashMap<>();
        distritosPorId.clear();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerdivisionterritorial() }")) {
            if (cmd.execute()) {
                try (ResultSet r = cmd.getResultSet()) {
                    while (r.next()) {
                        Departamento d = deptos.computeIfAbsent(r.getInt("iddepto"), id -> {
                            Departamento nuevo = new Departamento(id);
                            nuevo.setEstado(true);
                            nuevo.setMunicipios(new ArrayList<>());
                            return nuevo;
                        });
                        d.setCodigo(r.getString("coddepto"));
                        d.setNombre(r.getString("departamento"));

                        int idMuni = r.getInt("idmuni");
                        Municipio m = municipios.get(idMuni);
                        if (m == null) {
                            m = new Municipio(idMuni, r.getString("municipio"), true);
                            m.setCodigo(r.getString("codmuni"));
                            m.setDepartamento(d);
                            municipios.put(idMuni, m);
                            d.getMunicipios().add(m);
                        }

                        Distrito x = new Distrito(r.getInt("iddist"), r.getString("coddist"), r.getString("distrito"), m);
                        m.getDistritos().add(x);
                        distritosPorId.put(x.getId(), x);
                    }
                }
            }
        } catch (SQLException ex) {
            mostrarError(ex);
            return new ArrayList<>();
        }
        return new ArrayList<>(deptos.values());
    }

    private void mostrarError(SQLException ex) {
        JOptionPane.showMessageDialog(
                null,
                "No se pudo cargar la división territorial (departamentos, municipios y distritos):\n"
                + ex.getMessage()
                + "\n\nVerifique que se aplicó el script bd_SistFarmaciaDistritos.sql.",
                new Gestionar().Leer("Empresa", "nombre"),
                JOptionPane.ERROR_MESSAGE);
    }
}
