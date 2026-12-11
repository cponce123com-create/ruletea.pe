# Registro de aceptación — Ruletea.pe 1.0.0

Estado inicial: pendiente. Este registro no afirma que se hayan ejecutado las comprobaciones. Completar con evidencia del APK exacto; un cambio de revisión, firma o hash requiere repetir las verificaciones aplicables.

## Identidad del candidato
- Paquete: pe.ruletea.app
- versionName: 1.0.0; versionCode: 28
- minSdk 26; targetSdk 36
- Commit de main:
- Run Android CI (push a main):
- Run Android Instrumented Tests (push a main):
- Run Signed Android Release:
- SHA-256 del APK:
- SHA-256 del certificado público esperado:
- Modelo / Android / resolución / escala de fuente / fecha:
- Responsable de QA:

Base de referencia (no evidencia del candidato): main 99ddc73d566a2b799465f78576866f9d5bbee726, CI 48799170865 e instrumentación 48799170893 aprobadas; 74 JVM y 72 instrumentadas; cobertura 98,6 % líneas / 74,6 % ramas.

## Comprobaciones antes de firma
- [ ] PR de candidato y main exacto: ambos workflows exitosos, lint, cobertura mínima 75/60, manifiesto, SAST, OSV, SBOM y smoke release.
- [ ] Entorno release-signing restringido a main y protegido según el plan de GitHub; certificado del propietario confirmado.
- [ ] Artefacto firmado: identidad, firma, certificado, alineación y checksum verificados por el workflow. No publicar debug ni clave efímera.

## Prueba física del APK firmado
Registrar resultado y evidencia por punto (aprobado / fallo / pendiente).
- [ ] Instalación limpia en dispositivo de prueba y creación de PIN; bloqueo progresivo y retorno de selector según PHASE-2-QA.md.
- [ ] Actualización de instalación de prueba con certificado compatible y datos previos: conservar eventos, participantes, números, ganadores, entregas, fotos y PIN. Si el certificado no es compatible, probar restauración de copias cifradas por evento antes de considerar una migración; no desinstalar la instalación con datos originales.
- [ ] Cuatro modalidades, registro masivo, homónimos, edición/retiro, exclusión de ganadores y bloqueo de 0/1/61 elegibles. Mixta conserva participante entre etapas.
- [ ] Casillas 2/26/40/50/60, duraciones 10/45/90 s, resultado coincide con puntero y se guarda antes de animar, no duplicar ronda al rotar/cambiar configuración.
- [ ] Interrupción de proceso: recuperación sin repetir selección; historial y entregas coherentes.
- [ ] EXIF, fotos, respaldo antiguo y nuevo, restauración con revisión de 100 rondas, cancelación sin cambios, exportaciones que no destruyen respaldo anterior.
- [ ] Inicio, asistente, regreso, búsquedas, edición, entregas y cierre; fuente 1/1.5/2, TalkBack, contraste, notch, orientación y multiventana.
- [ ] Audio/foco, narración, reducción de movimiento, segunda pantalla y mando TLS en dos dispositivos; desconexión al abandonar primer plano.
- [ ] Rendimiento según PERFORMANCE-QA.md: registrar FPS, p95 de frame, memoria antes/después de rondas, cierres y modelo. No extrapolar emulador a hardware.
- [ ] Revisar fallos y repetir pruebas afectadas; adjuntar evidencia de la revisión exacta.
- [ ] Aprobación del propietario antes de publicar el APK y SHA256SUMS en GitHub Releases.

## Decisión
- Resultado: pendiente.
- Bloqueos:
- Firma/fecha del responsable:
- Enlace al release publicado: (solo después de aprobación).

No introducir secretos, PIN, contraseñas, nombres reales de participantes ni claves privadas en este registro. Consultar PHASE-2-QA.md, PHASE-3-QA.md, PERFORMANCE-QA.md, RELEASE.md y SECURITY.md. El registro no reemplaza una auditoría independiente ni certifica cumplimiento de tiendas de aplicaciones.
