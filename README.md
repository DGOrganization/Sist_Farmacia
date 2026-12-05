# Sistema Farmacia — aplicación de escritorio

Sistema de compras, ventas, inventario y caja para farmacia, desarrollado en Java Swing en 2017.
Esta rama (`mejoras-app-escritorio`) parte de `master` y lo actualiza para que compile, se instale y funcione
de forma segura con herramientas actuales, **sin rediseñar la aplicación ni sus formularios**.

## Instalar en Windows (sin compilar)
1. Descargue el instalador desde GitHub: pestaña **Actions** → la última ejecución correcta de *Escritorio* en esta
   rama → artefacto **instalador-windows**. Trae `SistFarmacia-2.0.0.exe` (instalador) y `SistFarmacia-portatil.zip`
   (se descomprime y se usa sin instalar). Ambos incluyen su propio Java: no hace falta instalar Java.
2. Ejecute el instalador (no pide permisos de administrador: se instala para el usuario actual) y abra
   *Sistema de Farmacia* desde el menú Inicio o el escritorio.
3. Necesita PostgreSQL (13 o superior) en ese equipo o en otro de la red, instalado desde postgresql.org o con Docker.
4. Si la aplicación no encuentra la base de datos, en el inicio de sesión ofrece **Configurar base de datos…**: escriba
   el servidor, la base y el usuario de la aplicación; en la parte 2, el usuario administrador de PostgreSQL
   (`postgres`) y su contraseña, y pulse **Crear base de datos nueva** (crea la base, el usuario de la aplicación con
   permisos mínimos y carga todos los scripts) o **Actualizar base existente** (si ya tiene una base de una versión
   anterior). Después inicie sesión con `darkps` y la clave que escribió.

Los archivos de la aplicación (`Empresa.properties`, `Terminal.properties`, `sistfarmacia.properties`, imágenes de
productos y respaldos) se guardan en la carpeta `.sist-farmacia` del usuario (`C:\Users\<usuario>\.sist-farmacia`).
Si la aplicación se ejecuta desde una carpeta que ya tiene `Empresa.properties` (instalaciones anteriores o desarrollo),
se sigue usando esa carpeta. `-Dfarmacia.datos=ruta` elige otra.

Para armar el instalador en un equipo propio: `mvn package` y luego `bash instalador/empaquetar.sh exe` en Windows
con WiX Toolset 3 (o `bash instalador/empaquetar.sh app-image` para la versión portátil, en cualquier sistema).

## Requisitos (para compilar)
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
| `src/modelo/bd_SistFarmaciaMejoras.sql` | Mejoras 2026: contraseñas bcrypt, movimientos, tipos de venta, menús y permisos, secuencias, turnos de caja, consumidor final, numeración de documentos, usuarios, ajustes de inventario, compras y unidades, alertas, bodegas y traslados, historial y actualización de precios, importación desde Excel, reportes y kárdex, lotes y vencimientos, devoluciones parciales y cajas. Idempotente. |
| `src/modelo/bd_SistFarmaciaDistritos.sql` | División territorial vigente (14 departamentos, 44 municipios, 262 distritos) y migración de las direcciones. Idempotente. |

```bash
createdb db_farmacia
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaRespaldo.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaFunciones.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaMejoras.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaDistritos.sql
```

La forma más simple es el asistente de la aplicación (**Configuración > Base de Datos**, o *Configurar base de
datos…* en el inicio de sesión): crea la base y el usuario de la aplicación y ejecuta los scripts, que van incluidos
en el programa. Los comandos siguientes hacen lo mismo con `psql`.

**Actualizar una base ya instalada** (por ejemplo, la creada con una versión anterior de esta rama): desde el asistente
(*Actualizar base existente*) o volviendo a ejecutar los dos últimos scripts (las funciones de caja, ventas, usuarios, inventario y compras están en el de Mejoras). Son idempotentes y conservan los datos; el de distritos traslada cada cliente y
empleado del municipio antiguo al distrito del mismo nombre y se detiene sin cambiar nada si alguno no tiene equivalente.
```bash
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaMejoras.sql
psql -d db_farmacia -f src/modelo/bd_SistFarmaciaDistritos.sql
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
`-Dfarmacia.config=ruta`, la carpeta de ejecución, la carpeta de datos y `~/.sist-farmacia/`. El asistente de base de
datos lo crea o lo modifica. Las variables de entorno
`FARMACIA_DB_URL`, `FARMACIA_DB_USER`, `FARMACIA_DB_PASSWORD` y `FARMACIA_TEMA` (`claro`/`oscuro`) tienen prioridad.
El archivo está en `.gitignore`: las credenciales no se suben al repositorio.

`Terminal.properties` (carpeta de datos) guarda lo propio de cada equipo y se crea solo desde
*Configuración > Configurar Impresora*: la caja en la que vende (`caja`, 1 por defecto), la impresora de tickets
(`impresora.tickets`), la de facturas y crédito fiscal (`impresora.documentos`; vacío = predeterminada de Windows), el
ancho del papel del ticket (`ticket.ancho`: 58 u 80) y si se imprime solo al vender (`imprimir.automatico`).
*Inicio > Apariencia* guarda ahí mismo el tema (`apariencia.tema`), los íconos (`apariencia.iconos`:
`MINIMALISTAS`, `CLASICOS` o `NINGUNO`) y el tamaño del texto (`apariencia.texto`: 100, 115 o 130). Las variables
`FARMACIA_TEMA`, `FARMACIA_ICONOS` y `FARMACIA_TEXTO` tienen prioridad.

## Apariencia
*Inicio > Apariencia* (todos los usuarios, sin permiso especial) cambia el aspecto de **este equipo**. Cada opción se
ve al instante en todas las pantallas abiertas; *Aceptar* la guarda y *Cancelar* deja todo como estaba.

| Opción | Valores |
|---|---|
| Tema | **Claro** (locales iluminados) u **Oscuro** (descansa la vista en turnos largos) |
| Íconos | **Minimalistas**: íconos de línea de un solo color que siguen al tema · **Clásicos**: los íconos de colores de siempre · **Sin íconos**: solo texto en botones y menús (los botones que no tienen texto conservan su ícono) |
| Tamaño del texto | Normal, Grande (115 %) o Muy grande (130 %) |

*Restablecer* vuelve a claro, minimalistas y texto normal.

Además, sin tocar los formularios de NetBeans, todas las pantallas comparten un mismo estilo (`Vista/Estilo.java`):
- **Una sola tipografía**: Tahoma, Segoe UI, Trebuchet y Lucida pasan a la fuente del sistema, con el tamaño
  original del formulario (el texto sigue cabiendo en su lugar).
- **Colores por función**: las barras grises o verdes de botones pasan a una banda neutra con una línea fina; los
  encabezados azules usan el color de acento (verde azulado) con texto blanco; los textos rojos, verdes o azules usan
  los colores de peligro, éxito o acento del tema, legibles en claro y en oscuro.
- **Botón principal destacado**: Guardar, Aceptar, Entrar y Seleccionar van rellenos con el acento; el ícono de
  Borrar/Quitar va en rojo.
- **Tablas más legibles**: filas más altas, sin líneas verticales, filas alternas suaves y selección con el acento
  (antes un gris oscuro con texto negro en Ventas).
- **Menú** con un ícono de línea en cada opción, tildes corregidas (*Artículos*, *Configuración*, *Categorías*…) y
  barras de desplazamiento delgadas.
- Correcciones: «REGISTRRO DE VENTAS» → «REGISTRO DE VENTAS», y títulos que faltaban en *Consulta de ventas* y
  *Datos de la empresa*.

Los íconos de línea están en `src/Iconos/linea/*.svg` (24 × 24, trazo de 1.75, un solo color que el programa
reemplaza por el del tema). Para que un botón nuevo use uno, basta con darle su ícono clásico de `/Iconos/`
(`edit32.png` → `linea/edit.svg`) o la propiedad `Estilo.ICONO_LINEA`.

## Caja
- **Operaciones > Caja** abre el turno con el efectivo inicial; si la caja ya está abierta, va directo al corte.
- Cada venta queda en el turno abierto. Con la caja cerrada no se puede vender: *Ventas* avisa al entrar y ofrece abrirla.
- **Corte de Caja** muestra el turno actual (fondo, ventas, devoluciones, entradas, salidas, efectivo esperado y ganancia
  estimada) o, con *Corte del Día*, todos los turnos de la fecha elegida. Desde ahí se registran **entradas y salidas de
  efectivo** (no se permite sacar más de lo que hay) y se imprime el corte.
- **Cerrar Turno** pide el efectivo contado, muestra en vivo si sobra o falta, pide una observación si hay diferencia y
  guarda el cierre; después ofrece imprimir el corte con espacio para las firmas.
- **Anular una venta** devuelve los productos al inventario y registra la devolución del efectivo en el turno abierto.
- **Inicio > Cambiar de Caja** elige en qué caja vende este equipo (se guarda en `Terminal.properties`), muestra qué
  cajas están abiertas y por quién y, con permiso de Caja, agrega cajas nuevas. La barra inferior del menú muestra la
  caja actual.

## Devoluciones
- **Consultas > Ventas > Devolución**: el cliente regresa una parte de lo que compró. Se escribe la cantidad de cada
  producto (no más de lo vendido menos lo ya devuelto) y el motivo; el total se calcula en vivo. Los productos vuelven
  a la existencia **al mismo lote del que salieron** y el efectivo sale del turno abierto de la caja del equipo
  (aparece en el corte como devolución). Se imprime un comprobante con espacio para la firma del cliente.
- Una venta con devoluciones parciales ya no se puede anular completa; una venta anulada no admite devoluciones.

## Lotes y vencimientos
- En **Compras**, el editor de cada producto pide (opcional) el **lote** y su **vencimiento**. La base rechaza un lote sin
  vencimiento, un lote ya vencido o el mismo lote con otra fecha.
- Al vender sale primero lo que no tiene lote y luego el **lote que vence antes** (FEFO). El vencimiento del producto
  es el del lote más próximo, y las alertas muestran cada lote por separado ("producto - lote X").
- Los traslados llevan los lotes a la otra bodega, la anulación de una compra retira su lote y el ajuste de inventario
  descuenta también por lote.
- **Consultas > Lotes y Vencimientos**: existencia de cada lote con días para vencer (rojo vencido, naranja por
  vencer), compra y proveedor de origen, búsqueda y Excel. *Movimientos del lote* (o doble clic) muestra su
  trazabilidad: la compra y cada venta, con documento y cliente.

## Reportes y kárdex
- Todos los reportes del menú **Reportes** usan la misma pantalla: filtros (período, bodega, categoría o producto
  según el reporte), *Generar*, búsqueda en el resultado, totales al pie, **vista previa e impresión** (carta vertical u
  horizontal, con el logo y los datos de la empresa, número de página y fecha) y **exportación a Excel**.
  - **Compras**: facturas del período con proveedor, productos, total y estado (las anuladas no suman).
  - **Ventas**: por documento (con lo devuelto), por producto (cantidad, venta, costo y ganancia) y por día (total,
    anulado, devoluciones y neto).
  - **Movimientos**: resumen por producto (existencia inicial, entradas, salidas y final) y kárdex detallado.
  - **Cortes de Caja**: cada turno con fondo, ventas, devoluciones, entradas, salidas, esperado, contado y diferencia.
  - **Bodegas y Costos**: existencias valoradas al último costo y a precio de venta.
  - **Lista de Precios**, **Clientes** (compras y total del período) y **Proveedores**.
- **Consultas > Movimientos** es el **kárdex** de un producto: existencia inicial del período, cada compra, venta,
  anulación, devolución, ajuste, traslado e importación con su documento, usuario y el **saldo** después de cada
  movimiento.

## Ayuda
- **Manual de usuario** con índice de todas las opciones, incluido en el programa.
- **Actualizaciones**: compara la versión del programa con la de las funciones de la base de datos (`versionbd()`).
  Si la base es anterior, la barra de menús muestra **⚠ La base de datos necesita actualizarse** y la opción abre el
  asistente para actualizarla sin borrar datos.
- **Acerca de**: versión, empresa, base de datos, Java y carpeta de datos.

## Ventas y documentos
- **Consumidor final**: la venta empieza sin cliente; el Ticket y la Factura se emiten así. Para elegir un cliente se
  hace clic en el campo; con clic derecho o la tecla Supr se vuelve a *Consumidor final*.
- **Crédito Fiscal** exige un cliente con NRC, NIT y giro. Si le faltan, la venta los pide una sola vez y los guarda en
  el cliente.
- **Existencias**: no se vende más de lo que hay. *Cantidad* muestra la existencia del producto y rechaza cantidades
  mayores, en cero o no numéricas; el descuento debe estar entre 0 y 100 %. Al registrar, la base vuelve a comprobarlo
  con las filas del inventario bloqueadas, así que si otra caja vendió mientras tanto la venta se rechaza indicando el
  producto, lo que hay y lo que se pide, y el detalle queda en pantalla para corregirlo.
- **Numeración**: el ticket se numera solo. Para Factura y Crédito Fiscal se sugiere el número siguiente del
  talonario, que puede corregirse; la base no acepta dos documentos del mismo tipo con el mismo número.
- **Impresión**: al registrar la venta se ofrece *Imprimir*, *Vista previa* o *No imprimir* (o se imprime directamente si
  así se configuró). El ticket se adapta a papel de 58 u 80 mm. La Factura y el Crédito Fiscal salen en hoja carta con
  los datos de la empresa (*Configuración > Datos de Empresa*), del cliente, el detalle, el IVA desglosado en el crédito
  fiscal, el total en letras y, si el detalle es largo, varias hojas. *Consultas > Ventas* permite **reimprimir**.
- **Configurar Impresora** elige las dos impresoras entre las instaladas en Windows, el ancho del ticket y si se imprime
  automáticamente, con un botón de página de prueba para cada una.
- Validez fiscal: la factura y el crédito fiscal impresos en hoja blanca sirven como comprobante interno. Para efectos
  tributarios deben imprimirse en los formularios autorizados por el Ministerio de Hacienda o emitirse como documento
  tributario electrónico (DTE); el formato puede ajustarse al talonario de la farmacia.

## Mostrador de farmacia
- **Código de barras**: cada producto tiene su *código interno* (se genera solo si se deja vacío, por ejemplo `C0012`)
  y, aparte, el **código de barras** del empaque, en la pestaña *Farmacia* del producto. El campo *Código* de Ventas
  acepta cualquiera de los dos. La base no permite el mismo código de barras en dos productos distintos (sí en el
  mismo producto en otra bodega). El editor de productos guarda todo en una sola operación (`guardarproducto`) que
  valida nombre repetido en la bodega, precios, mínimo y máximo, y no deja cambiar la bodega de un producto con
  existencia (para eso está el traslado).
- **Principio activo y sustitutos**: si se intenta vender un producto sin existencia se ofrecen los que sí hay: el
  mismo producto en otra bodega, los compatibles y los del mismo principio activo (sin distinguir mayúsculas ni
  tildes).
- **Control de recetas**: un producto marcado *Requiere receta médica* no se vende sin médico y paciente; además se
  guardan JVPM, número, DUI y fecha de la receta. La base lo exige también (`registrarventa`), así que no se puede
  saltar. *Reportes > Recetas* lista las ventas con receta del período.
- **Ventas en espera** (F8/F9): la venta se guarda con su cliente, documento, nota, precios y descuentos; al
  recuperarla se revisa la existencia actual. Una venta en espera solo se puede recuperar una vez aunque dos cajas lo
  intenten a la vez.
- **Cobro rápido**: botones *Exacto*, siguiente dólar y billetes de $5 a $100 (F1–F7); los billetes menores que el
  total quedan desactivados.
- **Reimprimir** (F11): copia del último comprobante de la caja, con vista previa.
- **Pedido sugerido** (*Procesos*): productos bajo el mínimo o que no alcanzan para los días a cubrir según la venta
  diaria reciente; la cantidad sugerida completa esos días (o llega al máximo si el producto ya está en el mínimo),
  con el último proveedor y costo. Se ajusta la columna *Pedir* y se exporta a Excel o se imprime.
- **Resumen del día** (*Consultas*, se abre al iniciar sesión): ventas de hoy contra ayer, comprobantes, la caja
  abierta, alertas, ventas en espera, pedido sugerido, recetas, ventas de los últimos 7 días y lo más vendido.
- **Excel**: la exportación del inventario incluye *Código de barras*, *Principio activo* y *Requiere receta*, y la
  importación los lee (el código de barras conserva los ceros a la izquierda).
- El descuento por producto en ventas es un porcentaje entero (antes un descuento con decimales hacía fallar el
  cobro).

## Atajos de teclado
Para vender y comprar sin soltar el teclado (también sirve con lector de código de barras):

| Pantalla | Tecla | Qué hace |
|---|---|---|
| Ventas | campo **Código** + Enter | Agrega el producto con ese código interno o **código de barras**; si ya está en la venta suma 1. `3*A0001` agrega 3 unidades. Si no hay un código igual, abre la búsqueda con lo escrito |
| Ventas | F1 | Lista de teclas de la pantalla |
| Ventas | F2 / F3 | Buscar producto / elegir cliente |
| Ventas | F4 / F5 / F6 | Cantidad / precio / descuento del producto seleccionado (o del último agregado) |
| Ventas | F7 | Cambia el documento: Ticket, Factura, Crédito Fiscal |
| Ventas | F8 / F9 | Pone la venta en espera / recupera una venta en espera |
| Ventas | F11 | Reimprime el último comprobante de la caja |
| Ventas | + / − | En la tabla, suma o resta una unidad |
| Ventas | Supr | En la tabla, quita el producto |
| Ventas | F12 | Cobrar. En el cobro se escribe lo que entrega el cliente (o F1 *Exacto*, F2 siguiente dólar, F3–F7 billetes de $5 a $100) y **Enter** (o F12) registra; **Esc** cancela |
| Ventas | Esc | Vuelve al campo Código |
| Búsquedas de producto, cliente y proveedor | Enter o **doble clic** | Elige la fila (Enter en el campo de búsqueda elige la primera) |
| Búsquedas | ↑ ↓ / Re Pág / Av Pág | Mueven la fila seleccionada sin dejar de escribir |
| Búsquedas | Esc | Cierra sin elegir |
| Búsqueda de producto | F2 / F3 | Nuevo artículo / editar artículo |
| Compras | F1 / F2 / F3 | Teclas / agregar producto / elegir proveedor |
| Compras | F4 / Supr / F12 | Editar la línea / quitarla (pide confirmación) / guardar la compra |
| Menú | Ctrl+Mayús+V, C, K | Ventas, Compras, Caja |
| Menú | Ctrl+Mayús+D, R | Consultas de ventas y de compras |
| Menú | Ctrl+Mayús+A, L, M | Artículos, Clientes, Movimientos (kárdex) |
| Menú | Ctrl+Mayús+E, O | Alertas de inventario, Lotes y vencimientos |
| Menú | Ctrl+Mayús+H, P | Resumen del día, Pedido sugerido |
| Menú | F1 | Manual de usuario |

En la búsqueda de producto se encuentra por nombre, código, código de barras o principio activo. Si un producto ya está en la compra, elegirlo de nuevo
abre su línea para corregirla en lugar de repetirlo.

## Roles y empresa
- **Configuración > Roles**: cada pestaña (Operaciones, Consultas, Procesos, Reportes, Configuración) lista sus opciones
  con ✔ o ✘. Al elegir una, la casilla *Acceso* muestra y cambia su permiso; doble clic lo alterna y *Marcar Todos*
  marca o desmarca todo. *Guardar* aplica los permisos al rol; se ven al volver a iniciar sesión.
- **Configuración > Datos de Empresa**: además de los datos, el **logo** (PNG, JPG, GIF o BMP) que aparece en los
  reportes impresos; se copia como `logo.png` a la carpeta de datos.

## Usuarios
- **Configuración > Usuarios** lista los usuarios con su empleado, rol y estado, con búsqueda. *Nuevo* y *Editar*
  piden los datos del empleado (nombre, apellidos, DUI, NIT, teléfono, ubicación por distrito), el usuario, la clave y
  el **rol** (Administrador, Cajero o los que se creen en *Roles*). Al editar, la clave se deja vacía para conservarla.
- El nombre de usuario no se repite y la clave nueva debe tener al menos 8 caracteres (se guarda con bcrypt).
- *Borrar* quita el acceso; el empleado se conserva inactivo porque sus ventas y compras lo siguen nombrando. No se
  puede borrar el usuario con el que se inició sesión ni dejar el sistema sin un Administrador activo.

## Inventario
- **Operaciones > Inventario Inicial** (conteo físico): *Iniciar* carga todos los productos ordenados por categoría o por
  bodega; se escribe lo contado en la columna *Conteo* (o se escanea el código y se pulsa Enter para ir al producto) y
  la diferencia se calcula en vivo. *Finalizar* pide el motivo y ajusta solo los productos con diferencia; los que no
  se contaron no cambian.
- **Ajuste de inventario** (desde *Operaciones > Artículos > Ajustar* o *Consultas > Ajuste de Inventario > Nuevo ajuste*): entrada o
  salida con motivo obligatorio; muestra cuánto quedará y no permite dejar la existencia en negativo.
- **Consultas > Ajuste de Inventario**: historial de ajustes y conteos con existencia anterior, cambio, existencia
  nueva, motivo, origen y usuario, filtrable por fechas y texto.
- **Procesos > Ajustar Categorías**: categorías con su cantidad de productos; crear, renombrar, **mover todos los
  productos** de una categoría a otra y borrar (solo si está vacía). No se repiten nombres.

## Compras
- **Operaciones > Compras**: al agregar un producto se piden la cantidad y el **costo unitario** (la lista sugiere los
  precios del producto, pero el costo se escribe libremente). *Editar* (o doble clic en la fila) cambia cantidad y costo.
  La base recalcula los importes y el total, rechaza cantidades en cero y no acepta dos veces la misma factura del
  mismo proveedor. Cada compra suma existencias y queda en el historial de movimientos.
- **Consultas > Compras**: lista por fechas, estado (vigentes/anuladas) y texto; *Mostrar Detalles* (o doble clic) abre
  los productos de la compra; *Anular Compra* pide el motivo y retira de las existencias lo que la compra ingresó. Si
  parte de lo comprado ya se vendió, la anulación se rechaza indicando el producto.
- **Configuración > Unidades**: crear, editar y borrar unidades de medida (nombre y abreviatura); no se borra una unidad que
  usan productos, compras o ventas.

## Alertas de inventario
- **Consultas > Alertas de Inventario**: productos **vencidos** (con existencia), **agotados**, **por vencer** (dentro de
  los días de anticipación que se elijan; 30 por defecto, se recuerdan en `Empresa.properties` como `alertas.dias`) y
  **bajo el mínimo** (existencia menor o igual al mínimo del producto). Cada tipo tiene su color; se filtra por tipo y
  texto y se exporta a Excel.
- Al entrar, si el rol puede ver las alertas, la barra de menús muestra **⚠ N alertas de inventario** a la derecha (se
  actualiza cada 10 minutos); un clic abre la consulta.

## Bodegas y traslados
- **Configuración > Bodegas**: crear, modificar y desactivar bodegas (sucursales o almacenes) con su ubicación, y ver
  cuántos productos y unidades tiene cada una. El nombre no se repite; una bodega con existencias no se desactiva
  (primero se trasladan sus productos) y debe quedar al menos una activa. Modificar una desactivada la reactiva.
- **Procesos > Traslado entre Bodegas**: se elige la bodega de origen y la de destino, se escribe en la columna
  *Trasladar* la cantidad de cada producto y se registra. Si el producto no existía en el destino se crea allí con el
  mismo código, categoría, unidad, mínimos, vencimiento y precios. No se traslada más de la existencia. Cada traslado
  queda en el kárdex como salida y entrada (origen *Traslado*) y en la pestaña **Historial**, con su detalle.

## Precios y Excel
- **Procesos > Actualización de Precios**: todos los precios por producto y bodega con el **último costo de compra**.
  Se filtra por categoría, bodega, tipo de precio y texto; *Calcular* aplica a las filas seleccionadas (o a todas las
  visibles) un aumento o disminución en %, un monto, un **margen sobre el costo** o un precio fijo, con redondeo hacia
  arriba a 0.05, 0.10, 0.25, 0.50 o 1.00. También se puede escribir el precio nuevo a mano. Los que quedan por debajo
  del costo se marcan en rojo y piden confirmación. *Guardar cambios* pide el motivo y cada cambio queda en el
  **historial de precios** (anterior, nuevo, fecha, usuario y motivo).
- **Procesos > Exportar a Excel**: todo el inventario en un `.xlsx` (código, producto, descripción, categoría, bodega,
  unidad, existencia, mínimo, máximo, vencimiento y los precios en columnas *Precio 1, Precio 2, …*). Las consultas
  de alertas, traslados y precios también tienen su botón *Exportar a Excel*.
- **Procesos > Importar desde Excel**: el mismo formato sirve para cargar cambios. Un producto se identifica por su
  código y bodega (o, sin código, por su nombre y bodega): si existe se actualiza lo que cambió y si no existe se crea
  (necesita nombre, categoría, unidad y al menos un precio; el código se genera si no se indica). Las celdas vacías no
  cambian nada. Primero se **revisa** el archivo sin guardar nada y se muestra fila por fila qué se hará y qué errores
  tiene (categoría, unidad o bodega inexistente, fecha o número inválido, precio en cero…); solo se puede importar si no
  hay errores, y todo se guarda junto o nada. La existencia de los productos que ya existen solo se cambia si se marca
  *Actualizar también las existencias* (así un archivo exportado hace días no borra las ventas posteriores); el cambio
  entra al kárdex como ajuste de origen *Importación*. El vencimiento de un producto que tiene lotes con existencia no se cambia desde
  Excel (es el del lote más próximo y se registra en cada compra): la revisión lo marca como error.

## Respaldo de datos
- **Configuración > Respaldo de Datos**: *Crear respaldo ahora* guarda la base completa (formato de `pg_dump`) en la
  carpeta `Respaldos` de la carpeta de datos, o en la que se elija con *Cambiar carpeta…* (por ejemplo una memoria USB
  o una carpeta sincronizada; se guarda por equipo en `Terminal.properties`).
- *Restaurar…* reemplaza todos los datos por los de un respaldo. Pide el usuario administrador de PostgreSQL y escribir
  RESTAURAR; antes guarda automáticamente un respaldo de los datos actuales (`antes_de_restaurar_…`) y restaura en una
  sola transacción: si algo falla, la base queda como estaba. Después vuelve a dar los permisos al usuario de la
  aplicación.
- Usa `pg_dump`/`pg_restore` de PostgreSQL: los busca en `respaldo.pgbin` de `sistfarmacia.properties`, en el PATH, en
  `C:\Program Files\PostgreSQL\<versión>\bin` o, si PostgreSQL corre en Docker, dentro del contenedor (`respaldo.docker`,
  `farmacia-db` por defecto). Deben ser de la misma versión que el servidor o más nuevos.
- **Respaldo automático diario** (por equipo): al marcarlo, poco después de iniciar sesión y luego cada hora se
  comprueba si ya existe el respaldo del día (`auto_…`) y, si falta, se crea en segundo plano. Se conservan los últimos
  N respaldos automáticos (10 por defecto); los manuales y los de antes de restaurar no se borran. La pantalla muestra
  el resultado del último.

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

### División territorial (Ley Especial para la Reestructuración Municipal, vigente desde el 1 de mayo de 2024)
- Los 262 municipios de 2017 pasan a ser **distritos**, agrupados en los **44 municipios** nuevos de los 14 departamentos.
  Códigos y nombres del catálogo del Ministerio de Hacienda (CAT-012 departamento, CAT-013 municipio, CAT-008
  distrito), útiles para la facturación electrónica.
- El formulario de cliente pide **Departamento → Municipio → Distrito**; la dirección guarda el distrito y el municipio
  se deriva siempre de él (un disparador en la base impide que queden desalineados).
- Las direcciones existentes se migran solas: por ejemplo, *Chalatenango* queda como distrito Chalatenango del
  municipio Chalatenango Sur; *Candelaria de la Frontera*, en Santa Ana Oeste.
- Se agregó `obtenermunicipios()`, que la aplicación llamaba pero no existía.

### Errores corregidos en el funcionamiento
- **Clientes**: no se podía guardar un cliente sin teléfono (la fila vacía violaba `numero NOT NULL`); al editar, los
  teléfonos se duplicaban porque no se enviaba su código; con la dirección vacía fallaba por un parámetro mal numerado;
  el listado de clientes se caía con un cliente sin teléfonos; un correo inválido avisaba pero guardaba igual.
- **Existencias negativas**: una venta podía vender más de lo que había y dejar el inventario en negativo; cancelar o
  escribir un texto en *Cantidad* o *Descuento* cerraba con error, y se aceptaban descuentos mayores al 100 %.
- **Ventas**: el tipo de documento (Ticket, Factura, Crédito Fiscal) se elegía pero no se guardaba; una venta sin
  comentario fallaba; el botón *Quitar producto* no hacía nada; ahora se rechaza una venta sin productos.
- **Permisos por rol**: los permisos se comparaban solo por el texto de la opción, así que *Ventas* de Operaciones y
  *Ventas* de Consultas compartían permiso, y las opciones con nombre distinto en la base quedaban siempre
  deshabilitadas. Ahora se comparan por módulo y opción, sin distinguir tildes ni mayúsculas, y la tabla de menús
  coincide con el menú real de la aplicación.
- **Datos de Empresa** abría el formulario de nuevo cliente; ahora abre y guarda los datos de la empresa.
- **Cobro**: cerrar la ventana de pago con la X registraba la venta igual; ahora solo se registra con *Aceptar*.
- **Caja**: las pantallas de apertura, corte y cierre existían pero sus botones no hacían nada, y anular una venta no
  devolvía los productos al inventario.
- **Impresión**: la aplicación no imprimía ningún comprobante y *Configurar Impresora* solo abría el diálogo del sistema.
- **Categorías y empleados nuevos** fallaban con *duplicate key*: las secuencias del respaldo de 2017 estaban atrasadas
  y algunas tablas no tenían valor por defecto en `estado`.
- **Usuarios**: *Nuevo*, *Editar* y *Borrar* no hacían nada; el formulario no cargaba los roles (fallaba al leer los
  menús de un rol sin permisos) ni la ubicación del empleado.
- **Inventario**: *Inventario Inicial*, *Ajustar Categorías* y *Consultas > Ajuste de Inventario* tenían todos los botones
  vacíos; el ajuste de existencias no pedía motivo, no registraba quién lo hizo y podía dejar existencias negativas.
- **Categorías**: el diálogo se cerraba aunque la categoría no se guardara, aceptaba nombres repetidos y permitía borrar
  categorías con productos (que desaparecían de las listas).
- **Compras**: al elegir el precio de un producto la ventana fallaba (intentaba convertir a número el texto del precio, que incluye su tipo);
  cancelar el cambio de cantidad cerraba con error; el botón *Editar* no hacía nada; *Consultas > Compras* no cargaba
  nada y *Mostrar Detalles* y *Anular* estaban vacíos; se podía registrar dos veces la misma factura.
- **Unidades**: la lista no cargaba y *Nuevo*/*Editar* no guardaban (el formulario ni siquiera pedía la abreviatura).
- **Opciones sin implementar**: Actualización de precios, Exportar e Importar desde Excel no tenían ninguna acción
  programada; ahora funcionan (ver *Precios y Excel*). Reportes sigue oculto hasta implementarlo.
- **Producto repetido al reinstalar**: el script de funciones terminaba con un ejemplo sin comentar que creaba un
  producto "Metocarbamol 2" nuevo cada vez que se ejecutaba; ahora está comentado.
- **Imágenes de productos**: se copiaban a una ruta armada con `\\`, que solo funcionaba en Windows y dentro de la
  carpeta de ejecución; ahora van a `Recursos/Productos` de la carpeta de datos en cualquier sistema.

### Experiencia de uso
- **Apariencia moderna** con FlatLaf (tema claro u oscuro) en lugar de Nimbus, con escalado correcto en pantallas
  de alta densidad, sin modificar los formularios; estilo común, íconos minimalistas y opción de quitarlos (ver
  *Apariencia*).
- **Mensaje de conexión útil**: si la base de datos no responde, indica la URL y la causa y ofrece abrir el asistente
  de base de datos para corregir la conexión o instalar la base.
- **Pool de conexiones acotado**: máximo de conexiones, validación antes de usar y espera máxima de 10 s
  (antes la interfaz podía quedar congelada indefinidamente).

## Verificación automática
`.github/workflows/escritorio.yml` compila con JDK 21 y arma la base con los cuatro scripts en PostgreSQL 16
(aplicándolos dos veces para comprobar que son idempotentes y que no se revierten entre sí). Después,
`src/modelo/bd_verificacion.sql` comprueba el login y la migración MD5 → bcrypt, los 14/44/262 de la división
territorial, el alta y la edición de clientes con distrito y teléfonos, una venta con tipo de documento y descuento de
inventario, el rechazo de una venta vacía, el alta de categorías, que todos los menús tengan permiso por rol, el
ciclo de caja (apertura, venta en el turno, entradas y salidas, anulación con devolución, resumen y cierre con
diferencia), la venta a consumidor final, la numeración automática del ticket, el rechazo de números repetidos y el
crédito fiscal solo para clientes con NRC, NIT y giro, el alta, edición y baja de usuarios (con el último
Administrador protegido), los ajustes y conteos de inventario sin existencias negativas, mover y borrar categorías, el
registro de compras con factura única, su anulación (rechazada si ya se vendió lo comprado), las unidades de medida,
que ninguna venta deje existencias negativas, las alertas de vencimiento y mínimo, bodegas y traslados (sin pasar de
la existencia y sin duplicar el producto en el destino), la actualización de precios con su historial, la
importación desde Excel (producto nuevo, reimportación sin cambios y filas con error), los lotes (validaciones,
venta por vencimiento, alerta por lote, traslado, anulación de compra y trazabilidad), la devolución parcial (cantidad
máxima, regreso al lote, efectivo en el corte y bloqueo de la anulación), el saldo del kárdex, todos los reportes, la
creación de cajas, el código de barras (repetido en otro producto, búsqueda), el editor de productos
(`guardarproducto`), los sustitutos, la venta con receta (rechazada sin médico o paciente), las ventas en espera, el
pedido sugerido, la última venta de la caja y el resumen del día.
El JAR queda como artefacto descargable de cada ejecución. Un tercer trabajo, en Windows, arma con `jpackage` el
instalador `.exe` y la versión portátil `.zip`, ambos con su propio Java, y los deja como artefacto
**instalador-windows**.
