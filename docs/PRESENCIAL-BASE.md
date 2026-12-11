# Base de modalidad presencial — no operativa

Esta es una base de dominio para revisar reglas, no una función habilitada ni una caja de apuestas. El modelo de dominio no acepta dinero ni liquida apuestas. No se debe usar para operar con dinero. El producto actual sigue siendo un organizador de eventos gratuitos.

## Distribución propuesta de 54 casillas iguales

| Resultado | Casillas | Probabilidad |
| --- | ---: | ---: |
| 1 | 21 | 21/54 ≈ 38,89 % |
| 2 | 13 | 13/54 ≈ 24,07 % |
| 5 | 7 | 7/54 ≈ 12,96 % |
| 10 | 4 | 4/54 ≈ 7,41 % |
| US$10 | 4 | 4/54 ≈ 7,41 % |
| US$20 | 2 | 2/54 ≈ 3,70 % |
| Celular | 2 | 2/54 ≈ 3,70 % |
| Cheque | 1 | 1/54 ≈ 1,85 % |

El reparto numérico y la frecuencia 4/2/2/1 de especiales siguen la referencia de 54 secciones de Crazy Time; la asignación de las frecuencias a los premios de Ruletea es una propuesta, no una regla de ese juego. Las casillas repetidas son casillas distintas y cada una tiene la misma probabilidad.

## Reglas del usuario en revisión

La vista previa aritmética interpreta 1 como devolución del importe, 2 como pago total de 2 veces el importe, 5 como 5 veces y 10 como 10 veces. Usa centavos enteros y comprueba límites; no usa números decimales para dinero. Cuando sale un especial, la vista previa indica un premio por participante que eligió esa opción y no devuelve la apuesta.

Antes de cualquier uso real faltan, entre otros, pruebas completas de las reglas de especiales y múltiples ganadores, inventario y valor de premios, condiciones de cierre y anulación, registro durable y recuperación, pruebas de concurrencia y auditoría independiente. También corresponde verificar la normativa y autorizaciones aplicables a la operación concreta; no se supone que la normativa de plataformas a distancia se aplique automáticamente a un evento presencial.

Referencia de distribución: [reglamento de Pennsylvania, secciones de Crazy Time](https://www.pacodeandbulletin.gov/secure/pacode/data/058/chapter690/058_0690.pdf). Referencia peruana para juegos a distancia: [MINCETUR, Ley 31557 y reglamento](https://apuestasdeportivas.mincetur.gob.pe/).

## Prototipo de rondas en memoria

El modelo permite ensayar apertura, registro de apuestas identificadas por participante, cierre y vista previa por casilla; ya no admite añadir apuestas después del cierre. Distingue personas con el mismo nombre mediante identificadores y agrupa sus opciones antes de calcular la vista previa. La selección debe proceder de un componente externo; el modelo no determina el resultado. Los estados y apuestas creados por el modelo se congelan para evitar cambios accidentales a través de sus referencias.

Estas restricciones no son controles de seguridad: el código ejecutado por el navegador puede manipularse, los datos no son durables ni autenticados, y no existe caja, autorización, trazabilidad, recuperación o garantía contra duplicados entre procesos. Los especiales no generan un pago monetario automático; se muestra una entrega por participante ganador. Este modelo no garantiza seguridad, persistencia ni integridad fuera del proceso y no debe emplearse para aceptar o liquidar dinero real.

## Registro local de prueba

La página de prueba registra participantes con una o varias opciones en fichas enteras de S/ 0,50; permite duplicar una selección, retirarla antes del giro y consultar la rueda de 54 casillas. Al cerrar y girar, el resultado se selecciona y se guarda en una transacción IndexedDB antes de la animación, para que al recargar se recupere la misma casilla. Se bloquean cambios y segundas selecciones para esa ronda. El historial guarda hasta 100 rondas; puede descargarse un respaldo JSON de la ronda actual y del historial con nombres y selecciones. La restauración valida el archivo y solo se permite en un navegador sin datos de esta modalidad; no sobrescribe registros existentes.

Por decisión del organizador, los premios especiales se muestran como un premio por cada participante que haya elegido esa opción y no devuelven las fichas. Las selecciones numéricas pagan el importe apostado multiplicado por 1, 2, 5 o 10 como pago total, según la regla propia solicitada. En Crazy Time la forma de expresar el pago puede incluir por separado la devolución de la apuesta; no confundir ambas reglas.

La versión es exclusivamente de prueba: los datos dependen del navegador y pueden perderse al borrar sus datos o por una falla; no hay autenticación, cifrado, bitácora inviolable ni auditoría independiente; el respaldo exportado no garantiza conservación ni integridad frente a manipulación. Los resultados y registros de un navegador no se comparten con la app Android ni con otros dispositivos. El modo de prueba no procesa pagos y no es apto para aceptar o liquidar dinero real. No incluye los minijuegos de Crazy Time.


Las confirmaciones de cobro y entrega son simuladas y se guardan localmente por participante. El giro exige confirmar todos los cobros; la siguiente ronda exige confirmar todas las entregas ganadoras. Una entrada con cobro confirmado no se puede retirar. No son comprobantes ni prueban transacciones reales.
