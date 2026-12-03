# Sistema Farmacia — aplicación de escritorio

Sistema de compras, ventas, inventario y caja para farmacia, desarrollado en Java Swing en 2017.
Esta rama (`mejoras-app-escritorio`) parte de `master` y lo actualiza para que compile, se instale y funcione
de forma segura con herramientas actuales, **sin rediseñar la aplicación ni sus formularios**.

## Requisitos
- JDK 21 (por ejemplo Eclipse Temurin 21) y Maven 3.9+
- PostgreSQL 13 o superior (probado con 16)

## Compilar y ejecutar
```bash
mvn clean package                                   # target/sist-farmacia-escritorio-2.0.0.jar (incluye dependencias)
cp sistfarmacia.properties.ejemplo sistfarmacia.properties   # y complete la conexión
java -jar target/sist-farmacia-escritorio-2.0.0.jar
```
El proyecto se abre directamente en NetBeans (Archivo → Abrir proyecto, carpeta raíz: lo reconoce como
proyecto Maven). Los formularios `.form` siguen editables con el diseñador visual.

## Base de datos
Ejecutar, en este orden, sobre una base vacía (`db_farmacia`) con un usuario administrador:

| Script | Contenido |
|---|---|
| `src/modelo/bd_SistFarmaciaRespaldo.sql` | Esquema y datos (respaldo de abril de 2017). |
| `src/modelo/bd_SistFarmaciaFunciones.sql` | Funciones actualizadas después del respaldo. |
| `src/modelo/bd_SistFarmaciaMejoras.sql` | Mejoras 2026 (contraseñas bcrypt, corrección de movimientos). Idempotente. |

```bash
createdb db_farmacia
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaRespaldo.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaFunciones.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaMejoras.sql
```

`bd_SistFarmaciaCorregido.sql` se conserva como historia: no coincide con las funciones y **no** debe usarse
para instalar.

Se recomienda que la aplicación no use el superusuario `postgres` sino un usuario propio con permisos mínimos:
```sql
CREATE ROLE farmacia_app LOGIN PASSWORD '…';
GRANT CONNECT ON DATABASE db_farmacia TO farmacia_app;
GRANT USAGE ON SCHEMA public TO farmacia_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO farmacia_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO farmacia_app;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO farmacia_app;
```
Para asignar una clave nueva a un usuario del sistema: `SELECT establecerclave('usuario', 'ClaveNueva2026');`

## Configuración
`sistfarmacia.properties` (vea `sistfarmacia.properties.ejemplo`), buscado en este orden:
`-Dfarmacia.config=ruta`, la carpeta de ejecución y `~/.sist-farmacia/`. Las variables de entorno
`FARMACIA_DB_URL`, `FARMACIA_DB_USER`, `FARMACIA_DB_PASSWORD` y `FARMACIA_TEMA` (`claro`/`oscuro`) tienen prioridad.
El archivo está en `.gitignore`: las credenciales no se suben al repositorio.

## Qué cambió respecto de `master` (2017)

### Seguridad
- **Credenciales fuera del código**: la URL, el usuario `postgres` y su contraseña estaban escritos en
  `modelo/Conexion.java`. Ahora se leen de la configuración.
- **Contraseñas con bcrypt** en lugar de MD5 con sal fija (que se rompe en segundos). La migración es
  transparente: cada usuario pasa a bcrypt la próxima vez que inicia sesión, sin reiniciar claves.
- **Librerías sin vulnerabilidades conocidas**: el controlador PostgreSQL 42.0.0 (CVE-2022-21724, CVE-2024-1597,
  entre otras) pasa a 42.7.14; `org.json` de 2016 (CVE-2022-45688, CVE-2023-5072) a 20260719; commons-dbcp2 a 2.14.
  Se quitaron los JAR versionados en `lib/`: Maven descarga las versiones exactas.
- **Scripts SQL seguros de ejecutar**: `bd_SistFarmaciaFunciones.sql` contenía llamadas de prueba que modificaban
  datos al ejecutarse (`eliminarproveedor(1)`, `anularventas(3)`, `editarstockinventario(7, …)`, altas de prueba).
  Quedaron comentadas.

### Compatibilidad
- **Compila con JDK actuales**: tres formularios importaban `com.sun.glass.events.KeyEvent`, clase interna de JavaFX
  que solo existía en el JDK 8 de Oracle; se usa `java.awt.event.KeyEvent`.
- **Build con Maven** en lugar de Ant/NetBeans con rutas de Windows y `AbsoluteLayout` tomado de la instalación local
  del IDE. Genera un JAR ejecutable con todas las dependencias.
- **APIs obsoletas reemplazadas**: `BigDecimal.ROUND_*` → `RoundingMode`, `new Locale(…)` → `Locale.of(…)`,
  `Dialog.show()` → `setVisible(true)`, `Date.getYear()` → `java.time`.
- **PostgreSQL 16**: el respaldo y las funciones cargan sin errores y los `DROP FUNCTION` son idempotentes.

### Errores corregidos
- **Permisos de menú**: un `;` faltante en el script de funciones impedía crear `cargarpermisos()`.
- **Movimientos de inventario**: `editarstockinventario()` y `obtenermovimientos()` usaban columnas (`cantidad`,
  `fecha`) que la tabla no tenía, y el tipo del id no coincidía; fallaban siempre al ejecutarse.
- **Validación de mayoría de edad**: solo restaba años, así que alguien de 17 que cumple 18 en diciembre pasaba
  desde enero. Ahora calcula la edad exacta.

### Experiencia de uso
- **Apariencia moderna** con FlatLaf (tema claro u oscuro) en lugar de Nimbus, con escalado correcto en pantallas
  de alta densidad, sin modificar los formularios.
- **Mensaje de conexión útil**: si la base de datos no responde, indica la URL, la causa y dónde configurarla.
- **Pool de conexiones acotado**: máximo de conexiones, validación antes de usar y espera máxima de 10 s
  (antes la interfaz podía quedar congelada indefinidamente).

## Verificación automática
`.github/workflows/escritorio.yml` compila con JDK 21 y arma la base con los tres scripts en PostgreSQL 16,
comprobando con `src/modelo/bd_verificacion.sql` el login, la migración MD5 → bcrypt, `cargarpermisos()` y
`obtenermovimientos()`. El JAR queda como artefacto descargable de cada ejecución.
