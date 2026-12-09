# Colección de Postman — Patent Sweep

| Archivo | Contenido |
|---|---|
| `patent-sweep.postman_collection.json` | 62 peticiones con pruebas: salud, login, HU-02 a HU-11 y rutas inválidas |
| `local.postman_environment.json` | `baseUrl = http://localhost:8085` |
| `produccion.postman_environment.json` | `baseUrl = https://patent-sweep.inmemorialake.dev` |

## Uso

1. En Postman: **Import** → seleccione los tres archivos.
2. Elija el entorno (arriba a la derecha) y escriba `username` y `password` **en el entorno**:
   son `ADMIN_USUARIO` / `ADMIN_CLAVE` del `.env` (el local o el del servidor). Nunca los guarde en la
   colección ni los suba al repositorio.
3. Ejecute **Autenticación > Login**: guarda el token en la variable `token` y el resto de peticiones lo
   envían como Bearer. Si el token vence (`JWT_EXPIRACION_MINUTOS`), vuelva a ejecutar el login.
4. Opcional: para la prueba del 403 de HU-11, escriba también `usernameServicio` y `passwordServicio` en el
   entorno (`SERVICIO_USUARIO` / `SERVICIO_CLAVE` del `.env`). Si quedan vacíos, esas peticiones se omiten.
5. Para correr todo: clic derecho en la colección → **Run collection**, en el orden en que está.

## Archivos locales de Postman V3

Los archivos de esta carpeta son la colección compartida del equipo. No abra ni convierta estos archivos
directamente como proyecto local de Postman V3, porque Postman puede reemplazarlos por otra estructura.
Para trabajar con el formato local V3, use la carpeta `postman/` en la raíz del repositorio; está excluida
de Git y cada integrante puede mantener allí su colección y entornos. Si Postman ya convirtió archivos aquí,
mueva la colección a `postman/collections/` y los entornos a `postman/environments/`, y vuelva a abrirlos
desde esas nuevas ubicaciones.

## Notas

- Los resultados esperados salen de las APIs simuladas (`patent-sweep/mocks`), que también se usan en producción.
- **Con coincidencias (form-001)** guarda conflictos e historial en la base del entorno. Repetirla no duplica
  conflictos (unicidad por fórmula + patente).
- **Estado con alertas (form-001)** espera que antes se haya ejecutado la búsqueda de `form-001` o un barrido.
- Las búsquedas manuales exigen rol `ADMINISTRADOR`; con una cuenta `SERVICIO` responden 403.
- **HU-03 Evaluación automática** genera un ticket `tck-NNN` aleatorio en cada ejecución. Solo hay 1000 posibles: si
  sale uno ya usado, la primera petición responde 409 (la prueba lo acepta) y basta con volver a ejecutarla. La
  evaluación corre en segundo plano y envía el dictamen al Materiales simulado.
- **HU-07 Gestión de conflictos** y la ficha de **HU-08** exigen rol `ADMINISTRADOR`; con una cuenta `SERVICIO`
  responden 403 (ADR-014). Con la base vacía las consultas responden 200 con la lista vacía.
- **HU-06 Frecuencia del barrido** cambia la frecuencia del entorno a 12 HORAS, prueba los cinco 400 del PB y termina
  restaurando la frecuencia inicial (1 DIAS). Si se corta a la mitad, ejecute la última petición. Solo `ADMINISTRADOR`.
- **HU-10 Criterios de búsqueda** cambia la configuración activa del entorno: la petición válida guarda los valores
  iniciales (`B27B 17/00`, `B24D 3/00` y 5 años), así que también sirve para restaurarlos. Las inválidas no cambian
  nada. Solo `ADMINISTRADOR`.
- **HU-11 Consulta de criterios** solo lee la configuración activa, así que se puede correr en cualquier entorno.
  «Login como SERVICIO» guarda el token de la cuenta técnica en `tokenServicio` (sin tocar `token`) y «Rol SERVICIO →
  403» lo usa; ambas se omiten si el entorno no trae `usernameServicio` y `passwordServicio`.
- **HU-09 Descarte de conflictos** es **irreversible**: toma la primera alerta activa de `form-001` y la descarta.
  Los mocks dejan 2 conflictos en `form-001`, así que tras dos ejecuciones «Descartar» responde 409 (la prueba lo
  acepta). No corra esta carpeta contra producción salvo que quiera descartar esos conflictos; para volver a
  empezar en local, recree la base con `docker compose down -v`.
