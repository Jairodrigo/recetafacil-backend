# RecetaFácil — Backend 💊

API REST de **RecetaFácil**, una app móvil que lee recetas médicas (incluso escritas a mano) con IA y programa recordatorios para cada toma.

📱 App móvil: [recetafacil-movile](https://github.com/Jairodrigo/recetafacil-movile)

1. El usuario toma una foto de la receta desde la app.
2. Este backend la envía a una IA con visión (Google Gemini), que extrae paciente, médico, fecha y medicamentos (dosis, frecuencia, duración, indicaciones).
3. El usuario revisa y corrige los datos en la app y elige la hora de la primera toma.
4. El backend genera todas las tomas; la app programa notificaciones locales.
5. El usuario marca cada toma como *Tomado* u *Omitido* y ve su % de cumplimiento.
6. Un asistente de IA responde preguntas sobre sus medicamentos.

> ⚠️ **Esta app no reemplaza la indicación médica.** El asistente no da diagnósticos; cuando explica para qué sirve un medicamento lo hace de forma general y recomienda consultar al médico o a un especialista.

---

## Arquitectura

```
┌──────────────────────┐   HTTP + JWT   ┌──────────────────────────┐   JDBC   ┌─────────┐
│  App móvil (Expo)    │ ─────────────▶ │  Backend Spring Boot     │ ───────▶ │  MySQL  │
│  React Native + TS   │                │  Java 17 · puerto 8080   │          └─────────┘
│  notificaciones      │                │  imágenes en /uploads    │   HTTPS  ┌──────────────┐
│  locales             │                │  IaService ──────────────┼────────▶ │ Google Gemini│
└──────────────────────┘                └──────────────────────────┘          └──────────────┘
```

- La **API key de Gemini solo vive en el backend** (variable de entorno). La app nunca la ve.
- La llamada a la IA está aislada en `IaService` (implementación: `GeminiIaService`). Para cambiar de proveedor basta con otra implementación.
- Si un modelo de Gemini está saturado o no responde, el backend prueba automáticamente los **modelos de respaldo**.

### Estructura

```
src/main/java/com/recetafacil/
  config/        Seguridad (JWT, CORS, BCrypt)
  security/      JwtService, JwtFilter
  entity/        Usuario, Receta, Medicamento, Toma, EstadoToma
  repository/    Repositorios JPA
  dto/           Records de request/response
  service/       Auth, Receta, Toma, Chat, Almacenamiento, IaService + GeminiIaService
  controller/    Endpoints REST
  exception/     Manejo global de errores (JSON claro en español)
src/main/resources/application.yml
.env.example
```

---

## Requisitos

| Herramienta | Versión |
|---|---|
| JDK | 17 o superior |
| Maven | 3.9+ |
| MySQL | 8 |
| API key de Gemini | Gratis en [Google AI Studio](https://aistudio.google.com) → *Get API key* |

## Ejecutar

```powershell
copy .env.example .env        # y completa DB_PASSWORD, JWT_SECRET y GEMINI_API_KEY
mvn spring-boot:run
```

- Ejecútalo **desde la carpeta del proyecto** para que lea el archivo `.env`.
- La base de datos `recetafacil` y sus tablas se crean solas.
- Las imágenes se guardan en `uploads/` y el log en `logs/recetafacil.log`.
- Listo cuando aparece `Started RecetaFacilApplication` (puerto **8080**).

Para probar desde el celular, Windows debe permitir conexiones entrantes al puerto 8080. Si no apareció el aviso del firewall, ábrelo manualmente (PowerShell como administrador):

```powershell
New-NetFirewallRule -DisplayName "RecetaFacil backend" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow
```

### Variables de entorno

| Variable | Obligatoria | Descripción |
|---|---|---|
| `DB_PASSWORD` | Sí | Contraseña de MySQL |
| `DB_USER` | No (`root`) | Usuario de MySQL |
| `DB_URL` | No | Por defecto `jdbc:mysql://localhost:3306/recetafacil?...` |
| `JWT_SECRET` | Recomendada | Mínimo 32 caracteres |
| `GEMINI_API_KEY` | Sí | API key de Google Gemini |
| `GEMINI_MODEL` | No (`gemini-3-flash-preview`) | Modelo principal |
| `GEMINI_MODELOS_RESPALDO` | No | Lista separada por comas |

Pueden definirse en `.env` o como variables del sistema.

---

## Endpoints

Todos requieren `Authorization: Bearer <token>`, salvo los de `/api/auth`.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/auth/registro` | `{nombre, email, password}` → `{token, id, nombre, email}` |
| POST | `/api/auth/login` | `{email, password}` → `{token, ...}` |
| POST | `/api/recetas/analizar` | multipart con campo `imagen` → datos extraídos por la IA (no guarda medicamentos) |
| POST | `/api/recetas` | Guarda la receta confirmada y genera todas las tomas |
| GET | `/api/recetas` | Lista de recetas del usuario |
| GET | `/api/recetas/{id}` | Detalle con medicamentos y avance |
| DELETE | `/api/recetas/{id}` | Elimina la receta con sus medicamentos, tomas e imagen |
| GET | `/api/recetas/{id}/imagen` | Foto de la receta |
| GET | `/api/tomas/hoy` | Tomas de hoy |
| GET | `/api/tomas/proximas?limite=50` | Próximas tomas pendientes (para notificaciones) |
| PATCH | `/api/tomas/{id}` | `{estado: "TOMADO" \| "OMITIDO"}` (solo desde la hora programada) |
| GET | `/api/estadisticas/adherencia` | % de tomas cumplidas por medicamento |
| POST | `/api/chat` | `{pregunta, historial?}` → `{respuesta}` |
| GET | `/api/usuarios/me` | Datos del usuario del token |

Los errores siempre tienen la forma `{"error": "mensaje", "campos": {...}}`.

### Reglas de negocio

- **Generación de tomas:** desde la hora de inicio, una toma cada `frecuencia_horas` mientras no se superen los `duracion_dias`. Ejemplo: cada 8 h por 7 días = 21 tomas.
- **Marcar tomas:** una toma solo se puede marcar como *Tomado* u *Omitido* cuando ya llegó su hora, con 1 minuto de tolerancia por diferencias de reloj.
- **Adherencia:** `tomadas / tomas vencidas`. Solo cuentan las tomas cuya hora ya pasó (las futuras no penalizan). Las no marcadas cuentan como no cumplidas.
- **Eliminar receta:** borra sus medicamentos, tomas e imagen.
- **Chat:** responde sobre las recetas, horarios y cumplimiento del usuario usando solo sus datos. Puede explicar de forma general para qué sirve un medicamento y, en ese caso, siempre termina con el aviso: *"Esta es información general. Para una respuesta más certera sobre tu caso, consulta a tu médico o a un especialista."* No da diagnósticos, no recomienda medicamentos ni cambia dosis u horarios.
- **Aislamiento:** cada usuario solo puede ver y modificar sus propios datos e imágenes.
- **Zona horaria:** todo el sistema trabaja en hora de Perú (`America/Lima`).

---

## Tecnologías

Spring Boot 3.3, Java 17, Spring Web, Spring Data JPA, Spring Security + JWT (jjwt), Bean Validation, Lombok, RestClient, MySQL 8 y Google Gemini (visión para leer recetas; texto para el chat).
