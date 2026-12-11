# PayFlow

PayFlow es un proyecto personal desarrollado con Java 21 y Spring Boot. Consiste en construir una plataforma de transferencias bancarias basada en microservicios, comenzando por la gestión de cuentas y avanzando hacia las transferencias entre ellas.

Actualmente, la primera etapa está completada: `accounts-service`.

## Tecnologías

- Java 21
- Spring Boot 3
- PostgreSQL
- Spring Data JPA
- Flyway
- Maven
- Docker
- JUnit 5 y Mockito
- Testcontainers
- JaCoCo

## Funcionalidades implementadas

El microservicio `accounts-service` permite:

- Crear cuentas y consultar sus saldos.
- Realizar depósitos.
- Reservar fondos antes de realizar una operación.
- Confirmar (`capture`) o liberar (`release`) una reserva.
- Evitar reservas duplicadas mediante idempotencia.
- Controlar fondos insuficientes y transiciones de estado inválidas.
- Exponer errores mediante RFC 7807 (Problem Details), con códigos de error estables.

## Decisiones técnicas

### Control de concurrencia

Al trabajar con dinero, es importante evitar que dos operaciones simultáneas utilicen los mismos fondos.

Para solucionarlo, implementé bloqueos pesimistas (`PESSIMISTIC_WRITE`) en los repositorios. Mediante `findByIdForUpdate()`, se bloquea el registro correspondiente mientras se ejecuta la transacción.

De esta manera, si dos operaciones intentan modificar simultáneamente una misma cuenta, una debe esperar a que termine la otra.

También incorporé `@Version` en `Account` como mecanismo adicional de control optimista.

Para comprobar este comportamiento, incluí pruebas de integración con solicitudes concurrentes.

### Idempotencia

Una misma petición puede recibirse varias veces, por ejemplo, cuando el cliente no recibe la respuesta y decide enviarla nuevamente.

Para evitar crear reservas duplicadas, cada reserva utiliza una referencia única (`reference`).

La lógica está implementada en `HoldService`:

- Misma referencia y mismos datos: devuelve la reserva existente.
- Misma referencia con datos diferentes: devuelve un conflicto HTTP 409.
- Repetición de `capture` o `release`: evita volver a modificar los fondos cuando la operación ya se realizó.

La referencia también tiene una restricción `UNIQUE` en PostgreSQL.

### Persistencia y validación de datos

Utilicé Flyway para administrar la estructura de la base de datos mediante migraciones SQL.

En `V1__init.sql` definí las tablas, relaciones y restricciones necesarias para proteger la integridad de los datos, incluyendo los saldos, importes y referencias únicas.

Hibernate utiliza `ddl-auto: validate` para comprobar que las entidades coincidan con el esquema administrado por Flyway, sin modificarlo automáticamente.

## Estructura del proyecto

Dentro de `accounts-service`:

- `domain`: entidades y reglas del negocio.
- `repository`: acceso y consultas a la base de datos.
- `service`: lógica y operaciones del negocio.
- `controller`: endpoints de la API.
- `dto`: objetos para recibir y devolver datos.
- `mapper`: conversiones entre entidades y DTOs.
- `exception`: excepciones y manejo centralizado de errores.

## Project structure

payflow/
├── accounts-service/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/payflow/accounts/
│   │   │   │   ├── config/
│   │   │   │   ├── controller/
│   │   │   │   ├── domain/
│   │   │   │   ├── dto/
│   │   │   │   ├── exception/
│   │   │   │   ├── mapper/
│   │   │   │   ├── repository/
│   │   │   │   └── service/
│   │   │   └── resources/
│   │   │       └── db/migration/
│   │   └── test/
│   └── pom.xml
├── docs/
│   └── adr/
├── docker-compose.yml
├── .env.example
└── README.md

## Ejecución

### Requisitos

- Java 21
- Maven 3.9 o superior
- Docker

### Configuración

Crea un archivo `.env` en la raíz del proyecto, tomando `.env.example` como referencia:

```env
ACCOUNTS_DB_PASSWORD=tu_contraseña
```

### Iniciar el proyecto

Desde la carpeta principal:

```bash
docker compose up --build
```

Esto inicia PostgreSQL y `accounts-service`.

La API estará disponible en:

- Swagger UI: http://localhost:8081/swagger-ui.html
- Health: http://localhost:8081/actuator/health

También puedes iniciar solamente PostgreSQL con Docker y ejecutar el microservicio desde IntelliJ o la terminal.

## Pruebas

Desde la carpeta `accounts-service`:

```bash
mvn test
```

Ejecuta las pruebas unitarias y de controladores.

```bash
mvn verify
```

Ejecuta también las pruebas de integración con PostgreSQL mediante Testcontainers y comprueba el umbral de cobertura configurado en JaCoCo (70 %).

El reporte de cobertura se genera en:

`target/site/jacoco/index.html`

## Estado del proyecto

| Etapa | Descripción | Estado |
|---|---|---|
| 1 | accounts-service, PostgreSQL y pruebas | Completada |
| 2 | transfers-service e idempotencia de transferencias | Pendiente |
| 3 | Kafka, Saga y notificaciones | Pendiente |
| 4 | Seguridad JWT, Docker Compose completo y CI | Pendiente |
| 5 | Documentación, diagramas y preparación para entrevistas | Pendiente |

## Próximo paso

Desarrollar `transfers-service` e integrar las operaciones de cuentas para implementar transferencias entre ellas, utilizando las reservas de fondos como parte del flujo.
