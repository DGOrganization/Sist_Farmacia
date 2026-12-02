-- =====================================================================
-- Datos DEMO (solo perfiles dev/test). NO usar en producción.
-- Contraseña de todos los usuarios demo: Farmacia123!
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO sucursales (codigo, nombre, direccion, telefono) VALUES
    ('CEN', 'Sucursal Centro',    'Av. España #120, San Salvador',          '2222-1001'),
    ('ESC', 'Sucursal Escalón',   'Paseo General Escalón #3500, San Salvador', '2222-1002'),
    ('SAN', 'Sucursal Santa Ana', '2a Av. Sur #15, Santa Ana',              '2440-1003');

INSERT INTO usuarios (username, nombre_completo, password_hash, rol_id)
SELECT u.username, u.nombre, crypt('Farmacia123!', gen_salt('bf', 10)), r.id
FROM (VALUES
    ('admin',            'Gabriela Torres',  'ADMIN'),
    ('encargado.centro', 'Mario Hernández',  'ENCARGADO'),
    ('cajero.centro',    'Lucía Martínez',   'CAJERO'),
    ('encargado.escalon','Andrea Flores',    'ENCARGADO'),
    ('cajero.escalon',   'Josué Ramírez',    'CAJERO'),
    ('cajero.santaana',  'Diana Castillo',   'CAJERO'),
    ('cajero.volante',   'Kevin Rivas',      'CAJERO')
) AS u(username, nombre, rol)
JOIN roles r ON r.codigo = u.rol;

INSERT INTO usuario_sucursal (usuario_id, sucursal_id)
SELECT u.id, s.id
FROM (VALUES
    ('encargado.centro', 'CEN'),
    ('cajero.centro',    'CEN'),
    ('encargado.escalon','ESC'),
    ('cajero.escalon',   'ESC'),
    ('cajero.santaana',  'SAN'),
    ('cajero.volante',   'CEN'),
    ('cajero.volante',   'ESC')
) AS a(username, codigo)
JOIN usuarios u ON u.username = a.username
JOIN sucursales s ON s.codigo = a.codigo;

INSERT INTO cajas (sucursal_id, nombre)
SELECT s.id, c.nombre
FROM sucursales s CROSS JOIN (VALUES ('Caja 1'), ('Caja 2')) AS c(nombre);

INSERT INTO correlativos (sucursal_id, tipo_documento, siguiente)
SELECT s.id, t.tipo, 1
FROM sucursales s CROSS JOIN (VALUES ('TICKET'), ('FACTURA'), ('CREDITO_FISCAL'), ('TRANSFERENCIA')) AS t(tipo);

INSERT INTO categorias (nombre) VALUES
    ('Analgésicos y antipiréticos'), ('Antibióticos'), ('Antialérgicos'), ('Gastrointestinales'),
    ('Cardiovasculares'), ('Antidiabéticos'), ('Respiratorios'), ('Dermatológicos'),
    ('Vitaminas y suplementos'), ('Psicotrópicos'), ('Cuidado personal');

INSERT INTO laboratorios (nombre) VALUES
    ('Laboratorios Vijosa'), ('Laboratorios López'), ('Genfar'), ('Bayer'), ('Pfizer'),
    ('MK'), ('Sanofi'), ('GSK'), ('Laboratorios Suizos'), ('Ancalmo');

INSERT INTO productos (sku, codigo_barras, nombre_comercial, principio_activo, concentracion,
                       forma_farmaceutica, presentacion, categoria_id, laboratorio_id,
                       precio_venta, costo_referencia, requiere_receta, controlado, stock_minimo)
SELECT p.sku, p.barras, p.nombre, p.activo, p.conc, p.forma, p.pres,
       c.id, l.id, p.precio, p.costo, p.receta, p.controlado, p.minimo
FROM (VALUES
    ('MED-0001','7401001000011','Acetaminofén MK','Paracetamol','500 mg','Tableta','Caja x 100 tabletas','Analgésicos y antipiréticos','MK',4.50,2.1000,false,false,20),
    ('MED-0002','7401001000028','Dolofin','Paracetamol','120 mg/5 mL','Jarabe','Frasco 120 mL','Analgésicos y antipiréticos','Laboratorios López',3.25,1.4000,false,false,10),
    ('MED-0003','7401001000035','Ibuprofeno Genfar','Ibuprofeno','400 mg','Tableta','Caja x 30 tabletas','Analgésicos y antipiréticos','Genfar',3.90,1.6500,false,false,15),
    ('MED-0004','7401001000042','Advil','Ibuprofeno','200 mg','Cápsula blanda','Caja x 20 cápsulas','Analgésicos y antipiréticos','Pfizer',6.75,3.9000,false,false,10),
    ('MED-0005','7401001000059','Aspirina','Ácido acetilsalicílico','500 mg','Tableta','Caja x 20 tabletas','Analgésicos y antipiréticos','Bayer',3.40,1.8000,false,false,10),
    ('MED-0006','7401001000066','Amoxicilina Vijosa','Amoxicilina','500 mg','Cápsula','Caja x 21 cápsulas','Antibióticos','Laboratorios Vijosa',5.60,2.4000,true,false,10),
    ('MED-0007','7401001000073','Amoxil Suspensión','Amoxicilina','250 mg/5 mL','Suspensión','Frasco 100 mL','Antibióticos','GSK',7.95,4.1000,true,false,8),
    ('MED-0008','7401001000080','Azitromicina MK','Azitromicina','500 mg','Tableta','Caja x 3 tabletas','Antibióticos','MK',6.20,2.9000,true,false,8),
    ('MED-0009','7401001000097','Ciprofloxacina Genfar','Ciprofloxacina','500 mg','Tableta','Caja x 10 tabletas','Antibióticos','Genfar',4.85,2.0000,true,false,8),
    ('MED-0010','7401001000103','Loratadina MK','Loratadina','10 mg','Tableta','Caja x 10 tabletas','Antialérgicos','MK',2.75,1.1000,false,false,15),
    ('MED-0011','7401001000110','Clarityne','Loratadina','5 mg/5 mL','Jarabe','Frasco 60 mL','Antialérgicos','Bayer',9.80,5.6000,false,false,6),
    ('MED-0012','7401001000127','Cetirizina López','Cetirizina','10 mg','Tableta','Caja x 10 tabletas','Antialérgicos','Laboratorios López',3.10,1.2000,false,false,10),
    ('MED-0013','7401001000134','Omeprazol Vijosa','Omeprazol','20 mg','Cápsula','Caja x 30 cápsulas','Gastrointestinales','Laboratorios Vijosa',4.95,1.9000,false,false,15),
    ('MED-0014','7401001000141','Suero Oral Electrolit','Sales de rehidratación oral','625 mL','Solución oral','Botella 625 mL','Gastrointestinales','Laboratorios Suizos',1.95,0.9500,false,false,24),
    ('MED-0015','7401001000158','Loperamida MK','Loperamida','2 mg','Tableta','Caja x 12 tabletas','Gastrointestinales','MK',2.60,0.9000,false,false,10),
    ('MED-0016','7401001000165','Sal Andrews','Bicarbonato de sodio','5 g','Polvo efervescente','Caja x 50 sobres','Gastrointestinales','GSK',8.40,5.1000,false,false,5),
    ('MED-0017','7401001000172','Losartán Genfar','Losartán potásico','50 mg','Tableta','Caja x 30 tabletas','Cardiovasculares','Genfar',5.30,2.2000,true,false,10),
    ('MED-0018','7401001000189','Enalapril MK','Enalapril','10 mg','Tableta','Caja x 30 tabletas','Cardiovasculares','MK',3.80,1.5000,true,false,10),
    ('MED-0019','7401001000196','Atorvastatina Vijosa','Atorvastatina','20 mg','Tableta','Caja x 30 tabletas','Cardiovasculares','Laboratorios Vijosa',8.90,3.7000,true,false,8),
    ('MED-0020','7401001000202','Metformina López','Metformina','850 mg','Tableta','Caja x 30 tabletas','Antidiabéticos','Laboratorios López',3.95,1.5500,true,false,12),
    ('MED-0021','7401001000219','Glibenclamida MK','Glibenclamida','5 mg','Tableta','Caja x 30 tabletas','Antidiabéticos','MK',2.95,1.0500,true,false,8),
    ('MED-0022','7401001000226','Salbutamol Inhalador','Salbutamol','100 mcg/dosis','Aerosol para inhalación','Inhalador 200 dosis','Respiratorios','GSK',6.50,3.3000,true,false,6),
    ('MED-0023','7401001000233','Ambroxol Ancalmo','Ambroxol','15 mg/5 mL','Jarabe','Frasco 120 mL','Respiratorios','Ancalmo',4.25,1.9000,false,false,8),
    ('MED-0024','7401001000240','Diclofenaco Gel','Diclofenaco dietilamina','1 %','Gel','Tubo 60 g','Dermatológicos','Genfar',5.75,2.6000,false,false,8),
    ('MED-0025','7401001000257','Clotrimazol Crema','Clotrimazol','1 %','Crema','Tubo 20 g','Dermatológicos','MK',3.45,1.3000,false,false,6),
    ('MED-0026','7401001000264','Vitamina C Efervescente','Ácido ascórbico','1 g','Tableta efervescente','Tubo x 10 tabletas','Vitaminas y suplementos','Bayer',4.60,2.2000,false,false,10),
    ('MED-0027','7401001000271','Complejo B Suizos','Vitaminas B1, B6, B12','100/100/1 mg','Tableta','Caja x 30 tabletas','Vitaminas y suplementos','Laboratorios Suizos',6.10,2.7000,false,false,8),
    ('MED-0028','7401001000288','Clonazepam 2 mg','Clonazepam','2 mg','Tableta','Caja x 30 tabletas','Psicotrópicos','Sanofi',12.50,6.2000,true,true,4),
    ('MED-0029','7401001000295','Alprazolam 0.5 mg','Alprazolam','0.5 mg','Tableta','Caja x 30 tabletas','Psicotrópicos','Pfizer',14.20,7.1000,true,true,4),
    ('MED-0030','7401001000301','Alcohol Gel 70 %','Alcohol etílico','70 %','Gel','Frasco 250 mL','Cuidado personal','Laboratorios Suizos',2.25,0.9000,false,false,20),
    ('MED-0031','7401001000318','Bloqueador Solar FPS 50','Óxido de zinc / Octocrileno','FPS 50','Crema','Tubo 120 mL','Cuidado personal','Bayer',13.95,7.8000,false,false,5),
    ('MED-0032','7401001000325','Naproxeno Sódico','Naproxeno','550 mg','Tableta','Caja x 10 tabletas','Analgésicos y antipiréticos','Ancalmo',3.70,1.4500,false,false,10)
) AS p(sku, barras, nombre, activo, conc, forma, pres, categoria, lab, precio, costo, receta, controlado, minimo)
JOIN categorias c ON c.nombre = p.categoria
JOIN laboratorios l ON l.nombre = p.lab
ORDER BY p.sku;

-- Lotes demo: 1 a 3 lotes por producto y sucursal, con cantidades y vencimientos
-- deterministas (algunos por vencer, algunos con stock bajo, algunos agotados).
INSERT INTO lotes (sucursal_id, producto_id, numero_lote, fecha_vencimiento, cantidad, costo_unitario)
SELECT s.id,
       p.id,
       'L' || to_char(CURRENT_DATE, 'YY') || lpad(p.id::text, 3, '0') || s.codigo || n,
       CURRENT_DATE + ((((p.id * 37 + s.id * 11 + n * 53) % 20) * 30) + 25)::int,
       CASE
           WHEN (p.id + s.id) % 9 = 0 THEN 0                                -- agotado
           WHEN (p.id * s.id) % 7 = 0 THEN ((p.id + n) % 4) + 1               -- stock bajo
           ELSE ((p.id * 13 + s.id * 7 + n * 5) % 45) + 12
       END,
       p.costo_referencia
FROM productos p
CROSS JOIN sucursales s
CROSS JOIN generate_series(1, 3) AS n
WHERE n <= 1 + ((p.id + s.id) % 3);

DELETE FROM lotes WHERE cantidad = 0;

INSERT INTO inventario_sucursal (sucursal_id, producto_id, existencia, ubicacion)
SELECT s.id, p.id,
       COALESCE((SELECT SUM(l.cantidad) FROM lotes l WHERE l.sucursal_id = s.id AND l.producto_id = p.id), 0),
       'Estante ' || chr(65 + (p.categoria_id % 6)::int) || '-' || ((p.id % 5) + 1)
FROM productos p CROSS JOIN sucursales s;
