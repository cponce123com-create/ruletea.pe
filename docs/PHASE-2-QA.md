# Fase 2 — revisión y validación física

## Cambios de API 36
- Android 16 impone edge-to-edge y en pantallas >=600 dp puede ignorar orientación solicitada. Se mantiene la interfaz adaptable a la anchura disponible y el uso de safeDrawingPadding. Probar barras, recortes, teclado, tablets y multiventana; no forzar una excepción de compatibilidad.
- BackHandler de Compose y Activity Result API continúan siendo las rutas de navegación; comprobar gesto atrás predictivo, incluido escenario activo. No se incorpora un permiso nuevo.
- El acceso LAN de Android 16 no exige un permiso nuevo por defecto; mantener red opt-in existente y probar dos dispositivos. Android 17/target 37 se deberá evaluar aparte.
- Referencias: https://developer.android.com/about/versions/16/behavior-changes-16 y https://developer.android.com/privacy-and-security/local-network-permission y https://developer.android.com/training/data-storage/shared/documents-files.

## Pruebas en teléfono real (pendientes)
1. Instalar sobre una copia compatible firmada con la misma clave, sin borrar datos. Revisar PIN y respaldos antiguos.
2. Importar JPEG con cada orientación EXIF, incluida selfie reflejada; comprobar miniatura y pantalla externa. Probar formatos sin EXIF, fotos grandes y corruptas.
3. Iniciar giro de 60 s; cambiar orientación, modo oscuro, fuente y escala, idioma, conectar/desconectar pantalla y usar multiventana. Debe conservar ID, selección y confirmar una sola vez; el audio/mando no deben seguir al perder primer plano. Terminar proceso aparte: recuperar sin resorteo.
4. Fallar PIN cinco veces; adelantar/atrasar hora, reabrir y reiniciar dispositivo. Espera no se acorta por hora/reinicio. Tras el tiempo, fallar cinco más y verificar 120 s. PIN correcto reinicia escalada.
5. Abrir selector de imágenes/documentos, seleccionar o cancelar antes de 30 s; no repetir PIN si callback esperado y dispositivo desbloqueado. Salir a inicio sin selector, bloquear pantalla, regresar sin resultado o tardar más de 30 s; PIN requerido. Android no permite observar todos los desplazamientos dentro del selector externo.
6. Exportar dos veces con el mismo nombre, verificar que el anterior queda intacto y el nuevo se puede restaurar. Simular falta de espacio o proveedor que falla; no considerar éxito un archivo parcial.
7. Android 16 y Android 8/15: probar barras/gestos, pantalla grande, teclado, mando TLS y pantalla externa; ejecutar prueba de instalación release.
8. Verificar repositorio y CI, cobertura del motor 75% líneas/60% ramas y ausencia de nuevos permisos. No fusionar hasta aprobar.

No se ha ejecutado todavía QA física ni una prueba con un proveedor de almacenamiento real que falle a mitad de escritura.

Las pruebas de orientación usan EXIF JPEG y las ocho transformaciones de píxeles; otros formatos dependen del soporte del lector EXIF de la versión de Android. Comprobarlos en dispositivos reales. Se mantiene el formato de credencial v1 como entrada de migración; la escritura v2 no se debe revertir a una APK antigua que solo entienda v1.
