# Plan de cuentas inicial

Plan de cuentas de referencia inspirado en la Resolucion No. 340/2004. Las
cuentas de agrupacion no admiten partidas; solo las cuentas de ultimo nivel
(afectables) se usan en comprobantes.

| Codigo | Nombre | Tipo | Naturaleza | Padre | Afectable |
| --- | --- | --- | --- | --- | --- |
| 1 | ACTIVO | ACTIVO | DEUDORA | - | No |
| 11 | Efectivo en caja y banco | ACTIVO | DEUDORA | 1 | No |
| 101 | Caja | ACTIVO | DEUDORA | 11 | Si |
| 102 | Banco | ACTIVO | DEUDORA | 11 | Si |
| 12 | Cuentas por cobrar | ACTIVO | DEUDORA | 1 | No |
| 103 | Efectos por cobrar | ACTIVO | DEUDORA | 12 | Si |
| 104 | Cuentas por cobrar a clientes | ACTIVO | DEUDORA | 12 | Si |
| 105 | Otras cuentas por cobrar | ACTIVO | DEUDORA | 12 | Si |
| 13 | Inventarios | ACTIVO | DEUDORA | 1 | No |
| 111 | Inventario de mercancias | ACTIVO | DEUDORA | 13 | Si |
| 112 | Inventario de materias primas | ACTIVO | DEUDORA | 13 | Si |
| 15 | Activos fijos | ACTIVO | DEUDORA | 1 | No |
| 121 | Activos fijos tangibles | ACTIVO | DEUDORA | 15 | Si |
| 122 | Depreciacion acumulada | ACTIVO | ACREEDORA | 15 | Si |
| 2 | PASIVO | PASIVO | ACREEDORA | - | No |
| 21 | Cuentas por pagar | PASIVO | ACREEDORA | 2 | No |
| 201 | Efectos por pagar | PASIVO | ACREEDORA | 21 | Si |
| 202 | Cuentas por pagar a proveedores | PASIVO | ACREEDORA | 21 | Si |
| 203 | Otras cuentas por pagar | PASIVO | ACREEDORA | 21 | Si |
| 23 | Obligaciones con el Estado y los trabajadores | PASIVO | ACREEDORA | 2 | No |
| 211 | Seguridad social por pagar | PASIVO | ACREEDORA | 23 | Si |
| 212 | Impuesto fuerza de trabajo por pagar | PASIVO | ACREEDORA | 23 | Si |
| 213 | Retenciones y descuentos por pagar | PASIVO | ACREEDORA | 23 | Si |
| 214 | Nominas por pagar | PASIVO | ACREEDORA | 23 | Si |
| 215 | Vacaciones por pagar | PASIVO | ACREEDORA | 23 | Si |
| 3 | PATRIMONIO | PATRIMONIO | ACREEDORA | - | No |
| 301 | Capital | PATRIMONIO | ACREEDORA | 3 | Si |
| 310 | Resultados de ejercicios anteriores | PATRIMONIO | ACREEDORA | 3 | Si |
| 320 | Resultado del ejercicio | PATRIMONIO | ACREEDORA | 3 | Si |
| 4 | INGRESOS | INGRESO | ACREEDORA | - | No |
| 401 | Ventas | INGRESO | ACREEDORA | 4 | Si |
| 402 | Ingresos por servicios | INGRESO | ACREEDORA | 4 | Si |
| 409 | Otros ingresos | INGRESO | ACREEDORA | 4 | Si |
| 5 | GASTOS | GASTO | DEUDORA | - | No |
| 501 | Costo de ventas | GASTO | DEUDORA | 5 | Si |
| 502 | Gastos de salarios | GASTO | DEUDORA | 5 | Si |
| 503 | Gastos generales | GASTO | DEUDORA | 5 | Si |
| 504 | Depreciacion | GASTO | DEUDORA | 5 | Si |
| 505 | Gastos financieros | GASTO | DEUDORA | 5 | Si |
| 506 | Gastos de vacaciones | GASTO | DEUDORA | 5 | Si |
| 507 | Impuesto utilizacion fuerza de trabajo | GASTO | DEUDORA | 5 | Si |
| 508 | Contribucion a la seguridad social | GASTO | DEUDORA | 5 | Si |
| 8 | CUENTAS DEUDORAS TRANSITORIAS | TRANSITORIA | DEUDORA | - | No |
| 801 | Cuentas deudoras transitorias | TRANSITORIA | DEUDORA | 8 | Si |
| 9 | CUENTAS ACREEDORAS TRANSITORIAS | TRANSITORIA | ACREEDORA | - | No |
| 901 | Cuentas acreedoras transitorias | TRANSITORIA | ACREEDORA | 9 | Si |

## Uso recomendado

| Proceso | Cuenta de debito | Cuenta de credito |
| --- | --- | --- |
| Venta de contado | 101 Caja / 102 Banco | 401 Ventas |
| Venta a credito | 104 Cuentas por cobrar | 401 Ventas |
| Cobro a cliente | 101/102 | 104 Cuentas por cobrar |
| Compra a credito | 111 Inventario / 503 Gasto | 202 Cuentas por pagar |
| Pago a proveedor | 202 Cuentas por pagar | 101/102 |
| Costo de ventas | 501 Costo de ventas | 111 Inventario |
| Nomina | 502 Gastos de salarios / 506 Vacaciones | 211/212/214/215 |
| Depreciacion | 504 Depreciacion | 122 Depreciacion acumulada |
| Cierre de ingresos | 401/402/409 | 320 Resultado del ejercicio |
| Cierre de gastos | 320 Resultado del ejercicio | 501-508 |

Las cuentas 8 y 9 se reservan para partidas transitorias y deben quedar en cero
al cierre del periodo.

## Personalizacion

El plan se carga desde `src/main/resources/seed.sql` en una base nueva. Para
agregar cuentas:

1. Use la API `POST /api/cuentas` o la linea de comandos.
2. Indique codigo numerico, nombre, tipo, naturaleza y cuenta padre.
3. Marque la cuenta como afectable solo si no tendra hijas.
4. No cambie el codigo de una cuenta con movimientos; cree una cuenta nueva y
   traslade el saldo con un comprobante.

Valide siempre los cambios contra las normas vigentes y la autorizacion de su
entidad antes de usarlos en contabilidad oficial.
