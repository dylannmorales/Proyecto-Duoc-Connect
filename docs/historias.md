# Sprints e historias de usuario

Esta versión llega hasta el **Sprint 8**:

| Sprint | Alcance | Estado |
|--------|---------|--------|
| 1 | Registro de usuarios | Incluido |
| 2 | Restablecer contraseña y perfil de usuario | Incluido |
| 3 | Gestionar usuarios y roles (administrador) | Incluido |
| 4 | Unirse a grupos y chat en tiempo real | Incluido |
| 5 | Notificaciones y subir apuntes | Incluido |
| 6 | Buscar, descargar y valorar apuntes (HU-10) | Incluido |
| 7 | Foro: publicar preguntas con imagen opcional (HU-11); responder, votar y aceptar solución (HU-12) | Incluido |
| — | Historias adicionales: compartir apuntes por vínculo (HU-18), editar grupo (HU-19), invitar al grupo por correo (HU-20) | Incluido |
| 8 | Panel de administración completo y moderación de contenido (HU-16, HU-17) | Incluido |
| 8 | Perfil de compañero y recomendación por compatibilidad (HU-13, HU-14) | Incluido |
| — | Historias adicionales: ver el perfil de un compañero (HU-21) e invitarlo a un grupo sin conocer su correo (HU-22) | Incluido |
| — | Mejoras: invitar por correo al crear o editar un grupo, compartir apuntes por correo, quien crea un grupo puede editarlo, selector con búsqueda, botón «Volver» con migas de pan y formularios rediseñados | Incluido |

## Historias de usuario adicionales

Surgieron después del backlog de Fase 1 (que llega hasta HU-17) y continúan su numeración y formato.

| ID | Rol | Funcionalidad | Criterio de aceptación |
|----|-----|---------------|------------------------|
| HU-18 | Estudiante | Compartir un apunte mediante un vínculo que aparece en un modal | Desde la tarjeta o el detalle del apunte, "Compartir" abre un modal con el vínculo `/apuntes/{id}`, el botón "Copiar vínculo" y la opción de enviarlo por Gmail. Quien abre el vínculo con sesión iniciada ve el apunte y puede descargarlo y valorarlo; sin sesión se le pide iniciarla y luego vuelve al apunte. |
| HU-19 | Creador o administrador del grupo | Editar el grupo de estudio | Quien creó el grupo (mientras siga siendo integrante) y el administrador del grupo ven "Editar" y puede cambiar nombre, descripción, carrera, asignatura, cupo y privacidad. El cupo no puede quedar bajo la cantidad de integrantes actuales y la asignatura debe ser de la carrera elegida. Un miembro sin esos permisos recibe 403. |
| HU-20 | Miembro del grupo | Compartir el grupo mediante una invitación por correo | "Compartir" abre un modal donde se agregan correos `@duocuc.cl`, se ven las personas con acceso (nombre, correo y rol) y "Copiar vínculo". Cada invitado recibe un correo con el vínculo `/grupos/unirse/{código}`; si ya tiene cuenta, también una notificación. Los correos no institucionales se rechazan y los que ya son miembros se omiten, informando el resultado de cada uno. |
| HU-21 | Estudiante | Ver el perfil de un compañero desde "Buscar compañeros" | Al hacer clic en una tarjeta de recomendación o de resultado se abre `/companeros/{id}` con bio, carrera, sede, semestre, asignaturas, habilidades, horarios y la compatibilidad conmigo. Solo se muestra si la persona busca compañero y es de mi misma carrera; si no, aparece "Perfil no disponible". |
| HU-22 | Estudiante | Invitar a un compañero a mi grupo sin conocer su correo | En su perfil, "Invitar a mi grupo" permite elegir uno de mis grupos y escribir un mensaje opcional. La persona recibe una notificación y en `/invitaciones` acepta (entra al grupo, aunque sea privado, si hay cupo) o rechaza; quien invitó recibe la respuesta. No se puede invitar dos veces al mismo grupo, a quien ya es integrante ni a un grupo lleno, y el correo nunca se muestra. |

### Acceso por carrera

La carrera se elige al registrarse y el estudiante no puede cambiarla; si quedó mal asignada, la corrige un administrador en *Admin → Usuarios*. Cada estudiante ve y publica solo contenido de su carrera:

| Sección | Regla para el estudiante |
|---------|--------------------------|
| Compañeros y perfiles | Solo personas de su carrera; las demás aparecen como no disponibles |
| Apuntes | Busca, ve, descarga, valora, comparte y sube solo en su carrera, aunque tenga el vínculo de otro apunte |
| Foro | Ve, pregunta, responde y vota solo en su carrera, incluida la temática general |
| Grupos | Ve, crea y se une solo a los de su carrera, aunque tenga el código de otro |
| Invitaciones y compartir | Se omite a quien ya tiene cuenta en otra carrera (`OTRA_CARRERA`) |

El administrador ve todas las carreras. Si corrige la carrera de alguien, esa persona conserva sus grupos, apuntes y preguntas anteriores, y se quitan de su perfil las asignaturas de la carrera antigua.
