# Grupo Empresarial JD — Android

Prototipo Android nativo con Kotlin, Jetpack Compose y Retrofit. Usa la base existente `GrupoEmpresarialJD` por una API HTTP local. No contiene una copia de SQL Server ni usuarios/contraseñas preconfigurados.

## 1. Conectar la API a Electron (Windows)

1. Extrae el ZIP. Conserva tu carpeta de Electron actual, con sus cambios y archivo `.env`.
2. Copia `integracion-api/api-jd.js` a `scripts/api-jd.js` **dentro de tu proyecto Electron existente**. Debe quedar junto a `inicializarSistema.js`.
3. Abre la carpeta de Electron en Visual Studio Code. Abre una terminal en la raíz (donde está `package.json`). Verifica `Get-Content .env`:

    ```ini
    DB_SERVER=CCDANNI\CRUZ
    DB_DATABASE=GrupoEmpresarialJD
    ODBC_DRIVER=ODBC Driver 17 for SQL Server
    ```

4. Ejecuta `node scripts/api-jd.js`. No hace falta instalar paquetes adicionales si Electron ya funciona. Esta API usa `node:http` y los servicios SQL que ya existen. Déjala abierta.
5. En una segunda terminal o navegador abre `http://localhost:3000/api/health`. Debe responder `{"ok":true,"datos":{"estado":"conectado"}}`. Si no, revisa el error en la terminal. Puedes iniciar Electron en otra terminal con `npm start`.

## 2. Abrir Android Studio

- Instala Android Studio, SDK Platform 35 y un emulador Android. Usa JDK 17 o JDK 21 para Gradle (preferiblemente 17). Gradle 8.9 / Android Gradle Plugin 8.7.3 / Kotlin 2.0.21.
- Este ZIP contiene el código y la configuración Gradle, pero **no incluye el JAR binario del wrapper**. No se pudo descargar en el entorno de creación. Ejecuta `preparar-gradle.bat` desde la carpeta extraída para generar el wrapper oficial. Requiere Internet y Java 17/21 (se utiliza el JDK de Android Studio si está en la ruta usual y no hay JAVA_HOME). Si falla por versión Java, configura JAVA_HOME apuntando a un JDK 17 y vuelve a ejecutar el archivo. El script descarga Gradle oficial 8.9, verifica su SHA256 y genera los scripts y JAR del wrapper; no modifica tu proyecto Electron.
- Alternativa: si ya tienes Gradle 8.9 instalado, selecciona esa distribución local en Android Studio o genera el wrapper con `gradle wrapper --gradle-version 8.9` desde esta carpeta.
- En Android Studio: File > Open, selecciona la carpeta `GrupoEmpresarialJD-Android` que contiene `settings.gradle.kts`. No selecciones solamente `app` ni abras un archivo suelto.
- Espera la sincronización Gradle. Si te pide instalar Android SDK 35, acepta. En Settings > Build, Execution, Deployment > Build Tools > Gradle, elige JDK 17/21. No es necesario actualizar las versiones automáticamente.
- Tools > Device Manager > Create device. Selecciona un dispositivo, imagen Android API 35 (o API 26+ compatible), inicia el emulador. Selecciona la configuración `app` y presiona Run (triángulo verde).
- En la pantalla de login deja `http://10.0.2.2:3000/`. Esta es la dirección especial para acceder al host desde el emulador Android. Presiona Probar conexión; luego inicia sesión con las credenciales que ya funcionan en Electron.

## 3. Celular físico (recomendado: USB)

- Activa Opciones de desarrollador y Depuración USB en el celular. Conéctalo por USB, autoriza tu computadora y selecciónalo en Android Studio.
- En PowerShell ejecuta (ajusta la ruta si el SDK se encuentra en otro lugar):

    ```powershell
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:3000 tcp:3000
    ```

- Si hay varios dispositivos, añade `-s SERIAL` después de `adb.exe` para seleccionar el celular. Ejecuta la app desde Android Studio y cambia la dirección de API en login a `http://127.0.0.1:3000/`. La computadora seguirá ejecutando la API. Si desconectas el USB, vuelve a aplicar el reverse cuando reconectes.
- La API escucha únicamente en loopback de forma predeterminada. No abras el puerto SQL Server ni publiques esta API por Internet.
- Alternativa de laboratorio por Wi-Fi (solo datos de prueba, red privada controlada): iniciar con `$env:JD_API_HOST='0.0.0.0'; node scripts/api-jd.js`, permitir TCP 3000 solo desde el dispositivo en el firewall privado, usar `ipconfig` para obtener IPv4 del PC y `http://IP_DEL_PC:3000/` en el celular. No usar en redes compartidas: HTTP transmite credenciales y tokens sin cifrar. Al terminar, detén la API y elimina la variable con `Remove-Item Env:JD_API_HOST`. Para uso empresarial hace falta HTTPS, autorización por roles/empresa, gestión de sesiones y auditoría; no es una versión de producción.

## 4. Pruebas funcionales

- Iniciar sesión y verificar los indicadores del dashboard.
- Consultar empresas y obligaciones existentes; buscar y filtrar por estado.
- Crear una obligación con código de prueba único numérico y título con letras. Seleccionar empresa y tipo, fecha de vencimiento válida y días de anticipación. El responsable y el monto son opcionales.
- Confirmar que código elimina letras y título elimina números; comprobar que no se permite vencimiento anterior al inicio.
- Guardar, ir a Electron y recargar el listado. La obligación debe aparecer en ambos. Editar desde Android y verificar nuevamente. Las listas se actualizan al entrar o pulsar Actualizar, no hay notificaciones push ni sincronización en tiempo real.
- Consultar detalle y cambiar estado de una obligación de prueba. No existe eliminación física de obligaciones en esta versión.

## 5. Archivos

- `app/src/main/java/hn/unicah/grupojd/MainActivity.kt`: interfaz, navegación, formularios y estado.
- `app/src/main/java/hn/unicah/grupojd/Api.kt`: Retrofit, modelos y manejo de respuestas.
- `integracion-api/api-jd.js`: API para copiar a Electron; reutiliza authService, empresaService, obligacionService, dashboardService y database.js.
- `app/build.gradle.kts`: dependencias y configuración.

## 6. Alcance y limitaciones

Pantallas: Login / Dashboard / Empresas (consulta) / Obligaciones (lista) / Detalle / Nueva y edición. Sin edición de empresas desde Android en este avance. No se agregan tablas ni se modifica la base de datos. Las restricciones numéricas y alfabéticas del formulario de obligaciones también se validan en el servidor. Los registros alfanuméricos antiguos siguen visibles, pero para editarlos hay que corregirlos según la nueva regla. Las fechas se ingresan AAAA-MM-DD. Las sesiones se conservan en memoria y se invalidan al reiniciar la API o expirar (8 horas); no se almacenan contraseñas en Android. Permisos: mismos alcances generales que el Electron original; no hay control granular por rol. Cambia la contraseña inicial antes de usar datos reales. HTTP se permite solamente en el build debug.

Se comprobó sintaxis JavaScript y se ejecutaron pruebas de API contra servicios simulados; no se compiló el APK ni se probó con tu SQL Server real porque el entorno de creación no tiene Android SDK, dependencias Gradle ni acceso a tu PC. La primera sincronización/ejecución se debe realizar en Android Studio. Si falla, envía el error completo.
