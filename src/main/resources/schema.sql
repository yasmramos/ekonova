-- Esquema del sistema contable Ekonova (Resolucion 340/2004)
CREATE TABLE IF NOT EXISTS empresa (
  id INT PRIMARY KEY,
  codigo VARCHAR(20) NOT NULL UNIQUE,
  nombre VARCHAR(200) NOT NULL,
  direccion VARCHAR(300),
  telefono VARCHAR(60),
  organismo VARCHAR(200),
  representante VARCHAR(200)
);

CREATE TABLE IF NOT EXISTS moneda (
  codigo VARCHAR(3) PRIMARY KEY,
  nombre VARCHAR(60) NOT NULL,
  tasa_cup DECIMAL(18,6) NOT NULL
);

CREATE TABLE IF NOT EXISTS parametro (
  clave VARCHAR(60) PRIMARY KEY,
  valor VARCHAR(400) NOT NULL,
  descripcion VARCHAR(300)
);

CREATE TABLE IF NOT EXISTS usuario (
  login VARCHAR(40) PRIMARY KEY,
  nombre VARCHAR(120) NOT NULL,
  rol VARCHAR(20) NOT NULL,
  clave_hash VARCHAR(128) NOT NULL,
  activo BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS periodo (
  ejercicio INT NOT NULL,
  mes INT NOT NULL,
  estado VARCHAR(10) NOT NULL,
  fecha_cierre TIMESTAMP,
  PRIMARY KEY (ejercicio, mes)
);

CREATE TABLE IF NOT EXISTS cuenta (
  codigo VARCHAR(20) PRIMARY KEY,
  nombre VARCHAR(200) NOT NULL,
  tipo VARCHAR(20) NOT NULL,
  naturaleza VARCHAR(10) NOT NULL,
  padre VARCHAR(20),
  nivel INT NOT NULL,
  es_nominal BOOLEAN NOT NULL DEFAULT FALSE,
  activa BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS comprobante (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  numero INT,
  fecha DATE NOT NULL,
  tipo VARCHAR(20) NOT NULL,
  documento VARCHAR(60) NOT NULL,
  descripcion VARCHAR(400),
  moneda VARCHAR(3) NOT NULL,
  tasa DECIMAL(18,6) NOT NULL,
  estado VARCHAR(15) NOT NULL,
  total_debe DECIMAL(18,2) NOT NULL DEFAULT 0,
  total_haber DECIMAL(18,2) NOT NULL DEFAULT 0,
  ejercicio INT NOT NULL,
  mes INT NOT NULL,
  origen VARCHAR(30) NOT NULL,
  creado_por VARCHAR(40) NOT NULL,
  creado_en TIMESTAMP NOT NULL,
  posteado_por VARCHAR(40),
  posteado_en TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_comprobante_periodo ON comprobante (ejercicio, mes, estado);
CREATE INDEX IF NOT EXISTS idx_comprobante_numero ON comprobante (ejercicio, numero);

CREATE TABLE IF NOT EXISTS partida (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  comprobante_id BIGINT NOT NULL,
  linea INT NOT NULL,
  cuenta VARCHAR(20) NOT NULL,
  descripcion VARCHAR(300),
  debe DECIMAL(18,2) NOT NULL DEFAULT 0,
  haber DECIMAL(18,2) NOT NULL DEFAULT 0,
  debe_cup DECIMAL(18,2) NOT NULL DEFAULT 0,
  haber_cup DECIMAL(18,2) NOT NULL DEFAULT 0,
  centro_costo VARCHAR(20),
  FOREIGN KEY (comprobante_id) REFERENCES comprobante(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_partida_cuenta ON partida (cuenta);
CREATE INDEX IF NOT EXISTS idx_partida_comprobante ON partida (comprobante_id);

CREATE TABLE IF NOT EXISTS auditoria (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  fecha TIMESTAMP NOT NULL,
  usuario VARCHAR(40) NOT NULL,
  proceso VARCHAR(60) NOT NULL,
  detalle VARCHAR(1000),
  entidad VARCHAR(40),
  entidad_id VARCHAR(60)
);

CREATE TABLE IF NOT EXISTS salva (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  fecha TIMESTAMP NOT NULL,
  usuario VARCHAR(40) NOT NULL,
  tipo VARCHAR(20) NOT NULL,
  ruta VARCHAR(400) NOT NULL,
  detalle VARCHAR(400)
);

CREATE TABLE IF NOT EXISTS modulo_instalado (
  codigo VARCHAR(30) PRIMARY KEY,
  fecha TIMESTAMP NOT NULL,
  estado VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS estado_emitido (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ejercicio INT NOT NULL,
  modelo VARCHAR(60) NOT NULL,
  fecha TIMESTAMP NOT NULL,
  ruta VARCHAR(400)
);

CREATE TABLE IF NOT EXISTS cuenta_banco (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  banco VARCHAR(100) NOT NULL,
  numero VARCHAR(60) NOT NULL,
  moneda VARCHAR(3) NOT NULL,
  cuenta_contable VARCHAR(20) NOT NULL,
  saldo_inicial DECIMAL(18,2) NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS movimiento_banco (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  cuenta_banco_id BIGINT NOT NULL,
  fecha DATE NOT NULL,
  referencia VARCHAR(60),
  descripcion VARCHAR(300),
  tipo VARCHAR(10) NOT NULL,
  importe DECIMAL(18,2) NOT NULL,
  conciliado BOOLEAN NOT NULL DEFAULT FALSE,
  conciliacion_id BIGINT,
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS conciliacion (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  cuenta_banco_id BIGINT NOT NULL,
  fecha DATE NOT NULL,
  saldo_banco DECIMAL(18,2) NOT NULL,
  saldo_libros DECIMAL(18,2) NOT NULL,
  estado VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS almacen (
  codigo VARCHAR(20) PRIMARY KEY,
  nombre VARCHAR(120) NOT NULL,
  estado VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS producto (
  codigo VARCHAR(30) PRIMARY KEY,
  nombre VARCHAR(200) NOT NULL,
  unidad VARCHAR(20) NOT NULL,
  almacen VARCHAR(20) NOT NULL,
  cuenta_inventario VARCHAR(20) NOT NULL,
  precio_unitario DECIMAL(18,4) NOT NULL DEFAULT 0,
  existencia DECIMAL(18,3) NOT NULL DEFAULT 0,
  importe DECIMAL(18,2) NOT NULL DEFAULT 0,
  seccion VARCHAR(30),
  estante VARCHAR(30),
  casilla VARCHAR(30),
  tipo_ajuste VARCHAR(20),
  fecha_apertura DATE,
  fecha_ult_mov DATE
);

CREATE TABLE IF NOT EXISTS lote_inventario (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  fecha TIMESTAMP NOT NULL,
  tipo VARCHAR(15) NOT NULL,
  usuario VARCHAR(40) NOT NULL,
  posteado BOOLEAN NOT NULL DEFAULT FALSE,
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS movimiento_inventario (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  lote BIGINT NOT NULL,
  tipo VARCHAR(15) NOT NULL,
  almacen VARCHAR(20) NOT NULL,
  producto VARCHAR(30) NOT NULL,
  fecha DATE NOT NULL,
  documento VARCHAR(60) NOT NULL,
  prelacion INT NOT NULL,
  cantidad DECIMAL(18,3) NOT NULL,
  importe DECIMAL(18,2) NOT NULL,
  existencia_doc DECIMAL(18,3) NOT NULL,
  existencia_resultante DECIMAL(18,3) NOT NULL DEFAULT 0,
  diferencia DECIMAL(18,3) NOT NULL DEFAULT 0,
  centro_costo VARCHAR(20),
  cuenta_contrapartida VARCHAR(20),
  posteado BOOLEAN NOT NULL DEFAULT FALSE,
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS tercero (
  codigo VARCHAR(20) PRIMARY KEY,
  nombre VARCHAR(200) NOT NULL,
  tipo VARCHAR(15) NOT NULL,
  cuenta VARCHAR(20) NOT NULL,
  telefono VARCHAR(40),
  email VARCHAR(100),
  limite_credito DECIMAL(18,2) NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS factura (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  numero INT NOT NULL,
  cliente VARCHAR(20) NOT NULL,
  fecha DATE NOT NULL,
  vencimiento DATE NOT NULL,
  moneda VARCHAR(3) NOT NULL,
  subtotal DECIMAL(18,2) NOT NULL,
  descuento DECIMAL(18,2) NOT NULL,
  total DECIMAL(18,2) NOT NULL,
  estado VARCHAR(15) NOT NULL,
  comprobante_id BIGINT,
  motivo_cancelacion VARCHAR(300),
  UNIQUE (numero)
);

CREATE TABLE IF NOT EXISTS factura_linea (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  factura_id BIGINT NOT NULL,
  producto VARCHAR(30),
  descripcion VARCHAR(300) NOT NULL,
  cantidad DECIMAL(18,3) NOT NULL,
  precio DECIMAL(18,4) NOT NULL,
  descuento_pct DECIMAL(6,2) NOT NULL DEFAULT 0,
  importe DECIMAL(18,2) NOT NULL,
  costo DECIMAL(18,2) NOT NULL DEFAULT 0,
  FOREIGN KEY (factura_id) REFERENCES factura(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS documento (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tipo VARCHAR(10) NOT NULL,
  tercero VARCHAR(20) NOT NULL,
  documento VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  vencimiento DATE,
  importe DECIMAL(18,2) NOT NULL,
  pendiente DECIMAL(18,2) NOT NULL,
  moneda VARCHAR(3) NOT NULL,
  origen VARCHAR(20),
  referencia_id BIGINT
);

CREATE TABLE IF NOT EXISTS cobro_pago (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tipo VARCHAR(10) NOT NULL,
  tercero VARCHAR(20) NOT NULL,
  documento VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  importe DECIMAL(18,2) NOT NULL,
  moneda VARCHAR(3) NOT NULL,
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS aplicacion (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  cobro_pago_id BIGINT NOT NULL,
  documento_id BIGINT NOT NULL,
  importe DECIMAL(18,2) NOT NULL
);

CREATE TABLE IF NOT EXISTS activo_fijo (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  inventario VARCHAR(30) NOT NULL UNIQUE,
  descripcion VARCHAR(300) NOT NULL,
  area VARCHAR(60) NOT NULL,
  cuenta VARCHAR(20) NOT NULL,
  valor_inicial DECIMAL(18,2) NOT NULL,
  valor_residual DECIMAL(18,2) NOT NULL DEFAULT 0,
  vida_util_meses INT NOT NULL,
  depreciacion_acum DECIMAL(18,2) NOT NULL DEFAULT 0,
  fecha_alta DATE NOT NULL,
  estado VARCHAR(15) NOT NULL,
  tipo VARCHAR(20),
  cuenta_depreciacion VARCHAR(20) NOT NULL
);

CREATE TABLE IF NOT EXISTS depreciacion (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  activo_id BIGINT NOT NULL,
  ejercicio INT NOT NULL,
  mes INT NOT NULL,
  importe DECIMAL(18,2) NOT NULL,
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS trabajador (
  codigo VARCHAR(20) PRIMARY KEY,
  nombre VARCHAR(200) NOT NULL,
  salario_base DECIMAL(18,2) NOT NULL,
  categoria VARCHAR(40),
  activo BOOLEAN NOT NULL DEFAULT TRUE,
  dias_vacaciones DECIMAL(8,2) NOT NULL DEFAULT 0,
  importe_vacaciones DECIMAL(18,2) NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS nomina (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tipo VARCHAR(20) NOT NULL,
  fecha DATE NOT NULL,
  ejercicio INT NOT NULL,
  mes INT NOT NULL,
  total DECIMAL(18,2) NOT NULL,
  comprobante_id BIGINT,
  estado VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS nomina_detalle (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  nomina_id BIGINT NOT NULL,
  trabajador VARCHAR(20) NOT NULL,
  dias DECIMAL(8,2) NOT NULL,
  salario DECIMAL(18,2) NOT NULL,
  vacaciones DECIMAL(18,2) NOT NULL,
  seguridad_social DECIMAL(18,2) NOT NULL,
  impuesto_ft DECIMAL(18,2) NOT NULL,
  otros_descuentos DECIMAL(18,2) NOT NULL,
  neto DECIMAL(18,2) NOT NULL,
  FOREIGN KEY (nomina_id) REFERENCES nomina(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS retencion (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  trabajador VARCHAR(20) NOT NULL,
  tipo VARCHAR(40) NOT NULL,
  importe DECIMAL(18,2) NOT NULL,
  aplicada BOOLEAN NOT NULL DEFAULT FALSE,
  nomina_id BIGINT
);

CREATE TABLE IF NOT EXISTS cierre_modulo (
  ejercicio INT NOT NULL,
  mes INT NOT NULL,
  modulo VARCHAR(30) NOT NULL,
  fecha TIMESTAMP NOT NULL,
  usuario VARCHAR(40) NOT NULL,
  PRIMARY KEY (ejercicio, mes, modulo)
);

CREATE TABLE IF NOT EXISTS apertura (
  ejercicio INT PRIMARY KEY,
  comprobante_id BIGINT NOT NULL,
  estado VARCHAR(15) NOT NULL,
  fecha_cierre TIMESTAMP,
  usuario VARCHAR(40)
);

CREATE TABLE IF NOT EXISTS pedido (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  numero INT NOT NULL,
  cliente VARCHAR(20) NOT NULL,
  fecha DATE NOT NULL,
  estado VARCHAR(15) NOT NULL,
  total DECIMAL(18,2) NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS pedido_linea (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  pedido_id BIGINT NOT NULL,
  producto VARCHAR(30),
  descripcion VARCHAR(300) NOT NULL,
  cantidad DECIMAL(18,3) NOT NULL,
  precio DECIMAL(18,4) NOT NULL,
  FOREIGN KEY (pedido_id) REFERENCES pedido(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS movimiento_activo (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  activo_id BIGINT NOT NULL,
  tipo VARCHAR(20) NOT NULL,
  fecha DATE NOT NULL,
  importe DECIMAL(18,2) NOT NULL DEFAULT 0,
  detalle VARCHAR(300),
  comprobante_id BIGINT
);

CREATE TABLE IF NOT EXISTS ayuda (
  proceso VARCHAR(60) PRIMARY KEY,
  titulo VARCHAR(120) NOT NULL,
  contenido VARCHAR(4000) NOT NULL
);
