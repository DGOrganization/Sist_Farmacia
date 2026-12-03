-- =====================================================================
-- Sistema Farmacia (escritorio) — División territorial vigente
--
-- Ley Especial para la Reestructuración Municipal (D.L. 762, 2023), en vigor
-- desde el 1 de mayo de 2024: 14 departamentos, 44 municipios y 262 distritos
-- (los antiguos municipios pasaron a ser distritos).
--
-- Códigos: los del Ministerio de Hacienda para facturación electrónica
-- (CAT-012 departamento, CAT-013 municipio, CAT-008 distrito), con los nombres
-- oficiales completos (el catálogo de Hacienda abrevia algunos a 15 caracteres).
--
-- Aplicar DESPUÉS de bd_SistFarmaciaMejoras.sql. Es idempotente.
-- Migra los datos existentes: cada municipio antiguo se convierte en su distrito
-- y las personas (clientes, empleados) quedan asignadas a ese distrito y a su
-- municipio nuevo. Si alguna persona no puede ubicarse, el script se detiene
-- sin cambiar nada e indica cuál es.
-- =====================================================================

BEGIN;

CREATE TEMP TABLE tmp_cat_departamentos (codigo char(2) PRIMARY KEY, nombre varchar(80)) ON COMMIT DROP;
CREATE TEMP TABLE tmp_cat_municipios (coddepto char(2), codigo char(2), nombre varchar(80), PRIMARY KEY (coddepto, codigo)) ON COMMIT DROP;
CREATE TEMP TABLE tmp_cat_distritos (coddepto char(2), codmunicipio char(2), codigo char(2), nombre varchar(80), PRIMARY KEY (coddepto, codigo)) ON COMMIT DROP;

-- Departamentos (CAT-012)
INSERT INTO tmp_cat_departamentos (codigo, nombre) VALUES
  ('01', 'Ahuachapán'),
  ('02', 'Santa Ana'),
  ('03', 'Sonsonate'),
  ('04', 'Chalatenango'),
  ('05', 'La Libertad'),
  ('06', 'San Salvador'),
  ('07', 'Cuscatlán'),
  ('08', 'La Paz'),
  ('09', 'Cabañas'),
  ('10', 'San Vicente'),
  ('11', 'Usulután'),
  ('12', 'San Miguel'),
  ('13', 'Morazán'),
  ('14', 'La Unión');

-- Municipios (CAT-013)
INSERT INTO tmp_cat_municipios (coddepto, codigo, nombre) VALUES
  ('01', '13', 'Ahuachapán Norte'),
  ('01', '14', 'Ahuachapán Centro'),
  ('01', '15', 'Ahuachapán Sur'),
  ('02', '14', 'Santa Ana Norte'),
  ('02', '15', 'Santa Ana Centro'),
  ('02', '16', 'Santa Ana Este'),
  ('02', '17', 'Santa Ana Oeste'),
  ('03', '17', 'Sonsonate Norte'),
  ('03', '18', 'Sonsonate Centro'),
  ('03', '19', 'Sonsonate Este'),
  ('03', '20', 'Sonsonate Oeste'),
  ('04', '34', 'Chalatenango Norte'),
  ('04', '35', 'Chalatenango Centro'),
  ('04', '36', 'Chalatenango Sur'),
  ('05', '23', 'La Libertad Norte'),
  ('05', '24', 'La Libertad Centro'),
  ('05', '25', 'La Libertad Oeste'),
  ('05', '26', 'La Libertad Este'),
  ('05', '27', 'La Libertad Costa'),
  ('05', '28', 'La Libertad Sur'),
  ('06', '20', 'San Salvador Norte'),
  ('06', '21', 'San Salvador Oeste'),
  ('06', '22', 'San Salvador Este'),
  ('06', '23', 'San Salvador Centro'),
  ('06', '24', 'San Salvador Sur'),
  ('07', '17', 'Cuscatlán Norte'),
  ('07', '18', 'Cuscatlán Sur'),
  ('08', '23', 'La Paz Oeste'),
  ('08', '24', 'La Paz Centro'),
  ('08', '25', 'La Paz Este'),
  ('09', '10', 'Cabañas Este'),
  ('09', '11', 'Cabañas Oeste'),
  ('10', '14', 'San Vicente Norte'),
  ('10', '15', 'San Vicente Sur'),
  ('11', '24', 'Usulután Norte'),
  ('11', '25', 'Usulután Este'),
  ('11', '26', 'Usulután Oeste'),
  ('12', '21', 'San Miguel Norte'),
  ('12', '22', 'San Miguel Centro'),
  ('12', '23', 'San Miguel Oeste'),
  ('13', '27', 'Morazán Norte'),
  ('13', '28', 'Morazán Sur'),
  ('14', '19', 'La Unión Norte'),
  ('14', '20', 'La Unión Sur');

-- Distritos (CAT-008)
INSERT INTO tmp_cat_distritos (coddepto, codmunicipio, codigo, nombre) VALUES
  ('01', '13', '03', 'Atiquizaya'),
  ('01', '13', '05', 'El Refugio'),
  ('01', '13', '09', 'San Lorenzo'),
  ('01', '13', '12', 'Turín'),
  ('01', '14', '01', 'Ahuachapán'),
  ('01', '14', '02', 'Apaneca'),
  ('01', '14', '04', 'Concepción de Ataco'),
  ('01', '14', '11', 'Tacuba'),
  ('01', '15', '06', 'Guaymango'),
  ('01', '15', '07', 'Jujutla'),
  ('01', '15', '08', 'San Francisco Menéndez'),
  ('01', '15', '10', 'San Pedro Puxtla'),
  ('02', '14', '06', 'Masahuat'),
  ('02', '14', '07', 'Metapán'),
  ('02', '14', '11', 'Santa Rosa Guachipilín'),
  ('02', '14', '13', 'Texistepeque'),
  ('02', '15', '10', 'Santa Ana'),
  ('02', '16', '02', 'Coatepeque'),
  ('02', '16', '04', 'El Congo'),
  ('02', '17', '01', 'Candelaria de la Frontera'),
  ('02', '17', '03', 'Chalchuapa'),
  ('02', '17', '05', 'El Porvenir'),
  ('02', '17', '08', 'San Antonio Pajonal'),
  ('02', '17', '09', 'San Sebastián Salitrillo'),
  ('02', '17', '12', 'Santiago de la Frontera'),
  ('03', '17', '07', 'Juayúa'),
  ('03', '17', '08', 'Nahuizalco'),
  ('03', '17', '10', 'Salcoatitán'),
  ('03', '17', '13', 'Santa Catarina Masahuat'),
  ('03', '18', '09', 'Nahulingo'),
  ('03', '18', '11', 'San Antonio del Monte'),
  ('03', '18', '14', 'Santo Domingo de Guzmán'),
  ('03', '18', '15', 'Sonsonate'),
  ('03', '18', '16', 'Sonzacate'),
  ('03', '19', '02', 'Armenia'),
  ('03', '19', '03', 'Caluco'),
  ('03', '19', '04', 'Cuisnahuat'),
  ('03', '19', '05', 'Santa Isabel Ishuatán'),
  ('03', '19', '06', 'Izalco'),
  ('03', '19', '12', 'San Julián'),
  ('03', '20', '01', 'Acajutla'),
  ('04', '34', '04', 'Citalá'),
  ('04', '34', '12', 'La Palma'),
  ('04', '34', '25', 'San Ignacio'),
  ('04', '35', '01', 'Agua Caliente'),
  ('04', '35', '08', 'Dulce Nombre de María'),
  ('04', '35', '10', 'El Paraíso'),
  ('04', '35', '13', 'La Reina'),
  ('04', '35', '16', 'Nueva Concepción'),
  ('04', '35', '22', 'San Fernando'),
  ('04', '35', '24', 'San Francisco Morazán'),
  ('04', '35', '31', 'San Rafael'),
  ('04', '35', '32', 'Santa Rita'),
  ('04', '35', '33', 'Tejutla'),
  ('04', '36', '02', 'Arcatao'),
  ('04', '36', '03', 'Azacualpa'),
  ('04', '36', '05', 'Comalapa'),
  ('04', '36', '06', 'Concepción Quezaltepeque'),
  ('04', '36', '07', 'Chalatenango'),
  ('04', '36', '09', 'El Carrizal'),
  ('04', '36', '11', 'La Laguna'),
  ('04', '36', '14', 'Las Vueltas'),
  ('04', '36', '15', 'Nombre de Jesús'),
  ('04', '36', '17', 'Nueva Trinidad'),
  ('04', '36', '18', 'Ojos de Agua'),
  ('04', '36', '19', 'Potonico'),
  ('04', '36', '20', 'San Antonio de la Cruz'),
  ('04', '36', '21', 'San Antonio los Ranchos'),
  ('04', '36', '23', 'San Francisco Lempa'),
  ('04', '36', '26', 'San Isidro Labrador'),
  ('04', '36', '27', 'San José Cancasque'),
  ('04', '36', '28', 'San José las Flores'),
  ('04', '36', '29', 'San Luis del Carmen'),
  ('04', '36', '30', 'San Miguel de Mercedes'),
  ('05', '23', '12', 'Quezaltepeque'),
  ('05', '23', '16', 'San Matías'),
  ('05', '23', '17', 'San Pablo Tacachico'),
  ('05', '24', '02', 'Ciudad Arce'),
  ('05', '24', '15', 'San Juan Opico'),
  ('05', '25', '03', 'Colón'),
  ('05', '25', '07', 'Jayaque'),
  ('05', '25', '13', 'Sacacoyo'),
  ('05', '25', '19', 'Talnique'),
  ('05', '25', '21', 'Tepecoyo'),
  ('05', '26', '01', 'Antiguo Cuscatlán'),
  ('05', '26', '06', 'Huizúcar'),
  ('05', '26', '10', 'Nuevo Cuscatlán'),
  ('05', '26', '14', 'San José Villanueva'),
  ('05', '26', '22', 'Zaragoza'),
  ('05', '27', '05', 'Chiltiupán'),
  ('05', '27', '08', 'Jicalapa'),
  ('05', '27', '09', 'La Libertad'),
  ('05', '27', '18', 'Tamanique'),
  ('05', '27', '20', 'Teotepeque'),
  ('05', '28', '04', 'Comasagua'),
  ('05', '28', '11', 'Santa Tecla'),
  ('06', '20', '01', 'Aguilares'),
  ('06', '20', '05', 'El Paisnal'),
  ('06', '20', '06', 'Guazapa'),
  ('06', '21', '02', 'Apopa'),
  ('06', '21', '09', 'Nejapa'),
  ('06', '22', '07', 'Ilopango'),
  ('06', '22', '13', 'San Martín'),
  ('06', '22', '17', 'Soyapango'),
  ('06', '22', '18', 'Tonacatepeque'),
  ('06', '23', '03', 'Ayutuxtepeque'),
  ('06', '23', '04', 'Cuscatancingo'),
  ('06', '23', '08', 'Mejicanos'),
  ('06', '23', '14', 'San Salvador'),
  ('06', '23', '19', 'Ciudad Delgado'),
  ('06', '24', '10', 'Panchimalco'),
  ('06', '24', '11', 'Rosario de Mora'),
  ('06', '24', '12', 'San Marcos'),
  ('06', '24', '15', 'Santiago Texacuangos'),
  ('06', '24', '16', 'Santo Tomás'),
  ('07', '17', '06', 'Oratorio de Concepción'),
  ('07', '17', '07', 'San Bartolomé Perulapía'),
  ('07', '17', '09', 'San José Guayabal'),
  ('07', '17', '10', 'San Pedro Perulapán'),
  ('07', '17', '15', 'Suchitoto'),
  ('07', '18', '01', 'Candelaria'),
  ('07', '18', '02', 'Cojutepeque'),
  ('07', '18', '03', 'El Carmen'),
  ('07', '18', '04', 'El Rosario'),
  ('07', '18', '05', 'Monte San Juan'),
  ('07', '18', '08', 'San Cristóbal'),
  ('07', '18', '11', 'San Rafael Cedros'),
  ('07', '18', '12', 'San Ramón'),
  ('07', '18', '13', 'Santa Cruz Analquito'),
  ('07', '18', '14', 'Santa Cruz Michapa'),
  ('07', '18', '16', 'Tenancingo'),
  ('08', '23', '01', 'Cuyultitán'),
  ('08', '23', '05', 'Olocuilta'),
  ('08', '23', '09', 'San Francisco Chinameca'),
  ('08', '23', '11', 'San Juan Talpa'),
  ('08', '23', '13', 'San Luis Talpa'),
  ('08', '23', '15', 'San Pedro Masahuat'),
  ('08', '23', '20', 'Tapalhuaca'),
  ('08', '24', '02', 'El Rosario'),
  ('08', '24', '03', 'Jerusalén'),
  ('08', '24', '04', 'Mercedes La Ceiba'),
  ('08', '24', '06', 'Paraíso de Osorio'),
  ('08', '24', '07', 'San Antonio Masahuat'),
  ('08', '24', '08', 'San Emigdio'),
  ('08', '24', '12', 'San Juan Tepezontes'),
  ('08', '24', '14', 'San Miguel Tepezontes'),
  ('08', '24', '16', 'San Pedro Nonualco'),
  ('08', '24', '18', 'Santa María Ostuma'),
  ('08', '24', '19', 'Santiago Nonualco'),
  ('08', '24', '22', 'San Luis La Herradura'),
  ('08', '25', '10', 'San Juan Nonualco'),
  ('08', '25', '17', 'San Rafael Obrajuelo'),
  ('08', '25', '21', 'Zacatecoluca'),
  ('09', '10', '02', 'Guacotecti'),
  ('09', '10', '05', 'San Isidro'),
  ('09', '10', '06', 'Sensuntepeque'),
  ('09', '10', '08', 'Victoria'),
  ('09', '10', '09', 'Dolores'),
  ('09', '11', '01', 'Cinquera'),
  ('09', '11', '03', 'Ilobasco'),
  ('09', '11', '04', 'Jutiapa'),
  ('09', '11', '07', 'Tejutepeque'),
  ('10', '14', '01', 'Apastepeque'),
  ('10', '14', '04', 'Santa Clara'),
  ('10', '14', '05', 'Santo Domingo'),
  ('10', '14', '06', 'San Esteban Catarina'),
  ('10', '14', '07', 'San Ildefonso'),
  ('10', '14', '08', 'San Lorenzo'),
  ('10', '14', '09', 'San Sebastián'),
  ('10', '15', '02', 'Guadalupe'),
  ('10', '15', '03', 'San Cayetano Istepeque'),
  ('10', '15', '10', 'San Vicente'),
  ('10', '15', '11', 'Tecoluca'),
  ('10', '15', '12', 'Tepetitán'),
  ('10', '15', '13', 'Verapaz'),
  ('11', '24', '01', 'Alegría'),
  ('11', '24', '02', 'Berlín'),
  ('11', '24', '05', 'El Triunfo'),
  ('11', '24', '07', 'Estanzuelas'),
  ('11', '24', '09', 'Jucuapa'),
  ('11', '24', '11', 'Mercedes Umaña'),
  ('11', '24', '12', 'Nueva Granada'),
  ('11', '24', '16', 'San Buenaventura'),
  ('11', '24', '21', 'Santiago de María'),
  ('11', '25', '03', 'California'),
  ('11', '25', '04', 'Concepción Batres'),
  ('11', '25', '06', 'Ereguayquín'),
  ('11', '25', '10', 'Jucuarán'),
  ('11', '25', '13', 'Ozatlán'),
  ('11', '25', '17', 'San Dionisio'),
  ('11', '25', '18', 'Santa Elena'),
  ('11', '25', '20', 'Santa María'),
  ('11', '25', '22', 'Tecapán'),
  ('11', '25', '23', 'Usulután'),
  ('11', '26', '08', 'Jiquilisco'),
  ('11', '26', '14', 'Puerto El Triunfo'),
  ('11', '26', '15', 'San Agustín'),
  ('11', '26', '19', 'San Francisco Javier'),
  ('12', '21', '01', 'Carolina'),
  ('12', '21', '02', 'Ciudad Barrios'),
  ('12', '21', '04', 'Chapeltique'),
  ('12', '21', '11', 'Nuevo Edén de San Juan'),
  ('12', '21', '13', 'San Antonio del Mosco'),
  ('12', '21', '14', 'San Gerardo'),
  ('12', '21', '16', 'San Luis de la Reina'),
  ('12', '21', '19', 'Sesori'),
  ('12', '22', '03', 'Comacarán'),
  ('12', '22', '06', 'Chirilagua'),
  ('12', '22', '09', 'Moncagua'),
  ('12', '22', '12', 'Quelepa'),
  ('12', '22', '17', 'San Miguel'),
  ('12', '22', '20', 'Uluazapa'),
  ('12', '23', '05', 'Chinameca'),
  ('12', '23', '07', 'El Tránsito'),
  ('12', '23', '08', 'Lolotique'),
  ('12', '23', '10', 'Nueva Guadalupe'),
  ('12', '23', '15', 'San Jorge'),
  ('12', '23', '18', 'San Rafael Oriente'),
  ('13', '27', '01', 'Arambala'),
  ('13', '27', '02', 'Cacaopera'),
  ('13', '27', '03', 'Corinto'),
  ('13', '27', '07', 'El Rosario'),
  ('13', '27', '10', 'Joateca'),
  ('13', '27', '11', 'Jocoaitique'),
  ('13', '27', '14', 'Meanguera'),
  ('13', '27', '16', 'Perquín'),
  ('13', '27', '18', 'San Fernando'),
  ('13', '27', '20', 'San Isidro'),
  ('13', '27', '24', 'Torola'),
  ('13', '28', '04', 'Chilanga'),
  ('13', '28', '05', 'Delicias de Concepción'),
  ('13', '28', '06', 'El Divisadero'),
  ('13', '28', '08', 'Gualococti'),
  ('13', '28', '09', 'Guatajiagua'),
  ('13', '28', '12', 'Jocoro'),
  ('13', '28', '13', 'Lolotiquillo'),
  ('13', '28', '15', 'Osicala'),
  ('13', '28', '17', 'San Carlos'),
  ('13', '28', '19', 'San Francisco Gotera'),
  ('13', '28', '21', 'San Simón'),
  ('13', '28', '22', 'Sensembra'),
  ('13', '28', '23', 'Sociedad'),
  ('13', '28', '25', 'Yamabal'),
  ('13', '28', '26', 'Yoloaiquín'),
  ('14', '19', '01', 'Anamorós'),
  ('14', '19', '02', 'Bolívar'),
  ('14', '19', '03', 'Concepción de Oriente'),
  ('14', '19', '06', 'El Sauce'),
  ('14', '19', '09', 'Lislique'),
  ('14', '19', '11', 'Nueva Esparta'),
  ('14', '19', '12', 'Pasaquina'),
  ('14', '19', '13', 'Polorós'),
  ('14', '19', '15', 'San José'),
  ('14', '19', '16', 'Santa Rosa de Lima'),
  ('14', '20', '04', 'Conchagua'),
  ('14', '20', '05', 'El Carmen'),
  ('14', '20', '07', 'Intipucá'),
  ('14', '20', '08', 'La Unión'),
  ('14', '20', '10', 'Meanguera del Golfo'),
  ('14', '20', '14', 'San Alejo'),
  ('14', '20', '17', 'Yayantique'),
  ('14', '20', '18', 'Yucuaiquín');

-- ---------------------------------------------------------------------
-- Estructura
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.normalizar_nombre(t text) RETURNS text AS $$
    SELECT lower(regexp_replace(translate(coalesce(t, ''), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun'), '\s+', ' ', 'g'))
$$ LANGUAGE sql IMMUTABLE;

ALTER TABLE public.departamentos ADD COLUMN IF NOT EXISTS codigo char(2);
CREATE UNIQUE INDEX IF NOT EXISTS ux_departamentos_codigo ON public.departamentos (codigo);

ALTER TABLE public.municipios ADD COLUMN IF NOT EXISTS codigo char(2);
CREATE UNIQUE INDEX IF NOT EXISTS ux_municipios_codigo ON public.municipios (iddepartamento, codigo);

CREATE TABLE IF NOT EXISTS public.distritos (
    id            serial PRIMARY KEY,
    codigo        char(2)     NOT NULL,
    nombre        varchar(80) NOT NULL,
    idmunicipio   integer     NOT NULL REFERENCES public.municipios (id),
    estado        boolean     NOT NULL DEFAULT true,
    UNIQUE (idmunicipio, codigo)
);

ALTER TABLE public.personas ADD COLUMN IF NOT EXISTS iddistrito integer REFERENCES public.distritos (id);

-- ---------------------------------------------------------------------
-- Catálogo
-- ---------------------------------------------------------------------
-- Departamentos existentes: se les asigna el código por nombre.
UPDATE public.departamentos d SET codigo = c.codigo
FROM tmp_cat_departamentos c
WHERE d.codigo IS NULL AND normalizar_nombre(d.nombre) = normalizar_nombre(c.nombre);

INSERT INTO public.departamentos (nombre, estado, codigo)
SELECT c.nombre, true, c.codigo FROM tmp_cat_departamentos c
WHERE NOT EXISTS (SELECT 1 FROM public.departamentos d WHERE d.codigo = c.codigo);

UPDATE public.departamentos d SET nombre = c.nombre FROM tmp_cat_departamentos c WHERE d.codigo = c.codigo;

INSERT INTO public.municipios (nombre, iddepartamento, estado, codigo)
SELECT c.nombre, d.id, true, c.codigo
FROM tmp_cat_municipios c JOIN public.departamentos d ON d.codigo = c.coddepto
WHERE NOT EXISTS (SELECT 1 FROM public.municipios m WHERE m.iddepartamento = d.id AND m.codigo = c.codigo);

INSERT INTO public.distritos (codigo, nombre, idmunicipio)
SELECT c.codigo, c.nombre, m.id
FROM tmp_cat_distritos c
JOIN public.departamentos d ON d.codigo = c.coddepto
JOIN public.municipios m ON m.iddepartamento = d.id AND m.codigo = c.codmunicipio
WHERE NOT EXISTS (SELECT 1 FROM public.distritos x WHERE x.idmunicipio = m.id AND x.codigo = c.codigo);

-- ---------------------------------------------------------------------
-- Migración: municipios antiguos (sin código) -> distritos
-- ---------------------------------------------------------------------
DO $$
DECLARE
    sin_ubicar text;
BEGIN
    -- Cada persona que apunta a un municipio antiguo se asigna al distrito del mismo
    -- nombre dentro del mismo departamento.
    UPDATE public.personas p SET iddistrito = x.id
    FROM public.municipios viejo
    JOIN public.distritos x ON normalizar_nombre(x.nombre) = normalizar_nombre(viejo.nombre)
    JOIN public.municipios nuevo ON nuevo.id = x.idmunicipio AND nuevo.iddepartamento = viejo.iddepartamento
    WHERE p.idmunicipio = viejo.id AND viejo.codigo IS NULL AND p.iddistrito IS NULL;

    SELECT string_agg(p.id || ' (' || viejo.nombre || ')', ', ') INTO sin_ubicar
    FROM public.personas p JOIN public.municipios viejo ON viejo.id = p.idmunicipio
    WHERE p.iddistrito IS NULL;
    IF sin_ubicar IS NOT NULL THEN
        RAISE EXCEPTION 'No se pudo ubicar en un distrito a las personas: %. Corrija el nombre del municipio y vuelva a ejecutar.', sin_ubicar;
    END IF;

    -- El municipio de la persona pasa a ser el municipio nuevo que contiene su distrito.
    UPDATE public.personas p SET idmunicipio = x.idmunicipio
    FROM public.distritos x WHERE x.id = p.iddistrito AND p.idmunicipio IS DISTINCT FROM x.idmunicipio;

    DELETE FROM public.municipios m WHERE m.codigo IS NULL
      AND NOT EXISTS (SELECT 1 FROM public.personas p WHERE p.idmunicipio = m.id);
END $$;

ALTER TABLE public.personas ALTER COLUMN iddistrito SET NOT NULL;

-- El municipio se deriva siempre del distrito (no puede quedar inconsistente).
CREATE OR REPLACE FUNCTION public.fn_personas_municipio_desde_distrito() RETURNS trigger AS $$
BEGIN
    SELECT idmunicipio INTO NEW.idmunicipio FROM public.distritos WHERE id = NEW.iddistrito;
    RETURN NEW;
END
$$ LANGUAGE plpgsql;

CREATE OR REPLACE TRIGGER trg_personas_municipio BEFORE INSERT OR UPDATE OF iddistrito ON public.personas
    FOR EACH ROW EXECUTE FUNCTION public.fn_personas_municipio_desde_distrito();

-- ---------------------------------------------------------------------
-- Consultas para la aplicación
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.obtenerdepartamentos() RETURNS TABLE (codigo int, nom varchar, est boolean) AS
$$ SELECT id, nombre, estado FROM departamentos ORDER BY departamentos.codigo, nombre $$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenermunicipiodepto(cod int) RETURNS TABLE (codigo int, nom varchar, est boolean) AS
$$ SELECT id, nombre, estado FROM municipios WHERE iddepartamento = cod ORDER BY municipios.codigo, nombre $$ LANGUAGE sql STABLE;

-- La aplicación la invocaba pero nunca existió.
CREATE OR REPLACE FUNCTION public.obtenermunicipios() RETURNS TABLE (codigo int, nom varchar, est boolean) AS
$$ SELECT id, nombre, estado FROM municipios ORDER BY iddepartamento, municipios.codigo $$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenerdistritosmunicipio(cod int) RETURNS TABLE (codigo int, nom varchar, est boolean) AS
$$ SELECT id, nombre, estado FROM distritos WHERE idmunicipio = cod ORDER BY nombre $$ LANGUAGE sql STABLE;

-- Toda la división territorial en una sola consulta (la aplicación la guarda en memoria).
CREATE OR REPLACE FUNCTION public.obtenerdivisionterritorial()
  RETURNS TABLE (iddepto int, coddepto char(2), departamento varchar, idmuni int, codmuni char(2), municipio varchar,
                 iddist int, coddist char(2), distrito varchar) AS
$$
    SELECT d.id, d.codigo, d.nombre, m.id, m.codigo, m.nombre, x.id, x.codigo, x.nombre
    FROM departamentos d
    JOIN municipios m ON m.iddepartamento = d.id
    JOIN distritos x ON x.idmunicipio = m.id
    WHERE d.estado AND m.estado AND x.estado
    ORDER BY d.codigo, m.codigo, x.nombre
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenerdistritopersona(cod int)
  RETURNS TABLE (codigo int, nom varchar, est boolean, codmunicipio int, coddepartamento int) AS
$$
    SELECT x.id, x.nombre, x.estado, m.id, m.iddepartamento
    FROM personas p JOIN distritos x ON x.id = p.iddistrito JOIN municipios m ON m.id = x.idmunicipio
    WHERE p.id = cod
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION public.obtenermunicipiopersona(cod int) RETURNS TABLE (codigo int, nom varchar, est boolean) AS
$$ SELECT m.id, m.nombre, m.estado FROM municipios m WHERE m.id = (SELECT idmunicipio FROM personas WHERE id = cod) $$ LANGUAGE sql STABLE;

-- Clientes: el parámetro de ubicación ahora es el DISTRITO (mismos tipos que antes).
DROP FUNCTION IF EXISTS public.registrarcliente(varchar, varchar, varchar, char, char, char, date, text, varchar, int, json);
DROP FUNCTION IF EXISTS public.editarcliente(int, varchar, varchar, varchar, char, char, char, date, text, varchar, int, json);
CREATE OR REPLACE FUNCTION public.registrarcliente(
    nombre varchar, apellido1 varchar, apellido2 varchar, d char, n char, genero char, nacimiento date,
    direccion text, correo varchar, coddistrito int, telefonos json) RETURNS void AS
$BODY$
DECLARE
    codpersona int;
BEGIN
    INSERT INTO personas (nombre, apellidopaterno, apellidomaterno, dui, nit, sexo, fechanacimiento, direccion, email, iddistrito)
    VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
    RETURNING id INTO codpersona;
    -- Los teléfonos en blanco no se guardan (antes violaban numero NOT NULL y el alta fallaba).
    INSERT INTO telefonos (numero, tipo, idpersona)
    SELECT btrim(tbl.num), tbl.tip, codpersona FROM json_to_recordset(telefonos) AS tbl(num varchar, tip varchar)
    WHERE nullif(btrim(tbl.num), '') IS NOT NULL;
    INSERT INTO clientes (idpersona) VALUES (codpersona);
END
$BODY$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.editarcliente(
    codigo int, nombre varchar, apellido1 varchar, apellido2 varchar, d char, n char, genero char, nacimiento date,
    direccion text, correo varchar, coddistrito int, telefonos json) RETURNS void AS
$BODY$
DECLARE
    codpersona int;
BEGIN
    UPDATE personas
    SET nombre = $2, apellidopaterno = $3, apellidomaterno = $4, dui = $5, nit = $6, sexo = $7,
        fechanacimiento = $8, direccion = $9, email = $10, iddistrito = $11
    WHERE id = (SELECT idpersona FROM clientes WHERE id = $1)
    RETURNING id INTO codpersona;

    -- Teléfonos existentes (con código): se actualizan, o se desactivan si se dejaron en blanco.
    -- Teléfonos nuevos (sin código): se agregan solo si tienen número.
    UPDATE telefonos t
    SET numero = coalesce(nullif(btrim(tbl.num), ''), t.numero), tipo = tbl.tip,
        estado = nullif(btrim(tbl.num), '') IS NOT NULL
    FROM json_to_recordset(telefonos) AS tbl(cod int, num varchar, tip varchar)
    WHERE t.id = tbl.cod AND t.idpersona = codpersona;
    INSERT INTO telefonos (numero, tipo, idpersona)
    SELECT btrim(tbl.num), tbl.tip, codpersona
    FROM json_to_recordset(telefonos) AS tbl(cod int, num varchar, tip varchar)
    WHERE coalesce(tbl.cod, 0) = 0 AND nullif(btrim(tbl.num), '') IS NOT NULL;
END
$BODY$ LANGUAGE plpgsql;

COMMIT;
