# Diseño de progresión, profesiones y aldeanos

Decisiones de diseño acordadas el 14-12-2026. Completan la especificación maestra (secciones 4–10 y 16) y mandan sobre ella donde la concretan. Cada bloque indica su orden de implementación.

## Orden de implementación

1. Atributos: fórmulas nuevas, curva de rendimiento, críticos, resistencia mágica, Carisma en el comercio y descripciones en el libro.
2. XP general: fuentes nuevas y curva de niveles más dura.
3. Roles y rutina de los aldeanos.
4. Profesiones del jugador.
5. Maná y estamina con barras en el HUD.
6. Árbol de habilidades.

## 1. Atributos

### Principios

- **Siempre números fijos.** Ningún atributo multiplica el daño del arma ni otra estadística en porcentaje, porque romperían el equilibrio. Única excepción: Carisma, porque un descuento fijo en monedas regalaría los objetos baratos.
- **Sin topes fijos.** Invertir mucho en un atributo siempre se nota. Los valores que romperían el juego al llegar al 100 % (reducciones de daño, descuentos) usan una curva que siempre sube pero nunca alcanza el 100 %.
- **Las penalizaciones de raza se mantienen.** El multiplicador de raza y clase se aplica a la base 10 más los puntos invertidos y después se resta la base: un enano con agilidad 0,8× empieza con −2 de agilidad efectiva. Así se nota desde el inicio en qué es malo cada personaje.
- **El nivel no sube estadísticas.** Solo cuentan los puntos invertidos (especificación, sección 6).

### Coste y rendimiento de los puntos

- Cada punto de atributo cuesta siempre 1 punto (opción A). Cada nivel da 5 puntos.
- El valor de cada punto es decreciente: el 100 % hasta el punto 10, después `1 / (1 + (p − 10) / 40)`, con un suelo del 25 % a partir de unos 130 puntos.
- Valor acumulado en unidades del valor inicial `s`: 10 pts → 10 s · 50 pts → 37,7 s · 250 pts → 95,5 s · 1 000 pts → 283 s.
- La pendiente (40), el umbral (10) y el suelo (25 %) son constantes en `DerivedAttributes`. Pasarlos a la configuración exige sincronizarlos con el cliente, que calcula la vista previa del libro.
- Los puntos que se pasan a la curva son los efectivos, ya multiplicados por raza y clase. Con valores negativos, por debajo de la base, la penalización es lineal.

### Efectos por atributo

`s` es el valor de cada uno de los 10 primeros puntos.

| Atributo | Efecto | s | 10 pts | 50 pts | 250 pts |
|---|---|---|---|---|---|
| Fuerza | daño cuerpo a cuerpo | 0,1 | +1 | +3,8 | +9,6 |
| | empuje | 0,02 | +0,2 | +0,75 | +1,9 |
| Vitalidad | vida máxima | 0,2 | +2 (1 ♥) | +7,5 | +19 |
| | regeneración natural de vida | 2 % | +20 % | +75 % | +191 % |
| Resistencia | armadura | 0,075 | +0,75 | +2,8 | +7,2 |
| | resistencia al empuje | curva | | | |
| | estamina máxima (base 20) | 1 | +10 | +38 | +96 |
| Destreza | daño de flechas | 0,05 | +0,5 | +1,9 | +4,8 |
| | probabilidad de crítico (base 5 %) | 0,5 % | +5 % | +19 % | +48 % |
| | daño extra al hacer crítico (base 1) | 0,05 | +0,5 | +1,9 | +4,8 |
| Agilidad | velocidad de movimiento | 0,002 (2 % de la base) | +2 % | +7,5 % | +19 % |
| | velocidad de ataque | 0,02 | +0,2 | +0,75 | +1,9 |
| | bloques de caída sin daño | 0,1 | +1 | +3,8 | +9,6 |
| Inteligencia | maná máximo (base 20) | 2 | +20 | +75 | +191 |
| | daño mágico | 0,1 | +1 | +3,8 | +9,6 |
| Sabiduría | daño mágico ignorado por golpe | 0,1 | −1 | −3,8 | −9,6 |
| | regeneración de maná por segundo (base 1) | 0,05 | +0,5 | +1,9 | +4,8 |
| Carisma | descuento al comprar y extra al vender | curva | 10 % | 24 % | 35 % |
| Suerte | suerte de Minecraft (pesca, cofres) | 0,1 | +1 | +3,8 | +9,6 |
| | probabilidad de crítico | 0,1 % | +1 % | +3,8 % | +9,6 % |

Reglas adicionales:

- **Crítico por encima del 100 %:** el exceso se convierte en daño crítico extra. El crítico RPG se aplica a golpes cuerpo a cuerpo y flechas del jugador.
- **Resistencia al empuje:** `r / (r + 100)` con `r` el valor acumulado en unidades `s = 1`.
- **Carisma:** `50 % × r / (r + 40)`. Vender a un aldeano nunca paga más de lo que cuesta comprarle ese mismo objeto, para impedir comprar y revender con ganancia infinita.
- **Armadura:** Minecraft limita la armadura total a 30. El exceso por encima de ese límite se convierte en reducción fija de daño por golpe.
- **Daño mágico ignorado (Sabiduría):** afecta al daño de tipo mágico (pociones, brujas, evocadores, aliento de dragón, marchitamiento). Un golpe siempre hace al menos 0,5 de daño.
- **Valores sin uso todavía:** maná, estamina y daño mágico no tienen efecto hasta los bloques 5 y 6. El libro los muestra como «sin uso todavía».
- **Descripciones:** cada atributo y estadística tiene una descripción emergente en el libro del personaje.

## 2. XP general

### Curva de niveles

XP para pasar del nivel `L` al `L + 1`: `first_level_xp + extra_xp_per_level × L + quadratic_xp_per_level × L²`, con el término cuadrático 1 por defecto.

| Nivel | XP para subir | Zombis equivalentes |
|---|---|---|
| 1 → 2 | 126 | 13 |
| 10 → 11 | 450 | 45 |
| 25 → 26 | 1 350 | 135 |
| 49 → 50 | 3 726 | 373 |
| Total hasta el 50 | 76 050 | ~7 600 |

Los puntos por nivel siguen siendo 5.

### Fuentes

Todas las cantidades se definen en un JSON. Los minerales de otros mods reciben un valor por defecto.

| Fuente | XP |
|---|---|
| Monstruo de aparición natural | la mitad de su vida máxima (zombi 10, enderman 20, Wither 150). Cuenta tanto cuerpo a cuerpo como con flechas |
| Mineral | carbón, cobre y cuarzo 1 · redstone 2 · hierro 3 · lapislázuli 4 · oro 5 · diamante 15 · esmeralda 20 · restos ancestrales 30 |
| Cultivo maduro cosechado | 1 |
| Pesca | 2 por captura, más si es un tesoro |
| Compra o venta a un aldeano | poca, con límite diario |
| Misiones (cuando existan) | fuente principal |

Se mantiene la protección contra colocar y romper el mismo bloque. Las acciones de profesión dan también la XP de esa profesión, independiente de la general.

## 3. Aldeanos: roles y rutina

### Roles

- **Se acaba la búsqueda de trabajo vanilla** para todos los aldeanos de las aldeas del mod. Ningún residente toma un bloque de trabajo por su cuenta.
- **Todos nacen con un rol.** Los trabajadores de los edificios de servicio tienen su oficio. Los vecinos de las casas tienen el rol «vecino»: viven en su casa, crían familia y no cogen bloques de trabajo.
- **Los hijos heredan el oficio de un padre** como aprendices (opción a). Cuando su padre o madre falta, el aprendiz adulto ocupa el puesto.
- **Vacantes:** un vecino adulto solo cambia de rol cuando un puesto de la aldea queda libre y no hay aprendiz para él.
- **Familias de trabajadores:** un trabajador puede casarse con un vecino. Los hijos viven en la casa del vecino y son aprendices del oficio del trabajador.
- **Arreglo:** el ayuntamiento y el almacén tienen trabajador, pero sin oficio vanilla, y por eso pueden apropiarse de bloques de trabajo ajenos. Deben quedar con un rol fijo.

### Rutina

- **Más tiempo en casa.** Los vecinos pasan la mayor parte del día en su casa y alrededor de ella. No deambulan por la aldea todo el rato.
- **Relaciones dentro de la familia.** Los aldeanos rara vez se juntan con gente fuera de su familia. Las reuniones vanilla y los cotilleos con desconocidos son poco frecuentes.
- **Recados.** Para que la aldea se sienta viva, en cada momento del día algunos vecinos salen a hacer recados a los comercios (mercado, herrería, posada) y vuelven a casa.
- Los trabajadores de los edificios de servicio siguen en la parcela de su edificio, como ahora.

## 4. Profesiones del jugador

- **Como máximo 2 profesiones** a la vez.
- **Se aprenden con el maestro** de la aldea que tiene ese oficio. Aprender no cuesta monedas, pero hay que entregarle materiales.
- **Dejar una profesión** es gratis, y su XP se guarda: si se vuelve a aprender, se recupera.
- Sin la profesión no se prohíbe ninguna acción, pero no se gana su XP ni sus ventajas.

| Edificio | Maestro | Profesión | Entrega por defecto |
|---|---|---|---|
| Herrería | herrero | Herrería | 8 lingotes de hierro |
| Herrería | herrero | Minería | 16 de carbón |
| Granja | granjero | Agricultura | 16 de trigo |
| Mercado | sastre | Sastrería | 8 de lana |
| Posada | tabernero | Cocina | 8 de pescado o carne |
| Gremio | maestro del gremio | Comercio | 1 esmeralda |
| Cuartel | guardia | Caza | 8 de cuero |
| Leñador (edificio pendiente) | — | Tala | — |

Las entregas se definen en un JSON.

## 5. Maná y estamina

- Se guardan como valores actuales en el jugador y se regeneran: el maná con Sabiduría, la estamina con Resistencia y Vitalidad.
- **Solo las habilidades los gastan.** Las habilidades físicas usan estamina y las mágicas, maná. Correr y golpear no gastan nada.
- Barras en el HUD existente.

## 6. Árbol de habilidades

Pendiente de diseñar. Restricciones ya acordadas: las habilidades activas gastan estamina o maná, el daño de los hechizos escala con Inteligencia y el de las técnicas con Fuerza o Destreza, siempre con números fijos.
