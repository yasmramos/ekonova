-- Datos iniciales: plan de cuentas cubano y catalogos basicos.
INSERT INTO moneda (codigo, nombre, tasa_cup) VALUES ('CUP', 'Peso cubano', 1.000000);
INSERT INTO moneda (codigo, nombre, tasa_cup) VALUES ('USD', 'Dolar estadounidense', 24.000000);
INSERT INTO moneda (codigo, nombre, tasa_cup) VALUES ('MLC', 'Moneda libremente convertible', 24.000000);

INSERT INTO parametro (clave, valor, descripcion) VALUES ('entidad.nombre', 'Empresa Demo Ekonova', 'Nombre de la entidad que opera el sistema');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('entidad.direccion', 'La Habana, Cuba', 'Direccion de la entidad');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('entidad.organismo', 'Ministerio de Finanzas y Precios', 'Organismo al que responde');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('nomina.pct_vacaciones', '9.09', 'Por ciento de acumulacion de vacaciones');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('nomina.pct_seguridad_social', '5.00', 'Por ciento de contribucion a la seguridad social del trabajador');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('nomina.pct_impuesto_ft', '5.00', 'Por ciento del impuesto por utilizacion de la fuerza de trabajo');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('inventario.metodo', 'PROMEDIO', 'Metodo de valoracion de inventarios');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('cobros.edades', '30,60,90,180', 'Rangos de edades para el analisis de cobros y pagos');
INSERT INTO parametro (clave, valor, descripcion) VALUES ('sistema.moneda_base', 'CUP', 'Moneda base del sistema');

INSERT INTO cuenta (codigo, nombre, tipo, naturaleza, padre, nivel, es_nominal, activa) VALUES
 ('1', 'ACTIVO', 'ACTIVO', 'DEUDORA', NULL, 1, FALSE, TRUE),
 ('11', 'Efectivo en caja y banco', 'ACTIVO', 'DEUDORA', '1', 2, FALSE, TRUE),
 ('101', 'Caja', 'ACTIVO', 'DEUDORA', '11', 3, FALSE, TRUE),
 ('102', 'Banco', 'ACTIVO', 'DEUDORA', '11', 3, FALSE, TRUE),
 ('12', 'Cuentas por cobrar', 'ACTIVO', 'DEUDORA', '1', 2, FALSE, TRUE),
 ('103', 'Efectos por cobrar', 'ACTIVO', 'DEUDORA', '12', 3, FALSE, TRUE),
 ('104', 'Cuentas por cobrar a clientes', 'ACTIVO', 'DEUDORA', '12', 3, FALSE, TRUE),
 ('105', 'Otras cuentas por cobrar', 'ACTIVO', 'DEUDORA', '12', 3, FALSE, TRUE),
 ('13', 'Inventarios', 'ACTIVO', 'DEUDORA', '1', 2, FALSE, TRUE),
 ('111', 'Inventario de mercancias', 'ACTIVO', 'DEUDORA', '13', 3, FALSE, TRUE),
 ('112', 'Inventario de materias primas', 'ACTIVO', 'DEUDORA', '13', 3, FALSE, TRUE),
 ('15', 'Activos fijos', 'ACTIVO', 'DEUDORA', '1', 2, FALSE, TRUE),
 ('121', 'Activos fijos tangibles', 'ACTIVO', 'DEUDORA', '15', 3, FALSE, TRUE),
 ('122', 'Depreciacion acumulada', 'ACTIVO', 'ACREEDORA', '15', 3, FALSE, TRUE),
 ('2', 'PASIVO', 'PASIVO', 'ACREEDORA', NULL, 1, FALSE, TRUE),
 ('21', 'Cuentas por pagar', 'PASIVO', 'ACREEDORA', '2', 2, FALSE, TRUE),
 ('201', 'Efectos por pagar', 'PASIVO', 'ACREEDORA', '21', 3, FALSE, TRUE),
 ('202', 'Cuentas por pagar a proveedores', 'PASIVO', 'ACREEDORA', '21', 3, FALSE, TRUE),
 ('203', 'Otras cuentas por pagar', 'PASIVO', 'ACREEDORA', '21', 3, FALSE, TRUE),
 ('23', 'Obligaciones con el Estado y los trabajadores', 'PASIVO', 'ACREEDORA', '2', 2, FALSE, TRUE),
 ('211', 'Seguridad social por pagar', 'PASIVO', 'ACREEDORA', '23', 3, FALSE, TRUE),
 ('212', 'Impuesto fuerza de trabajo por pagar', 'PASIVO', 'ACREEDORA', '23', 3, FALSE, TRUE),
 ('213', 'Retenciones y descuentos por pagar', 'PASIVO', 'ACREEDORA', '23', 3, FALSE, TRUE),
 ('214', 'Nominas por pagar', 'PASIVO', 'ACREEDORA', '23', 3, FALSE, TRUE),
 ('215', 'Vacaciones por pagar', 'PASIVO', 'ACREEDORA', '23', 3, FALSE, TRUE),
 ('3', 'PATRIMONIO', 'PATRIMONIO', 'ACREEDORA', NULL, 1, FALSE, TRUE),
 ('301', 'Capital', 'PATRIMONIO', 'ACREEDORA', '3', 2, FALSE, TRUE),
 ('310', 'Resultados de ejercicios anteriores', 'PATRIMONIO', 'ACREEDORA', '3', 2, FALSE, TRUE),
 ('320', 'Resultado del ejercicio', 'PATRIMONIO', 'ACREEDORA', '3', 2, FALSE, TRUE),
 ('4', 'INGRESOS', 'INGRESO', 'ACREEDORA', NULL, 1, TRUE, TRUE),
 ('401', 'Ventas', 'INGRESO', 'ACREEDORA', '4', 2, TRUE, TRUE),
 ('402', 'Ingresos por servicios', 'INGRESO', 'ACREEDORA', '4', 2, TRUE, TRUE),
 ('409', 'Otros ingresos', 'INGRESO', 'ACREEDORA', '4', 2, TRUE, TRUE),
 ('5', 'GASTOS', 'GASTO', 'DEUDORA', NULL, 1, TRUE, TRUE),
 ('501', 'Costo de ventas', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('502', 'Gastos de salarios', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('503', 'Gastos generales', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('504', 'Depreciacion', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('505', 'Gastos financieros', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('506', 'Gastos de vacaciones', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('507', 'Impuesto utilizacion fuerza de trabajo', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('508', 'Contribucion a la seguridad social', 'GASTO', 'DEUDORA', '5', 2, TRUE, TRUE),
 ('8', 'CUENTAS DEUDORAS TRANSITORIAS', 'TRANSITORIA', 'DEUDORA', NULL, 1, FALSE, TRUE),
 ('801', 'Cuentas deudoras transitorias', 'TRANSITORIA', 'DEUDORA', '8', 2, FALSE, TRUE),
 ('9', 'CUENTAS ACREEDORAS TRANSITORIAS', 'TRANSITORIA', 'ACREEDORA', NULL, 1, FALSE, TRUE),
 ('901', 'Cuentas acreedoras transitorias', 'TRANSITORIA', 'ACREEDORA', '9', 2, FALSE, TRUE);

INSERT INTO almacen (codigo, nombre, estado) VALUES ('ALM01', 'Almacen central', 'ABIERTO');
INSERT INTO almacen (codigo, nombre, estado) VALUES ('ALM02', 'Almacen de produccion', 'ABIERTO');

INSERT INTO tercero (codigo, nombre, tipo, cuenta, telefono, email, limite_credito) VALUES
 ('CLI001', 'Cliente Mayorista La Habana', 'CLIENTE', '104', '78880001', 'cliente1@example.cu', 50000.00),
 ('CLI002', 'Cliente Minorista Vedado', 'CLIENTE', '104', '78880002', 'cliente2@example.cu', 20000.00),
 ('PRV001', 'Proveedor Agropecuario', 'PROVEEDOR', '202', '78880003', 'proveedor1@example.cu', 0),
 ('PRV002', 'Proveedor de Insumos', 'PROVEEDOR', '202', '78880004', 'proveedor2@example.cu', 0);
