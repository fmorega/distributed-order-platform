# Operaciones fiables entre sistemas independientes

## El problema que resuelve el proyecto

Muchas empresas necesitan coordinar distintas aplicaciones para completar una sola operación. Por ejemplo, una venta puede necesitar un sistema de inventario, otro de pagos y otro de gestión de pedidos. Si uno falla a mitad del proceso, pueden aparecer descuadres, operaciones duplicadas o registros que quedan pendientes indefinidamente.

Distributed Order Platform demuestra, mediante un caso práctico de gestión de pedidos, cómo diseñar sistemas backend que afronten esos problemas. No pretende ser una tienda online completa, sino mostrar una forma de coordinar operaciones empresariales complejas.

## Qué capacidades demuestra

| Problema empresarial | Solución demostrada | Beneficio potencial |
| --- | --- | --- |
| Una parte de la operación funciona y otra falla | Se compensan los efectos de la operación anterior | Reducir descuadres y reservas innecesarias |
| Un mensaje se recibe varias veces | Se identifica si ya fue procesado | Evitar repetir efectos de negocio |
| Falla temporalmente la comunicación entre sistemas | El trabajo aceptado queda almacenado y se publica al recuperarse la comunicación | Evitar perder operaciones o tener que volver a introducirlas |
| Una operación contiene datos imposibles de procesar | Se aísla el mensaje para su investigación | Evitar que bloquee indefinidamente el procesamiento |
| Hay procesos antiguos que nunca terminaron | Se detectan y se intenta una recuperación controlada | Reducir trabajo manual e identificar incidencias pendientes |

## Tres demostraciones reales en el entorno local

### 1. El pago es rechazado después de reservar productos

Se reservaron tres unidades de dos productos. El pago se rechazó mientras el servicio de inventario estaba detenido. El pedido permaneció pendiente hasta que el servicio volvió a estar disponible, recuperó el stock y confirmó la compensación. Solo entonces se canceló definitivamente el pedido.

### 2. El sistema de comunicación deja de funcionar

Con Kafka detenido, la aplicación aceptó un pedido nuevo y almacenó el trabajo pendiente. Se observaron dos intentos fallidos de publicación. Al recuperar Kafka, los sistemas retomaron el proceso y confirmaron el pedido sin repetir la petición ni reiniciar las aplicaciones.

### 3. Dos operaciones antiguas quedan bloqueadas

Dos pedidos creados en noviembre de 2026 seguían pendientes en diciembre. Un proceso de reconciliación detectó ambos, recuperó sus comandos originales y registró las acciones realizadas. Los pedidos terminaron correctamente cancelados por sus respectivas reglas de negocio, en vez de continuar bloqueados.

## Aplicaciones fuera del comercio electrónico

Estos patrones pueden adaptarse a integraciones entre sistemas de facturación y ERP, logística, conciliaciones económicas, procesamiento de datos, automatización de tareas y flujos de validación. Son especialmente útiles cuando hay operaciones que se duplican, fallan a mitad de camino o necesitan recuperar su estado sin depender de intervenciones manuales constantes.

El proyecto no implementa por sí mismo todos esos sectores. Una integración financiera real, por ejemplo, necesitaría garantías adicionales del proveedor, seguridad y controles regulatorios.

## Alcance

La demostración incluye tres servicios backend, bases de datos independientes, mensajería asíncrona, recuperación de errores y pruebas del núcleo de negocio. Los pagos son simulados. No se presentan cifras de ahorro económico ni garantías de producción que no hayan sido medidas.

[Arquitectura técnica](architecture.md) · [Guía de demostración](demo-guide.md) · [English version](business-overview.md)
