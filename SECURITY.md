# Política de seguridad

## Alcance
Ruletea.pe es una aplicación gratuita local, sin servicios en la nube. No gestiona dinero, pagos, apuestas ni cuentas remotas. El PIN protege el flujo administrativo normal; no convierte un teléfono comprometido en un entorno de confianza ni el historial en una auditoría inviolable.

## Reportar una vulnerabilidad
Usa el canal privado de GitHub: https://github.com/cponce123com-create/ruletea.pe/security/advisories/new
Si el mantenedor aún no ha habilitado los informes privados, abre una incidencia **sin detalles explotables ni datos personales** solicitando un canal privado. No publiques PIN, archivos de preferencias, claves ni registros de usuarios. Indica versión, impacto, pasos reproducibles con datos ficticios y una propuesta de mitigación si la tienes. El mantenedor debe habilitar Private Vulnerability Reporting en Settings > Security antes de depender de ese canal.

## Controles
- PIN: PBKDF2-HMAC-SHA256 (210.000 iteraciones, sal aleatoria de 16 bytes), verificador cifrado con AES-256-GCM y clave Android Keystore; IV generado por el proveedor. Sin PIN en claro.
- Migración de v0.8 y anteriores: escritura durable del nuevo verificador y eliminación lógica de campos legados en la misma transacción. No se promete borrado forense de copias previas.
- Cinco intentos fallidos y bloqueo de 60 segundos persistente. Reloj local, susceptible a manipulación en dispositivos comprometidos.
- Si falta la clave o el ciphertext no autentica, no se crean nuevas credenciales. No hay recuperación remota. El borrado de datos de Android es destructivo.
- Solo INTERNET y ACCESS_NETWORK_STATE para control remoto opt-in por Wi-Fi; sin almacenamiento amplio. URI concedida por selector. Backup deshabilitado y exclusiones para transferencia/backup en Android 12+.
- Logs con códigos constantes, nunca PIN, sal, hash, ciphertext ni datos de eventos.
- CI: reglas Semgrep locales, manifiesto fuente y combinado de release, JaCoCo y consulta OSV de coordenadas Maven resueltas. Una indisponibilidad del escaneo no equivale a aprobación.
- Claves y firmas de release: nunca versionar keystores ni contraseñas. La firma de distribución requiere clave propia del propietario, entorno protegido y verificación de certificado.

### v0.10
Si existe una clave de Keystore pero falta el ciphertext, el acceso también se bloquea; no se trata como primer inicio. Los informes OSV contienen ámbitos y dependientes directos, severidad publicada y vectores si están disponibles. Una severidad desconocida no elimina ni permite ignorar el hallazgo.

### v0.14 — voz local y audio
El manifiesto declara visibilidad únicamente de servicios de síntesis de voz para Android 11+. No agrega INTERNET ni otros permisos. La narración usa voces españolas que el motor declara instaladas y sin red y solo frases fijas, sin datos de eventos o credenciales; el motor instalado no es auditado por Ruletea.pe. Música original generada localmente; audio limitado a ronda en primer plano y foco concedido.

### v0.15 — registros de eventos
Los participantes usan alias y códigos locales. No se proyectan alias ni se incluyen en CSV; los códigos siguen siendo potencialmente vinculables. Los registros no forman parte de los respaldos de configuración. Entregas validadas contra rondas confirmadas del mismo evento, sin duplicados ni stock negativo; cierre impide nuevas rondas y cambios de operaciones. No se añade red. La persistencia local no es cifrado de datos de gestión ni registro inviolable. El administrador debe proteger el dispositivo y los reportes. Control remoto únicamente diseñado, no habilitado.

### v0.16 — cifrado de operaciones y sesiones remotas
Los registros de gestión locales se cifran con AES-256-GCM mediante Android Keystore y contexto autenticado por ID de evento. La migración retira el JSON anterior tras escritura confirmada; no es borrado forense. No se cifran todos los datos de la app y la exportación CSV requiere protección del usuario. El núcleo de sesión remota usa credencial aleatoria temporal, comparación constante y secuencia; no tiene transporte de red; la reserva de inicio local está integrada. Nunca se debe exponer directamente la aprobación de sesiones. Transporte, emparejamiento autenticado y pruebas en dispositivos siguen pendientes.

### v0.17 — distribución
No introducir keystores ni contraseñas en el repositorio. CI genera un candidato sin firma; Signed Android Release requiere ambos workflows exitosos para la revisión exacta de main, entorno release-signing protegido y huella SHA-256 esperada. La clave se materializa temporalmente y se elimina al terminar; no se incluye en artefactos. La clave efímera del smoke test nunca se distribuye. El propietario configura protecciones y firma; no hay publicación automática. Cifrado local y controles no equivalen a pentest independiente.

### v0.18 — respaldo portable
Archivo .rtb por evento: PBKDF2-HMAC-SHA256 600000 iteraciones, sal nueva, AES-256-GCM por registro con nonce único y header/índice/longitud autenticados. No guarda contraseña, PIN ni clave Keystore en el archivo. El importador verifica límites, autenticidad, hashes y referencias, no sobrescribe eventos reales y vuelve a cifrar operaciones con Keystore local. La contraseña se mantiene temporalmente en memoria y no se garantiza borrado completo de copias internas. La autenticidad del archivo no certifica identidad ni resultados; solo restaurar archivos confiables. Ver docs/ENCRYPTED-BACKUP.md.

### v0.19 — control remoto LAN
El único tráfico propio es el mando local explícito: TLS 1.2/1.3, certificado EC temporal Keystore fijado por SHA-256 en invitación privada, prueba de posesión de 256 bits y confirmación presencial del anfitrión. Un peer y sesión acotada, secuencia exacta, límites, cierre al perder primer plano y sin reintentos automáticos. No exponer puertos al exterior, compartir invitaciones públicamente ni considerar el PIN una garantía ante un dispositivo comprometido. El código copiado puede quedar en el clipboard; no se garantiza su borrado. Solo se transmite estado y comandos acotados; no datos de gestión ni resultados. No se autoriza trust-all, tráfico claro ni nuevos componentes exportados. Pruebas loopback y revisión física/seguridad pendientes; ver docs/REMOTE-CONTROL.md.

### Fase 1 — identidad e historial
Los estados de retiro, las etiquetas históricas de obsequios y las reglas de elegibilidad se almacenan dentro del mismo sobre AES-GCM de operaciones. La numeración es el orden original del registro; no se recicla. La restauración con historial lleno requiere revisar y confirmar el plan exacto después de desbloquear el administrador; se reautentica el archivo antes de confirmar y la contraseña temporal se limpia al cancelar o finalizar. No se cambian los parámetros criptográficos, permisos, PIN ni TLS. El modo participantes muestra los alias públicamente por elección del organizador; los reportes y el historial usan códigos para participantes.
