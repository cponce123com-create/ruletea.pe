# Modalidad presencial: prototipo local

Esta modalidad es una prueba local. No acepta ni liquida dinero real, no dispone de caja, control de acceso, inventario ni auditoría resistente a manipulaciones. Antes de cualquier operación real se requieren almacenamiento confiable, conciliación, revisión independiente y verificación de los requisitos aplicables al evento.

## Distribución de la rueda

| Opción | Casillas | Probabilidad |
| --- | ---: | ---: |
| 1× | 21 | 21/54 ≈ 38,89 % |
| 2× | 13 | 13/54 ≈ 24,07 % |
| 5× | 7 | 7/54 ≈ 12,96 % |
| 10× | 4 | 4/54 ≈ 7,41 % |
| La Moneda Dorada | 4 | 4/54 ≈ 7,41 % |
| Los Cofres del Inca | 2 | 2/54 ≈ 3,70 % |
| La Ruta del Tesoro | 2 | 2/54 ≈ 3,70 % |
| El Gran Tesoro | 1 | 1/54 ≈ 1,85 % |

Cada casilla tiene igual probabilidad de selección. La distribución es la de la rueda principal solamente: el resultado de los minijuegos es externo y esta aplicación no determina ni certifica su probabilidad.

## Reglas de prueba

Cada ficha representa S/ 0,50. Los números pagan 1, 2, 5 o 10 veces la apuesta como pago **total**, incluida la devolución de dicha apuesta. Cada participante puede colocar hasta cinco fichas en cada opción, salvo El Gran Tesoro, que admite una sola. Hay límites técnicos de participantes, apuestas, historial y almacenamiento.

Cuando la rueda se detiene en uno de los tres minijuegos, el organizador lo resuelve presencialmente e introduce el mismo multiplicador entero positivo para todos los ganadores de esa opción. Hasta entonces, la ronda permanece pendiente y no permite confirmar entregas ni iniciar otra ronda. El pago de cada persona es su apuesta en la opción ganadora por el multiplicador. Registrar un multiplicador no acredita cómo se obtuvo ni permite corregirlo tras confirmarlo.

Si sale El Gran Tesoro, cada participante que apostó a esa opción tiene derecho a un premio, sin devolución de la apuesta. Al confirmar la entrega de prueba, el organizador registra para cada ganador uno de los cuatro tipos: celular, cheque, US$10 o US$20. El programa no sortea ni asigna el tipo, no comprueba existencias ni garantiza que los premios estén disponibles.

La vista previa de exposición muestra el total apostado a cada minijuego, pero su pago no se conoce hasta registrar el multiplicador. Pueden necesitarse tantos premios como ganadores; la obligación total depende de la cantidad de participantes.

## Datos y recuperación

El resultado principal se guarda en IndexedDB antes de la animación. El multiplicador, las confirmaciones simuladas y el premio registrado por ganador también se guardan localmente y se incluyen en el respaldo JSON de esta versión. La restauración solo funciona en un perfil sin datos de esta modalidad. El respaldo contiene nombres y no está cifrado.

Esta versión usa una base local y un formato de respaldo separados del prototipo anterior porque cambiaron las categorías y su significado. No se migran ni reinterpretan automáticamente los datos antiguos. El historial de la versión anterior permanece en su base local, pero no se muestra en esta versión; no borres los datos del navegador si necesitas conservarlo.

Los datos pueden perderse si se eliminan los del navegador. No están autenticados ni sincronizados con Android u otros dispositivos. Las confirmaciones son simuladas, no son comprobantes de pago ni garantizan la integridad del resultado.

## Multiplicador adicional

El giro dura 30 segundos y el acercamiento comienza durante los últimos diez. Opcionalmente se activa un multiplicador adicional: selecciona uniformemente un número entre 1, 2, 5 y 10 y un factor entero entre 1 y 5. Si la rueda termina en ese número, el pago total normal se multiplica por el factor. El multiplicador se puede activar antes o durante el giro; no afecta a las opciones especiales. Se genera y guarda con el resultado de la ronda, y se muestra cuando se activa. El cálculo es local y de prueba; no constituye una selección auditada.

## Saldos locales de fichas

Cada participante tiene un identificador y un saldo local en fichas enteras. Una ficha equivale a S/ 0,50. El organizador crea el registro con su saldo inicial y puede agregar fichas. Al inscribirlo en una ronda, la selección y el descuento se guardan en una misma transacción; el sistema rechaza las selecciones que superan el saldo. Si se retira una inscripción antes del giro, se devuelven esas fichas.

El resultado numérico se acredita una sola vez al terminar la animación. El minijuego presencial se acredita al ingresar el multiplicador manual. Si se interrumpe el navegador antes de acreditar, la pantalla muestra una acción para completar la acreditación. El premio de El Gran Tesoro se registra por separado y no suma ni devuelve fichas. Al finalizar, la lista de saldos muestra las fichas restantes y su equivalente referencial en soles. Los cobros y pagos son externos: la página no verifica transferencias ni efectúa pagos.

El saldo y las rondas se guardan en una base local nueva y en un respaldo JSON de versión 3, sin cifrar. Los registros anteriores permanecen en la base anterior; no se convierten en saldos, pues no contienen datos suficientes para reconstruirlos. El botón «Descargar registros anteriores» permite conservarlos desde el mismo navegador antes de borrar datos. El archivo anterior no se restaura en el formato nuevo.

La base local puede ser modificada o eliminada desde el navegador. No hay autenticación ni bitácora financiera verificable, ni sincronización entre dispositivos. El historial y los saldos de prueba no constituyen comprobantes ni son aptos para conciliar operaciones reales.

## Recuperación de un giro

Mientras un giro de 30 segundos está en marcha, otras pestañas no muestran el resultado ni acreditan fichas. Al terminar la animación, la página confirma el fin del giro y acredita el saldo. Si la página se cierra durante el giro, al cumplirse el plazo aparece la opción de recuperar el giro interrumpido; después se puede acreditar el resultado. Esta espera usa el reloj local y no protege frente a manipulación o diferencias de reloj.
