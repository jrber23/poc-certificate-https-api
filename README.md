# POC API para HTTPS/TLS con certificados

Esta es una API base en Java 21 para que puedas implementar tu propia configuracion HTTPS/TLS y tus propios certificados.

Ahora mismo la API arranca en HTTP plano. No genera certificados, no carga keystores y no configura TLS automaticamente.

## Endpoints

- `GET /` lista los endpoints disponibles.
- `GET /health` devuelve estado basico.
- `GET /api/time` devuelve la hora UTC.
- `GET /api/echo?message=hola` devuelve el mensaje recibido.
- `POST /api/echo` devuelve el body recibido.

## Arrancar la API base

Desde la raiz del proyecto:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run.ps1
```

La API queda disponible en:

```text
http://localhost:8080
```

Puedes cambiar el puerto HTTP:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\run.ps1 -HttpPort 9080
```

## Probar la API

```powershell
curl.exe http://localhost:8080/health
curl.exe http://localhost:8080/api/time
curl.exe "http://localhost:8080/api/echo?message=hola"
curl.exe -X POST http://localhost:8080/api/echo -H "Content-Type: application/json" -d "{\"message\":\"hola\"}"
```

## Pasos para implementar tu HTTPS/TLS

1. Crea tu certificado y clave privada.

   Puedes usar una CA real, una CA interna, `mkcert`, OpenSSL, KeyStore Explorer, `keytool` o la herramienta que prefieras. Para pruebas locales, asegurate de incluir `localhost` y/o `127.0.0.1` como Subject Alternative Name.

2. Decide el formato que va a leer la API.

   En Java lo mas sencillo suele ser un keystore `PKCS12` con extension `.p12` o `.pfx`, que contenga la clave privada y el certificado del servidor.

3. Anade configuracion externa.

   Por ejemplo:

   - `HTTPS_PORT`
   - `KEYSTORE_PATH`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`, si tu keystore tiene varios alias

4. Sustituye `HttpServer` por `HttpsServer`.

   El cambio principal estara en `src/main/java/com/example/api/PlainApiPoc.java`:

   - cargar el keystore desde `KEYSTORE_PATH`
   - inicializar un `KeyManagerFactory`
   - crear un `SSLContext`
   - crear un `HttpsServer`
   - asignar un `HttpsConfigurator`

5. Decide si quieres mantener HTTP.

   Opciones habituales:

   - Solo HTTPS.
   - HTTP y HTTPS a la vez.
   - HTTP solo para redirigir a HTTPS.

6. Prueba la validacion desde cliente.

   Primero prueba ignorando confianza del certificado:

   ```powershell
   curl.exe -k https://localhost:8443/health
   ```

   Despues importa tu certificado o tu CA en el almacen de confianza del cliente y prueba sin `-k`:

   ```powershell
   curl.exe https://localhost:8443/health
   ```

7. Comprueba los detalles TLS.

   Cuando anadas HTTPS, puedes crear un endpoint como `/api/tls` para devolver:

   - protocolo negociado, por ejemplo `TLSv1.3`
   - cipher suite
   - si la conexion es segura

## Comandos utiles

Compilar manualmente:

```powershell
New-Item -ItemType Directory -Force -Path build/classes
javac -d build/classes (Get-ChildItem -Path src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName })
```

Ejecutar manualmente:

```powershell
$env:HTTP_PORT = "8080"
java -cp build/classes com.example.api.PlainApiPoc
```
