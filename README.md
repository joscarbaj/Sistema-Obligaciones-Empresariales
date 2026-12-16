# Sistema de Obligaciones Empresariales

Proyecto de vinculación de **Desarrollo de Software (IF-314) · UNICAH** para **Grupo Empresarial JD**.

El sistema permite registrar obligaciones por empresa, asignar responsables y consultar los vencimientos. Desde el panel de escritorio se pueden revisar los compromisos próximos a vencer y los atrasados. La aplicación Android permite consultar y actualizar obligaciones mediante una API local.

## Arquitectura

| Componente | Función |
| --- | --- |
| [Escritorio](src/main/main.js) | Electron comunica la interfaz HTML y JavaScript con los servicios de Node.js mediante IPC y preload. |
| [Servicios](src/services) | Gestionan el inicio de sesión, las empresas, las obligaciones y los datos del panel. |
| [Base de datos](src/main/database.js) | Conecta los servicios con SQL Server mediante ODBC y autenticación de Windows. |
| [API local](scripts/api-jd.js) | Expone los servicios a Android mediante HTTP y JSON. |
| [Android](android) | Usa Kotlin, Jetpack Compose y Retrofit para acceder a la API. |

La aplicación de escritorio funciona sin iniciar la API. Para usar Android, la API debe permanecer abierta en la computadora.

## Instalación en Windows

Se necesita Git, Node.js con npm, SQL Server y **ODBC Driver 18 for SQL Server**. Para compilar la aplicación móvil también se necesita Android Studio con Android SDK 35.

### 1. Descargar el proyecto

En PowerShell, ejecutar lo siguiente. Si ya se tiene una copia local, abrir la carpeta del proyecto y ejecutar únicamente `npm install`.

```powershell
git clone https://github.com/joscarbaj/Sistema-Obligaciones-Empresariales.git
cd Sistema-Obligaciones-Empresariales
npm install
```

### 2. Preparar SQL Server

Usar una base de desarrollo con el esquema del proyecto. Si la instalación es nueva, solicitar al equipo el script `GrupoEmpresarialJD_SQLServer.sql` o una copia de la base y preparar el esquema antes de continuar. Verificar que existan las tablas `seg.Usuario` y `obl.TipoObligacion`, entre otras.

Crear un archivo `.env` junto a `package.json`. Ejemplo para una instancia local de SQL Server Express:

```dotenv
DB_SERVER=localhost\SQLEXPRESS
DB_DATABASE=GrupoEmpresarialJD
ODBC_DRIVER=ODBC Driver 18 for SQL Server
```

Ajustar `DB_SERVER` al nombre de la instancia que se usa en SQL Server Management Studio. Para una instancia predeterminada local, usar `localhost`. La cuenta de Windows que ejecuta la aplicación debe tener permisos de lectura y escritura sobre la base.

### 3. Cargar los datos iniciales y abrir el sistema

```powershell
npm run init-db
npm start
```

El [inicializador](scripts/inicializarSistema.js) requiere las tablas existentes. Prepara el grupo empresarial, los tipos de obligación y la cuenta inicial `admin` si faltan. Al crear la cuenta, muestra las credenciales de prueba en la terminal. Si la cuenta ya existe, conserva su contraseña.

Para los siguientes inicios basta con ejecutar `npm start`.

> Usar las credenciales iniciales solo en pruebas locales. Cambiarlas antes de trabajar con datos reales. Mantener el archivo `.env` fuera de Git y evitar compartir capturas de la terminal con contraseñas.

## Conectar la aplicación Android

1. Abrir otra terminal en la raíz del proyecto e iniciar la API con `node scripts/api-jd.js`.
2. Abrir [la prueba de conexión](http://127.0.0.1:3000/api/health) en el navegador de la computadora. Si la API logra consultar SQL Server, devuelve `{"ok":true,"datos":{"estado":"conectado"}}`.
3. Abrir la carpeta [android](android) en Android Studio, sincronizar Gradle y ejecutar la aplicación en un dispositivo o emulador con Android 8.0 (API 26) o superior.
4. En **Dirección de la API**, escribir la URL correspondiente y comprobar la conexión antes de iniciar sesión.

| Dispositivo | Dirección de la API | Preparación |
| --- | --- | --- |
| Emulador de Android Studio | `http://10.0.2.2:3000/` | Usar la dirección predeterminada de la aplicación. |
| Celular por USB | `http://127.0.0.1:3000/` | Activar la depuración USB, autorizar la computadora y ejecutar `adb reverse tcp:3000 tcp:3000` con Android SDK Platform-Tools. |

La aplicación agrega las rutas de cada operación. Ingresar solo la URL base, sin `/api/health`. La API usa `JD_API_HOST=127.0.0.1` y `JD_API_PORT=3000` por defecto. Está diseñada para desarrollo local.

## Correo de prueba

El [servicio de correo](src/services/correoService.js) usa Nodemailer y Gmail. Para probarlo, agregar al archivo `.env` los valores de `GMAIL_USER` (remitente), `GMAIL_APP_PASSWORD` (contraseña de aplicación) y `GMAIL_DESTINO` (destinatario de prueba). Reiniciar el proceso después de modificar el archivo.

## Comprobación rápida

1. Iniciar sesión en escritorio y seleccionar una empresa de prueba.
2. Registrar una obligación con responsable y fecha de vencimiento próxima.
3. Comprobar que aparezca en el listado y revisar su estado en el panel.
4. Iniciar sesión en Android, buscar la misma obligación y editarla. Actualizar el listado de escritorio para comprobar que ambas interfaces muestran el cambio.

## Problemas frecuentes

| Síntoma | Qué revisar |
| --- | --- |
| SQL Server rechaza la conexión | Comprobar el nombre de instancia, el controlador ODBC y los permisos de la cuenta de Windows. |
| Aparece `Invalid object name` durante la inicialización | Verificar que `DB_DATABASE` apunte a la base correcta y que se haya cargado el esquema completo. |
| La API muestra `EADDRINUSE` | Consultar primero la ruta de prueba. Si la API ya está activa, utilizar esa instancia. |
| La prueba funciona en Windows pero falla en Android | Revisar la dirección según el dispositivo. Si se reconectó el cable USB, volver a ejecutar `adb reverse`. |
