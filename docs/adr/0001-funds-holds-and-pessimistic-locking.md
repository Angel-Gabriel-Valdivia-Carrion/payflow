# ADR 0001: Reservas de fondos y control de concurrencia

**Estado:** Aceptado  
**Etapa:** 1 - accounts-service

## Contexto

Para implementar transferencias entre cuentas, necesito evitar que el dinero de la cuenta de origen se utilice en otras operaciones mientras la transferencia está pendiente.

Por eso, antes de desarrollar el flujo completo de transferencias, decidí implementar un mecanismo de reservas de fondos.

También necesitaba garantizar que las operaciones simultáneas no pudieran utilizar más dinero del que realmente está disponible.

## Decisiones

### 1. Reservas de fondos

Implementé un mecanismo de reservas mediante la entidad `FundsHold`.

Cada cuenta mantiene dos valores:

- `balance`: saldo total de la cuenta.
- `heldAmount`: importe que actualmente se encuentra reservado.

El dinero disponible se calcula mediante:

```java
availableBalance = balance - heldAmount;
```

Cada reserva tiene tres estados posibles:

- `ACTIVE`: el dinero permanece reservado.
- `CAPTURED`: la reserva se confirma y el importe se descuenta del saldo.
- `RELEASED`: la reserva se cancela y el dinero vuelve a estar disponible.

Una reserva activa puede pasar a `CAPTURED` o `RELEASED`. Ambos son estados finales.

### 2. Control de concurrencia

Utilicé bloqueos pesimistas (`PESSIMISTIC_WRITE`) para evitar modificaciones simultáneas sobre los mismos fondos.

En `AccountRepository` implementé `findByIdForUpdate()`, que obtiene y bloquea el registro de la cuenta durante la transacción.

También utilizo este mecanismo en `FundsHoldRepository` para controlar las operaciones concurrentes sobre una misma reserva.

Elegí esta estrategia porque, al trabajar con dinero, prefiero que una operación espere a que termine otra antes que permitir modificaciones simultáneas sobre el mismo saldo.

Adicionalmente, la entidad `Account` utiliza `@Version` como mecanismo de control optimista.

### 3. Idempotencia

Una petición puede recibirse varias veces, por ejemplo, cuando el cliente no recibe una respuesta y vuelve a enviarla.

Para evitar crear reservas duplicadas, cada reserva tiene una referencia única (`reference`).

La lógica de idempotencia está implementada en `HoldService`:

- **Misma referencia y mismos datos:** devuelve la reserva existente.
- **Misma referencia con datos diferentes:** devuelve un conflicto HTTP 409 (`IDEMPOTENCY_CONFLICT`).
- **Repetición de `capture` o `release`:** evita volver a modificar los fondos si la operación ya se realizó.

La referencia también tiene una restricción `UNIQUE` en PostgreSQL, como protección adicional a nivel de base de datos.

### 4. Persistencia e integridad de los datos

Utilicé Flyway para administrar la estructura de la base de datos mediante migraciones SQL.

En `V1__init.sql` definí las tablas, relaciones y restricciones necesarias para proteger la integridad de los datos.

Entre ellas:

- Evitar saldos negativos.
- Evitar importes reservados superiores al saldo.
- Rechazar reservas con importes iguales o inferiores a cero.
- Impedir referencias duplicadas.
- Limitar los estados de reserva a los valores permitidos.

Hibernate utiliza `ddl-auto: validate` para comprobar que las entidades coincidan con el esquema creado por Flyway, sin modificar automáticamente la estructura de la base de datos.

## Pruebas

Para verificar las decisiones implementadas, incorporé pruebas unitarias y de integración con JUnit, Mockito y Testcontainers.

En `AccountsApiIT` incluí, entre otros, los siguientes escenarios:

- **Concurrencia:** 20 solicitudes intentan reservar 10 unidades cada una sobre una cuenta con 100 disponibles. Solo 10 pueden completarse correctamente.
- **Idempotencia concurrente:** 10 solicitudes con la misma referencia generan una sola reserva.
- **Repetición de operaciones:** repetir una reserva o un `capture` no provoca un segundo descuento.
- **Integridad de fondos:** las operaciones no pueden reservar más dinero del disponible.

## Consecuencias y limitaciones

El uso de bloqueos pesimistas hace que las operaciones que afectan a una misma cuenta se ejecuten de forma secuencial. En cambio, las operaciones sobre cuentas diferentes pueden avanzar independientemente.

La idempotencia implementada actualmente cubre las reservas y sus operaciones de confirmación y liberación. Los depósitos todavía no cuentan con esta protección.

Estas decisiones corresponden a la primera etapa de PayFlow y establecen la base para desarrollar el flujo de transferencias entre cuentas en las siguientes etapas.