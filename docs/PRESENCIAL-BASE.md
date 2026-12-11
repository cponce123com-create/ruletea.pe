# Base de modalidad presencial — no operativa

Esta es una base de dominio para revisar reglas, no una función habilitada ni una caja de apuestas. No registra personas ni movimientos, no guarda saldos, no acepta dinero y no liquida apuestas. No se debe usar para operar con dinero. El producto actual sigue siendo un organizador de eventos gratuitos.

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

La vista previa aritmética interpreta 1 como devolución del importe, 2 como pago total de 2 veces el importe, 5 como 5 veces y 10 como 10 veces. Usa centavos enteros y comprueba límites; no usa números decimales para dinero. Cuando sale un especial, la vista previa queda **pendiente de regla**, sin inventar devolución ni monto. La regla de qué sucede con la apuesta y el premio especial queda pendiente de decisión.

Antes de cualquier uso real faltan, entre otros, reglas completas de especiales y múltiples ganadores, inventario y valor de premios, condiciones de cierre y anulación, registro durable y recuperación, pruebas de concurrencia y auditoría independiente. También corresponde verificar la normativa y autorizaciones aplicables a la operación concreta; no se supone que la normativa de plataformas a distancia se aplique automáticamente a un evento presencial.

Referencia de distribución: [reglamento de Pennsylvania, secciones de Crazy Time](https://www.pacodeandbulletin.gov/secure/pacode/data/058/chapter690/058_0690.pdf). Referencia peruana para juegos a distancia: [MINCETUR, Ley 31557 y reglamento](https://apuestasdeportivas.mincetur.gob.pe/).

## Prototipo de rondas en memoria

El modelo permite ensayar apertura, registro de apuestas identificadas por participante, cierre y vista previa por casilla; ya no admite añadir apuestas después del cierre. Distingue personas con el mismo nombre mediante identificadores y agrupa sus opciones antes de calcular la vista previa. La selección debe proceder de un componente externo; el modelo no determina el resultado. Los estados y apuestas creados por el modelo se congelan para evitar cambios accidentales a través de sus referencias.

Estas restricciones no son controles de seguridad: el código ejecutado por el navegador puede manipularse, los datos no son durables ni autenticados, y no existe caja, autorización, trazabilidad, recuperación o garantía contra duplicados entre procesos. No se han definido la adjudicación ni el pago de especiales. El módulo no está conectado a la interfaz o al servicio y no debe emplearse para aceptar o liquidar dinero real.
