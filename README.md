# Pollería Integral

Sistema de gestión de catálogo, promociones, reservas, pedidos, atención de mesas, cocina, caja y reparto, con Spring Boot y PostgreSQL. Incluye interfaces web por rol.

## Requisitos

- JDK 21 y `JAVA_HOME` configurado.
- PostgreSQL 18 (versión usada para validar la demo) con `psql` en PATH.
- Maven 3.9 o superior, o Maven Wrapper incluido (`mvnw.cmd` en Windows, `./mvnw` en Linux/macOS).
- Acceso a Maven Central para descargar dependencias la primera vez.

## Instalación y PostgreSQL

Descarga o clona el repositorio y abre una terminal en su raíz. Crea un usuario PostgreSQL exclusivo y una base nueva; estos nombres son distintos de la base habitual `polleria_integral`:

```sql
-- Ejecutar con un administrador PostgreSQL. Sustituir la contraseña local.
CREATE ROLE polleria_demo_app LOGIN PASSWORD 'CAMBIAR_POR_UNA_CLAVE_LOCAL';
CREATE DATABASE polleria_demo OWNER polleria_demo_app ENCODING 'UTF8' TEMPLATE template0;
```

Importa el archivo completo como propietario de esa base:

```sh
psql -X -W -h localhost -p 5432 -U polleria_demo_app -d polleria_demo -v ON_ERROR_STOP=1 -f database/polleria_demo.sql
```

También puedes abrir `database/polleria_demo.sql` en Query Tool de pgAdmin, conectado a la base nueva, y ejecutar todo el archivo. La importación es transaccional y rechaza una base con tablas en `public`. No es una migración ni debe ejecutarse sobre una base existente.

El SQL contiene las 15 tablas actuales, secuencias, claves primarias y foráneas, restricciones, índices (incluido el índice parcial de atención activa), funciones y los dos triggers de protección de mesas y pedidos. Incorpora las etapas 3.2 y 3.5. Los seis roles son roles de la aplicación en la tabla `roles`, no privilegios de servidor PostgreSQL. No necesita extensiones ni superusuario para importar.

## Configuración y ejecución

La aplicación lee variables de entorno; no guardes contraseñas privadas en archivos versionados. En PowerShell:

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/polleria_demo'
$env:DB_USERNAME = 'polleria_demo_app'
$env:DB_PASSWORD = 'TU_CLAVE_LOCAL'
$env:SERVER_PORT = '8080'
.\mvnw.cmd spring-boot:run
# Alternativa con Maven instalado: mvn spring-boot:run
```

En Linux/macOS:

```sh
export DB_URL='jdbc:postgresql://localhost:5432/polleria_demo'
export DB_USERNAME='polleria_demo_app'
read -s -p 'Clave PostgreSQL: ' DB_PASSWORD; echo
export DB_PASSWORD
./mvnw spring-boot:run
```

Abre <http://localhost:8080> o <http://localhost:8080/login.html>. Para empaquetar: `mvn clean package`; después ejecuta `java -jar target/polleria-integral-0.0.1-SNAPSHOT.jar` con las mismas variables. Para ejecutar pruebas: `mvn test` (las pruebas de integración que requieran base deben apuntar exclusivamente a una base de pruebas).

Se conserva `spring.jpa.hibernate.ddl-auto=validate` y `spring.sql.init.mode=never`. Hibernate valida el esquema al arrancar; `AtencionSchemaGuard` comprueba el índice parcial y los triggers. No se usa Flyway ni se modifica el esquema automáticamente. Los SQL históricos de `src/main/resources/db/migration` y `scripts` son referencias manuales; no los ejecutes después de importar la demo.

## Credenciales de prueba

Contraseña común: `DemoPolleria2026!`. Cada usuario tiene su propio hash BCrypt (coste 10), compatible con Spring Security.

| Rol | Correo |
| --- | --- |
| ADMIN | admin@demo.example |
| CLIENTE | cliente@demo.example |
| MOZO | mozo@demo.example |
| COCINERO | cocinero@demo.example |
| CAJERO | cajero@demo.example |
| REPARTIDOR | repartidor@demo.example |

Son cuentas públicas de demostración, solo para uso local. Los nombres, teléfonos y direcciones son ficticios. La demo incluye 3 categorías, 6 productos, 2 promociones con sus componentes y 6 mesas disponibles. Las promociones tienen vigencia de un año desde la importación. Los pedidos, pagos, reservas, entregas y atenciones empiezan vacíos para probar los flujos desde cero.

## Archivos privados

`.gitignore` excluye `target`, respaldos, archivos temporales, claves y configuración local. Las variables de entorno son la vía recomendada para las credenciales; Spring Boot no carga archivos `.env` automáticamente. Antes de publicar, comprueba `git status --short` y `git diff --cached`: los patrones de exclusión no retiran archivos ya versionados. No compartas `respaldos/` ni exportaciones de bases reales.

## Validación de esta copia

Se importó el SQL con `ON_ERROR_STOP` en una instancia PostgreSQL 18.6 independiente, escuchando solo en `127.0.0.1:55439`, con almacenamiento en `target/demo-validation/pgdata` y base `polleria_demo_validation`. La aplicación arrancó en el puerto 18089 con Hibernate `validate` y `AtencionSchemaGuard` correctos. Se verificó por HTTP el inicio de sesión de los seis roles, usando sesión y token CSRF. No se usó ni modificó la base existente.

Limitación previa: `mvn test` y `mvn package` fallan al compilar `AtencionMesaMigracionPostgresTest.java:110` porque no resuelve `CobroSalonRequest`. Se conservó ese código. Para empaquetar la aplicación mientras se corrige esa prueba, usa `mvn "-Dmaven.test.skip=true" clean package` (necesita descargar las dependencias de empaquetado que falten). En esta validación se compiló el código principal y se ejecutó directamente con su classpath local; no se certificó el empaquetado completo ni la suite de tests. Los registros locales de validación están en `target/demo-validation/`, excluidos de Git.
