# Guion: HU-07, listado de conflictos de patentes
### Duración: unos 6 minutos, contando la demostración. Lo que está en gris se dice; lo demás es lo que haces en pantalla.

**Antes de empezar:** ten abierta la aplicación desplegada y, en otra pestaña, Swagger: la misma dirección terminada en `/swagger-ui.html`.

---

## 1. Presentación

> Hola. A mí me correspondió la HU-07. La historia dice: como supervisor de producción, requiero filtrar y consultar el listado consolidado de conflictos de patentes detectados, para priorizar las fórmulas que requieren revisión urgente.
> Antes de empezar, qué es un conflicto: es cuando una patente menciona, en su título, resumen o reivindicaciones, al menos el 50 por ciento de los materiales de una de nuestras fórmulas, y como mínimo dos.
> Por ejemplo, si una fórmula tiene hierro, cobalto, níquel y carbono, una patente que mencione hierro y cobalto genera conflicto; una que solo mencione cobalto, no. Se comparan los nombres de los materiales, no sus porcentajes.
> Es una alerta de posible infracción, que una persona debe revisar. Esta pantalla reúne todos esos conflictos en un solo lugar. Les voy mostrando qué se puede hacer y qué criterio de aceptación se cumple en cada paso.

## 2. Abrir el listado

**Haz:** entra como administrador y abre **Patentes > Gestión de Conflictos**.

> Lo primero que se puede hacer es simplemente abrir el panel. Sin tocar nada, la pantalla ya consulta el listado sin filtros. Con esto se cumple el **criterio 1**.
> Lo que ven es una tabla con el conflicto, la fórmula, la patente, el estado marcado con una etiqueta y la fecha de detección, y abajo los controles de paginación. Eso es el **criterio 3.5**.
> Vienen 20 conflictos por página, y los más recientes aparecen primero, como pide el **criterio 3.1**.
> Además, el número de conflicto tiene 6 dígitos, la patente el formato PAT seguido de 6 números, el título tiene máximo 60 caracteres y la fecha va como día, mes, año y hora. Con eso se cumplen los **criterios 3.2, 3.3 y 3.4**.

## 3. Filtrar

**Haz:** elige **Detectado** y pulsa **Aplicar filtros**. Después escribe `form-001` y vuelve a aplicar.

> También se puede filtrar. Por estado, con una lista desplegable que solo permite Detectado o Descartado; y por fórmula, escribiendo su código con el formato form, guion y tres números. Los dos se pueden combinar o dejar vacíos, porque son opcionales.
> La página también es un parámetro: es un número desde 1, y por defecto es 1. Aquí se cumplen los **criterios 2.1, 2.2 y 2.3**, y el botón Aplicar filtros completa el **criterio 1**.

## 4. Cuando no hay resultados

**Haz:** deja el estado en **Todos**, escribe `form-003`, aplica y luego pulsa **Limpiar filtros**.

> ¿Qué pasa si no hay nada que mostrar? No es un error. El sistema responde correctamente con la lista vacía, avisa que no se encontraron conflictos con los filtros aplicados y ofrece el botón Limpiar filtros para volver al listado completo. Ese es el **criterio 4.1**.

## 5. Errores desde la pantalla

**Haz:** escribe `FORM-1` y aplica. Después escribe `form-999` y aplica. Al final pulsa **Limpiar filtros**.

> Ahora los errores. Si escribo mal el código, la misma pantalla me avisa y ni siquiera envía la consulta.
> Y si el código está bien escrito pero la fórmula no existe, el sistema se lo pregunta a Materiales y responde que la fórmula consultada no fue encontrada. Es un error 404, el del **criterio 5.4**.

## 6. La respuesta en Swagger y los demás errores

> Ahora muestro el servicio en Swagger, que es la documentación viva de la API y permite probarla.

**Haz:** en **Autenticación**, ejecuta `POST /api/v1/auth/login` y copia el valor de `accessToken`. Pulsa **Authorize**, pégalo y confirma. Hazlo antes de la presentación si no quieres escribir la contraseña delante de todos.

> Primero me autentico, porque el listado exige una sesión. Sin token respondería 401.

**Haz:** abre **Gestión de conflictos**, `GET /api/v1/patentes/conflictos`, pulsa **Try it out** y **Execute** sin llenar nada.

> Este es el servicio que usa la pantalla. Aquí se ve la respuesta completa: la página, el total de páginas, el total de conflictos, la lista y el mensaje. Es el formato del **criterio 3.1**.

**Haz:** escribe `999` en `pagina` y ejecuta.

> En cambio, una página más allá de la última no es un error: responde 200 con la lista vacía. También es parte del **criterio 4.1**.

> Hay otros errores que solo menciono. El servidor también valida los parámetros: un estado, un código de fórmula o un número de página inválidos responden 400, cada uno con su mensaje. Esos son los **criterios 5.1, 5.2 y 5.3**.
> Si Materiales no responde en 5 segundos responde 503 y registra el error con su traceId, que es el **criterio 5.5**. Y si falla la base de datos responde 500 sin mostrar detalles técnicos, el **criterio 5.6**. Estos casos están cubiertos en las pruebas del controller.

## 7. Lo que agregué y la ficha

**Haz:** vuelve a la aplicación, pulsa la cabecera **Versión**, después **Conflicto**, y señala la columna Versión.

> Aparte de los criterios, agregué dos ayudas para priorizar. Se puede ordenar por versión, por conflicto o por fecha. Y se ve la versión de la fórmula: en verde la que coincide con su última revisión, y en gris las anteriores, que conviene volver a verificar.

**Haz:** haz clic en una fila y después pulsa **Cerrar**.

> Por último, al hacer clic en una fila se llama a la HU-08 con el número del conflicto, que es la segunda parte del **criterio 3.5**. Se abre la ficha de la patente. Esa ficha es otra historia; la mía le entrega el identificador.

## 8. Cómo funciona por dentro

> Por dentro está organizado en capas. El controller recibe la petición y valida los parámetros. El service, si filtré por fórmula, primero le pregunta a Materiales si existe, y luego arma la consulta. El repository trae la página desde PostgreSQL. Y el mapper convierte el resultado en un DTO, para entregar solo los datos necesarios y no las entidades de la base de datos. Todo es de solo lectura.

## 9. Qué se hizo de calidad

> Sobre calidad, esto es lo que se hizo.
> Escribí pruebas en cuatro niveles: del controller, del service, del mapper y de integración con un PostgreSQL real levantado con Testcontainers.
> Se mide la cobertura con JaCoCo, con un mínimo del 80 por ciento de líneas y ramas en los paquetes de servicios y excepciones.
> El estilo del código se revisa con Checkstyle, sin violaciones permitidas.
> SonarCloud analiza cada pull request y su control de calidad quedó en verde. Además, el pipeline construye la imagen de Docker.
> El cambio entró por pull request hacia develop, y quedó documentado en Swagger, en el documento de la historia, en el changelog y en el registro de decisiones.

## 10. Cierre

> En resumen: se puede consultar el listado, filtrarlo, recorrerlo por páginas y llegar a la ficha de cada conflicto, con sus errores controlados. Con eso quedan cubiertos los criterios de aceptación de la HU-07. Gracias, ¿tienen preguntas?

---

## Preguntas probables

| Pregunta | Respuesta |
|---|---|
| ¿Quién puede ver el listado? | Cualquier usuario con sesión. El rol Supervisor de producción no existe en el sistema (D-15). |
| ¿Por qué paginar? | Para no traer todos los conflictos de una vez. El PB pide 20 por página. |
| ¿El orden estaba en los criterios? | No, es adicional. Por defecto se mantiene la fecha descendente (D-18). |
| ¿Cómo sabe cuál es la última versión? | Por la última revisión guardada, sin consultar a Materiales. Puede ir atrasada hasta la siguiente revisión (D-19). |
| ¿Una versión nueva borra los conflictos viejos? | No. Solo cambian de estado si un administrador los descarta (HU-09). |
| ¿Cómo probaron los errores? | En las pruebas del controller (`ConflictoControllerTest`), simulando las fallas. |
| ¿Se puede descartar desde aquí? | Desde la ficha, si el conflicto está Detectado y el usuario es administrador (HU-09). |
