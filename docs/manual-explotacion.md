# Manual de explotacion

Guia para instalar, operar y mantener una instalacion de Ekonova.

## 1. Requisitos del servidor

- Java 25 (JRE o JDK).
- 512 MB de memoria RAM minima; 1 GB recomendado.
- Espacio en disco segun el volumen de comprobantes y salvas.
- Puerto TCP libre (por defecto 12000) si usara la interfaz web.
- No requiere MySQL, PostgreSQL ni otro gestor: H2 se ejecuta embebido.
- Para la interfaz JavaFX, un entorno grafico en el puesto de trabajo. En un
  servidor sin pantalla use `--web`.

## 2. Instalacion

1. Copie `ekonova.jar` al servidor.
2. Cree la carpeta de datos:

   ```bash
   sudo mkdir -p /var/lib/ekonova
   sudo chown ekonova:ekonova /var/lib/ekonova
   ```

3. Ejecute una primera prueba:

   ```bash
   java -jar ekonova.jar --web --datos=/var/lib/ekonova --empresa=produccion --puerto=12000
   ```

4. Entre con `admin / admin123` y cambie la clave de inmediato.

## 3. Servicio systemd

Cree `/etc/systemd/system/ekonova.service`:

```ini
[Unit]
Description=Ekonova - sistema contable
After=network.target

[Service]
Type=simple
User=ekonova
Group=ekonova
WorkingDirectory=/opt/ekonova
ExecStart=/usr/bin/java -Xms256m -Xmx768m -jar /opt/ekonova/ekonova.jar \
  --web --datos=/var/lib/ekonova --empresa=produccion --puerto=12000
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
```

Active el servicio:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now ekonova
sudo systemctl status ekonova
```

Los registros salen por `journalctl -u ekonova -f`.

## 4. Publicacion detras de un proxy

Ekonova escucha HTTP en el puerto configurado. Para exponerlo con HTTPS, use
nginx, Caddy o el proxy de su infraestructura:

```nginx
server {
    listen 443 ssl;
    server_name contabilidad.example.cu;

    location / {
        proxy_pass http://127.0.0.1:12000;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }
}
```

No exponga el puerto 12000 directamente a Internet sin TLS y sin restriccion de
origen.

## 5. Carpetas y archivos

| Ruta | Contenido |
| --- | --- |
| `<datos>/<empresa>.mv.db` | Base de datos H2. |
| `<datos>/<empresa>.trace.db` | Traza opcional de H2. |
| `<datos>/salvas/` | Salvas en formato SQL. |
| `<datos>/reportes/` | Reportes guardados desde la web. |

No copie el archivo `.mv.db` mientras el servidor esta escribiendo. Use las
salvas o detenga el servicio antes de copiar.

## 6. Respaldos

### Desde la interfaz

**Auditoria y salvas > Crear salva**. Las salvas se listan con fecha y ruta.
**Restaurar** reemplaza la base actual; el sistema pide confirmacion.

### Desde la linea de comandos

```bash
java -jar ekonova.jar --datos=/var/lib/ekonova --empresa=produccion --cli
```

Seleccione la opcion de salvas.

### Respaldo externo

Copie periodicamente la carpeta de salvas a otro servidor o almacenamiento:

```bash
rsync -av /var/lib/ekonova/salvas/ backup@otro:/backups/ekonova/
```

Pruebe la restauracion al menos una vez al trimestre en un entorno de prueba.

## 7. Tareas programadas

Reportes diarios o mensuales sin interfaz:

```bash
java -jar ekonova.jar --datos=/var/lib/ekonova --empresa=produccion \
  --reporte=balance --salir > /var/log/ekonova/balance-$(date +%F).txt
```

Cree una salva diaria fuera del horario laboral con `cron` o un temporizador de
systemd. Evite ejecutar tareas de escritura simultaneas sobre la misma base.

## 8. Seguridad

- Cambie la clave inicial y exija claves robustas.
- Ejecute el servicio con un usuario sin privilegios.
- Restrinja el puerto a la red interna o al proxy.
- Mantenga TLS en el proxy.
- Limite el acceso a la carpeta de datos y a las salvas.
- Revise periodicamente la auditoria y los usuarios dados de alta.
- Actualice Java y las dependencias ante avisos de seguridad.

## 9. Actualizacion

1. Genere o descargue el nuevo `ekonova.jar`.
2. Cree una salva y detenga el servicio.
3. Reemplace el jar.
4. Inicie el servicio y verifique el periodo y el balance.
5. Si algo falla, detenga el servicio, restaure la salva y vuelva al jar anterior.

El esquema se inicializa de forma idempotente; aun asi, pruebe la actualizacion
en un entorno de copia antes de production.

## 10. Diagnostico

| Sintoma | Revision |
| --- | --- |
| `Address already in use` | Otro proceso usa el puerto; cambie `--puerto` o detenga el proceso. |
| No abre la web | Verifique el puerto, el firewall y el proxy; confirme que inicio con `--web`. |
| No abre la ventana JavaFX | Verifique `DISPLAY`, el entorno grafico o use `xvfb-run` solo para pruebas. |
| `Sesion expirada` | Reinicio del servidor o caducidad de la sesion; vuelva a entrar. |
| `El periodo esta cerrado` | Consulte **Cierres** y el periodo vigente. |
| Error de disco | Compruebe espacio y permisos de la carpeta de datos. |
| Base bloqueada | Asegure una sola instancia por archivo H2. |

## 11. Limites conocidos

- Una instalacion atiende una empresa por archivo de datos. Para varias empresas,
  use carpetas y nombres de empresa distintos.
- La interfaz web esta pensada para red local o VPN; no incluye autenticacion de
  segundo factor. En servidores sin pantalla es la opcion recomendada.
- La restauracion reinicia la sesion de los usuarios conectados.
- Los reportes se generan en texto; la impresion final se realiza desde el
  sistema operativo o el navegador.
