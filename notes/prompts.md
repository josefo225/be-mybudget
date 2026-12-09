------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
Quiero crear una apliccacion para administrar mis finanzas personales
Arquitectura: Quiero que me des toda las recomendaciones de arquiectura para crear esta aplicacion
Como unico requisito el Backend RESTFUll en java con spring boots y graddle
el front end web me gustaria una recomendacion, como requisito javasript based y dame parametros para portabilidad a una applicacion de celular
incluye react para este analisis por favor
Entre las recomendaciones quiero standares, buenas practicas de programacion, aplicacion de patrones de diseño
Ideas que se pueden implementar a nivel de arquitectura del sistema y desiciones tecnicas que deberia tomar
Dame todo esto para poder darselo de forma clara y resumida como para que una IA lo interprete

------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------

Logica de Negocio: el mismo se va a regir por un sistema de cuentas y transacciones.
	Cuenta
		Nombre
		Moneda
		Tipo Cuenta (DEBITO, CREDITO, EFECTIVO)
		Banco
	Transaccion
		Fecha
		Cuenta
		Descripcion
		FechaBancaria
		ReferenciaBancaria		
		DescripcionBancaria
		flotante
		Monto
		TC
		categoria
		/que si ya esta cuadrada en la contabilidad
		/agregar transacciones futuras presupuestadas
	
	Categorias
		nombre
		padre
		hija	
	
	Moneda
		codigo
		nombre
		simbolo
		
	Configuracion
		nombre
		valor
	
		
Todas estas entidades deben tener informacion de audtoria como creado, modificado, modificadoBy	
Ves alguna mejora a este modelo?

------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
Actúa como un arquitecto de software senior. Diseña y construye la base de una aplicación de finanzas personales con un enfoque pragmático (sin sobreingeniería innecesaria): un backend RESTful principal en Java + Spring Boot + Gradle, un subproyecto dedicado de autenticación/seguridad (JWT + refresh token / OAuth2), base de datos PostgreSQL, y un frontend web en React + TypeScript preparado para iOS y Android mediante Capacitor.

### 1. Arquitectura General y Estilo
- **Backend de finanzas:** Arquitectura en capas pragmática con lógica financiera aislada en servicios/dominio (sin multi-módulo complejo ni interfaces redundantes cuando solo hay una implementación).
- **Subproyecto de seguridad / auth:** Componente o subproyecto separado encargado de emitir y renovar tokens (`JWT` de corta duración + `refresh token` con rotación / `OAuth2`), validados por el backend de finanzas mediante recurso protegido / firma o introspección según el flujo acordado.
- **Base de datos:** PostgreSQL como motor relacional principal (transacciones ACID, precisión decimal exacta y migraciones con Flyway o Liquibase).
- **Frontend Web y Móvil:** React + TypeScript, `TanStack Query` para estado servidor/caché y `Zustand` o `Context` para estado ligero de UI/filtros, empaquetado para móvil con **Capacitor** (el modelo multimoneda se definirá al implementar las entidades).
- **Todo lo codificado debe ser en ingles, incluso los comentarios

### 2. Estructura de Paquetes del Backend Principal (`com.finanzas.app`)
Organizar por tipo de uso:
- `config/`: Seguridad (validación de tokens emitidos por el subproyecto auth), CORS, OpenAPI/Swagger, beans globales, manejo de fechas/zonas horarias.
- `controller/`: Endpoints REST (`@RestController`) delgados, validación de entrada y delegación a `service`.
- `service/`: Lógica de negocio, reglas financieras, cálculos, transacciones atómicas (`@Transactional`) y agregaciones.
- `repository/`: Interfaces de acceso a datos con Spring Data JPA (y especificaciones/filtros cuando aplique).
- `entity/`: Entidades JPA y enums del dominio (incluyendo bases para multimoneda al modelar).
- `dto/`: Objetos de transferencia de datos (requests, responses, filtros) separados de `entity` (con mapeo limpio, p. ej., MapStruct).
- `exception/`: Excepciones de dominio/aplicación y `@RestControllerAdvice` centralizado (formato estándar tipo `RFC 9457` Problem Details).

### 3. Estándares, Buenas Prácticas y Patrones de Diseño
- **API RESTful:** Versionada (`/api/v1/...`), códigos HTTP adecuados (`200`, `201`, `204`, `400`, `401`, `403`, `404`, `409`, `422`), paginación (`Pageable`) y ordenamiento explícito.
- **Dinero y precisión:** Usar `BigDecimal` con escala definida y moneda explícita (`Currency` o código ISO); nunca `float` ni `double`. Preparar la capa de entidades para multimoneda sin complicar en exceso antes de modelarlas.
- **Idempotencia:** Soportar clave de idempotencia en operaciones críticas (creación de movimientos o transferencias) para evitar duplicados ante reintentos de red o reconexiones en Capacitor.
- **Patrones útiles:** `Repository`, `Strategy` (p. ej., reglas de categorización, formatos de importación o conversión de moneda), `Factory` (creación de movimientos recurrentes o transferencias), `DTO / Mapper`.
- **Calidad y pruebas:** Gradle con *Version Catalogs* (`libs.versions.toml`), migraciones de PostgreSQL con Flyway o Liquibase, pruebas unitarias con JUnit 5 + Mockito y pruebas de integración con Testcontainers (PostgreSQL).

### 4. Parámetros de Portabilidad Móvil con Capacitor (Frontend React)
- Separar capa de acceso a API y reglas/tipos en TypeScript independiente de APIs del navegador (`window`, `document`, `localStorage` directo).
- Diseño *mobile-first* y *responsive*, áreas táctiles cómodas y formateo centralizado de moneda, números, fechas y zonas horarias.
- Usar abstracciones para almacenamiento de tokens y estado entre web y Capacitor (p. ej., plugins nativos seguros en móvil cuando aplique), más manejo de errores de red, reintentos y base para caché/sincronización.

### 5. Capacidades Clave
- **Dominio base:** Cuentas, transferencias atómicas entre cuentas, ingresos/gastos, categorías, presupuestos con alertas de umbral y resúmenes/reportes (con multimoneda aterrizada en la fase de entidades).

Entrega primero un resumen ejecutivo de la arquitectura y luego el código base inicial ordenado por los paquetes indicados.

Ademas crea un archivo md para que utilices de contexto en este proyecto, en el que detalles todo lo relevante para que en los proximos pasos realices el proceso de desarrollo con todo lo requerido



Montar CRUD siguiendo el standar RESTFull para cada una de estas entidades exepto Moneda
Para configuracion solo crea hasta la capa de servicio.

