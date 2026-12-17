# Diseño de progresión, profesiones y aldeanos

Decisiones de diseño acordadas el 14-12-2026. Completan la especificación maestra (secciones 4–10 y 16) y mandan sobre ella donde la concretan. Cada bloque indica su orden de implementación.

## Orden de implementación

1. Atributos: fórmulas nuevas, curva de rendimiento, críticos, resistencia mágica, Carisma en el comercio y descripciones en el libro.
2. XP general: fuentes nuevas y curva de niveles más dura.
3. Roles y rutina de los aldeanos.
4. Profesiones del jugador.
5. Maná y estamina con barras en el HUD.
6. Habilidades: misiones de clase (versión mínima del sistema de misiones), maestros y tablero del gremio, ejecución de habilidades y menú del personaje.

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
| Gremio | maestro del gremio | Comercio | 16 de papel |
| Cuartel | guardia | Caza | 8 de cuero |
| Almacén (mientras no haya leñador) | guarda del almacén | Tala | 16 troncos |

Las entregas se definen en `professions.json`.

XP de cada profesión: minería 10 por mineral natural con pico; tala 10 por tronco natural con hacha; agricultura 3 por cultivo maduro; herrería 10 por herramienta, arma o armadura de metal fabricada; sastrería 5 por armadura de cuero, alfombra, cama o estandarte; cocina 2 por comida del horno y 3 por comida fabricada; comercio 5 por compra o venta dentro del límite diario; caza 5 por animal salvaje adulto.

### Ventajas de los oficios

Cada oficio da ventajas que crecen con su rango (100 XP por rango) y llegan al máximo en el rango 20; sin el oficio aprendido no hay ventajas.

| Oficio | Ventaja al rango 20 |
|---|---|
| Minería | +40 % de velocidad con pico; 20 % de copia de cada botín de mineral natural. |
| Tala | +40 % de velocidad con hacha; 20 % de copia de los troncos naturales. |
| Agricultura | 25 % de copia de cada botín de un cultivo maduro. |
| Caza | 20 % de copia de cada botín de un animal salvaje adulto. |
| Herrería | +30 % de durabilidad en herramientas, armas y armaduras de metal fabricadas. |
| Sastrería | +30 % de durabilidad en armaduras de cuero; 20 % de una alfombra, cama o estandarte de más. |
| Cocina | 20 % de una ración de más por cada comida. |
| Comercio | Hasta un 10 % mejor precio, sumado al de Carisma. |

La XP general de una actividad de un oficio aprendido (minerales, cultivos, compras y ventas) se multiplica por 2 (`profession_multiplier` en `xp_sources.json`). Las actividades de tala, herrería, sastrería, cocina y caza no dan XP general, solo la de su oficio.

Pendiente: recetas propias y habilidades de oficio.

## 5. Maná y estamina

- Se guardan como valores actuales en el jugador y se regeneran una vez por segundo: el maná 1 por segundo más 0,05 por punto (con curva) de Sabiduría, y la estamina 2 por segundo más 0,05 por punto de Resistencia y de Vitalidad.
- Se conservan al salir del mundo y se rellenan al reaparecer.
- **Solo las habilidades los gastan.** Las habilidades físicas usan estamina y las mágicas, maná. Correr y golpear no gastan nada.
- Barras en el HUD existente.

## 6. Habilidades y menú del personaje

### Cómo se desbloquean

- **No hay puntos de habilidad.** Las habilidades se desbloquean completando **misiones de clase**.
- **Solo las de tu clase.** Cada jugador ve y puede hacer únicamente las misiones de la clase que eligió al crear el personaje.
- Las misiones de clase las dan un **instructor de clase**, un NPC nuevo que está fijo en el edificio del gremio, o el **tablero del gremio**.
- Completar una misión de clase desbloquea una habilidad concreta. El requisito de cada habilidad es transparente: qué misión hay que completar y, si aplica, un nivel o un atributo mínimo.
- Esto exige una versión mínima del sistema de misiones (especificación, sección 22): aceptar, seguir el progreso, entregar y recibir la recompensa, con validación en el servidor.

### Catálogo por clase

- Cada clase tiene **10 habilidades activas y 10 pasivas**: 200 habilidades y sus misiones para las 10 clases, implementadas en cuatro tandas.
- **Primera tanda (implementada):** tres por clase, en cadena. La primera pide nivel 2, la segunda nivel 5 y haber aprendido la primera, y la tercera nivel 8 y la segunda. Están en `data/medievalrpg/skills/skills.json`, junto con su misión.

| Clase | Nivel 2 | Nivel 5 | Nivel 8 |
|---|---|---|---|
| Guerrero | Golpe potente (activa) | Torbellino (activa) | Curtido en batalla (pasiva, +4 de vida) |
| Caballero | Guardia férrea (pasiva, −10 % de daño) | Embate de escudo (activa) | Grito de ánimo (activa) |
| Arquero | Puntería firme (pasiva, +15 % de flechas) | Disparo perforante (activa) | Retirada (activa) |
| Explorador | Rastreo (pasiva, +5 % de velocidad) | Marca del cazador (activa) | Bálsamo natural (activa) |
| Asesino | Paso sombrío (activa) | Puñalada (activa) | Filo mortal (pasiva, +15 % de técnicas) |
| Mago | Rayo arcano (activa) | Nova de escarcha (activa) | Flujo de maná (pasiva, −15 % de coste) |
| Hechicero | Magia salvaje (pasiva, +20 % de hechizos) | Saeta de fuego (activa) | Estallido caótico (activa) |
| Paladín | Faro de luz (activa) | Castigo sagrado (activa) | Devoción (pasiva, +25 % de curación) |
| Clérigo | Oración sanadora (activa) | Santuario (activa) | Serenidad (pasiva, −15 % de recarga) |
| Druida | Abrazo de raíces (activa) | Látigo de espinas (activa) | Piel de corteza (pasiva, +3 de armadura) |

- **Segunda tanda (implementada):** tres más por clase, a los niveles 11, 14 y 17 (6 por clase).
- **Tercera tanda (implementada):** cuatro más por clase, dos activas y dos pasivas, a los niveles 20, 23, 26 y 29, cada una tras la anterior. Cada clase tiene ya 10 habilidades, 5 activas y 5 pasivas. Usan los mismos efectos que las anteriores; las pasivas nuevas de atributo son dureza de armadura, resistencia al empuje y altura de paso.

| Clase | Nivel 20 | Nivel 23 | Nivel 26 | Nivel 29 |
|---|---|---|---|---|
| Guerrero | Golpe desgarrador (debilidad) | Vigor del caudillo (+6 de vida) | Pisotón de guerra (área, lentitud) | Inquebrantable (−10 % de daño) |
| Caballero | Carga de lanza (embestida, fuerza) | Maestría de placas (+2 de dureza) | Golpe valeroso (gran empuje) | Firme (+0,4 de resistencia al empuje) |
| Arquero | Disparo potente | Tiro rápido (−10 % de recarga) | Tormenta de flechas (área) | Ojo certero (+15 % de flechas) |
| Explorador | Disparo inmovilizador (lentitud V) | Baqueano (sube bloques sin saltar) | Cacería salvaje (velocidad en grupo) | Superviviente (+20 % de curación) |
| Asesino | Bomba de humo (invisibilidad) | Letalidad (+10 % de técnicas) | Abanico de cuchillas (área, veneno) | Sombra veloz (+5 % de velocidad) |
| Mago | Andanada arcana | Tejedor de hechizos (−10 % de recarga) | Ventisca (área, lentitud) | Archimago (+10 % de hechizos) |
| Hechicero | Infierno (área, fuego) | Sifón de almas (−10 % de coste) | Maleficio (marchitamiento) | Sobrecarga (+10 % de hechizos) |
| Paladín | Consagración (área, +4 a no muertos) | Determinación del cruzado (+4 de vida) | Imposición de manos (gran curación propia) | Voto sagrado (−8 % de daño) |
| Clérigo | Himno divino (curación en grupo) | Luz interior (+4 de vida) | Bendición (fuerza en grupo) | Amparo fiel (−8 % de daño) |
| Druida | Enjambre (veneno) | Corazón de roble (+6 de vida) | Llamada de la tormenta (área, empuje) | Flor de vida (−10 % de coste) |

- **Cuarta tanda (implementada):** diez más por clase, cinco activas y cinco pasivas, de los niveles 31 a 49 cada dos niveles, alternando activa y pasiva. Con ellas cada clase completa sus 20 habilidades. Las misiones piden criaturas y objetos de final de juego (brutos de piglin, devastadores, invocadores, ghasts, ráfagas, guardianes, chatarra de netherita, tótems…) y algunas exploraciones de 700 a 1600 bloques. Ninguna activa cuesta más de 20 de maná o estamina, lo que tiene cualquier personaje. Las pasivas de atributo nuevas son velocidad de ataque y caída segura. Sumando todas las pasivas de una clase, lo máximo es un 30 % menos de daño recibido (caballero) y un 58 % más de daño de hechizos (hechicero).

- **Guerrero:** Furia hendiente (31: barrido) · Pellejo de hierro (33: +3 de armadura) · Verdugo (35: golpe) · Veterano marcado (37: −8 % de daño) · Berserker (39: mejora, fuerza) · Implacable (41: +12 % de técnicas) · Golpe sísmico (43: área, lentitud) · Agarre de titán (45: +10 % de velocidad de ataque) · Grito de guerra (47: mejora, fuerza en grupo) · Coloso (49: +8 de vida).
- **Caballero:** Muro de escudos (31: mejora, resistencia en grupo) · Placas pesadas (33: +3 de armadura) · Salto heroico (35: embestida, resistencia) · Baluarte (37: −10 % de daño) · Golpe aplastante (39: golpe, lentitud) · Postura enraizada (41: +0,3 de resistencia al empuje) · Desafío (43: área, debilidad) · Vigilancia (45: +6 de vida) · Guardajuramentos (47: mejora, absorción en grupo) · Bastión de hierro (49: +3 de dureza).
- **Arquero:** Disparo múltiple (31: área) · Vista aguda (33: +10 % de flechas) · Flecha explosiva (35: a distancia, fuego) · Zancada veloz (37: +5 % de velocidad) · Disparo incapacitante (39: a distancia, debilidad) · Encoque veloz (41: −8 % de recarga) · Diluvio de flechas (43: área, lentitud) · Pulso firme (45: −10 % de coste) · Voltereta evasiva (47: salto atrás, velocidad) · Concentración del tirador (49: +10 % de técnicas).
- **Explorador:** Disparo de espinas (31: a distancia, veneno) · Pionero (33: +5 % de velocidad) · Camuflaje (35: mejora, invisibilidad) · Herbolario (37: +10 % de curación) · Ataque de halcón (39: a distancia, brillo) · Caminante curtido (41: +4 de vida) · Lazo enredador (43: área, lentitud) · Reflejos salvajes (45: −7 % de daño) · Segundo aliento (47: curación) · Paso seguro (49: +4 bloques de caída segura).
- **Asesino:** Garrote (31: golpe, lentitud) · Puntos vitales (33: +10 % de técnicas) · Esfumarse (35: salto atrás, invisibilidad) · Escurridizo (37: −8 % de daño) · Veneno mortal (39: golpe, veneno) · Ágil (41: +5 % de velocidad) · Danza de cuchillas (43: barrido) · Sangre fría (45: −10 % de coste) · Asesinar (47: golpe) · Velo de sombras (49: −8 % de recarga).
- **Mago:** Proyectiles arcanos (31: hechizo a distancia) · Sintonía de maná (33: −8 % de coste) · Lanza de hielo (35: hechizo a distancia, lentitud) · Erudito arcano (37: +12 % de hechizos) · Traslación (39: embestida) · Escudo de maná (41: −8 % de daño) · Meteoro (43: área, fuego) · Mente veloz (45: −8 % de recarga) · Celeridad (47: mejora, velocidad en grupo) · Gran mago (49: +10 % de hechizos).
- **Hechicero:** Ola de llamas (31: área, fuego) · Piromancia (33: +8 % de hechizos) · Descarga sombría (35: hechizo a distancia, marchitamiento) · Pacto oscuro (37: +4 de vida) · Relámpago en cadena (39: área) · Cosecha de almas (41: −8 % de coste) · Maldición de fragilidad (43: hechizo a distancia, debilidad) · Magia inestable (45: +10 % de hechizos) · Paso infernal (47: embestida, resistencia al fuego) · Foco sobrenatural (49: −8 % de recarga).
- **Paladín:** Juicio (31: golpe, +6 a no muertos) · Aura de devoción (33: +2 de armadura) · Luz sagrada (35: curación en grupo) · Juramento de piedad (37: +10 % de curación) · Martillo de la ira (39: hechizo a distancia, +6 a no muertos) · Fervor (41: +10 % de técnicas) · Cólera vengadora (43: mejora, fuerza) · Armadura bendita (45: +2 de dureza) · Suelo santificado (47: área, +6 a no muertos) · Bastión divino (49: −8 % de daño).
- **Clérigo:** Renovación (31: mejora, regeneración en grupo) · Corazón piadoso (33: +10 % de curación) · Castigo (35: hechizo a distancia, +6 a no muertos) · Paz interior (37: −8 % de recarga) · Curación mayor (39: curación) · Guarda de la fe (41: −8 % de daño) · Nova sagrada (43: área, +5 a no muertos) · Claridad (45: −8 % de coste) · Ángel guardián (47: mejora, absorción en grupo) · Santidad (49: +6 de vida).
- **Druida:** Cólera de la naturaleza (31: hechizo a distancia, lentitud) · Corteza férrea (33: +3 de armadura) · Rebrote (35: curación en grupo) · Don de la naturaleza (37: +10 % de curación) · Huracán (39: área) · Crecimiento salvaje (41: +4 de vida) · Enjambre de abejas (43: hechizo a distancia, veneno) · Guarda de tierra (45: −8 % de daño) · Salto salvaje (47: embestida, velocidad) · Archidruida (49: +12 % de hechizos).

### Misiones de clase

- Tres tipos de objetivo: **abatir** criaturas (un tipo, una etiqueta como los no muertos, o cualquier monstruo), **entregar** objetos y **explorar** un lugar. Al entregar una misión de entrega se quitan los objetos, que deben ser normales: sin encantar ni dañados.
- El lugar que explorar se elige al aceptar la misión: un punto al azar a la distancia que fije la misión, medida desde donde está el jugador. Cuenta como explorado al llegar a 12 bloques en horizontal. Se marca como destino en el mapa de Xaero mientras no se alcance.
- Se pueden llevar **tres misiones de clase** a la vez y abandonarlas en cualquier momento. Abandonar una pierde su progreso.
- Aceptar y entregar exigen estar a 8 bloques o menos del instructor o del tablero desde el que se abrió la pantalla. Abandonar se puede en cualquier parte.
- La recompensa es la habilidad, XP y monedas. Una habilidad activa nueva se coloca sola en la primera tecla libre.
- El **instructor de clase** es un puesto fijo del gremio, como el maestro: tiene sucesor si muere. Las aldeas anteriores a este bloque reciben uno junto al puesto del maestro del gremio, una sola vez. El **tablero del gremio** mide 3 bloques de ancho y 2 de alto para que se vea desde la calle y se coloca junto a la puerta del gremio solo en las aldeas nuevas. Los tableros de un bloque de versiones anteriores crecen a 3×2 si tienen sitio.

### Fórmulas

- Daño o curación = base + cantidad por punto × puntos efectivos del atributo de la habilidad, con la misma curva que los demás atributos. Algunas técnicas suman un porcentaje del daño del arma. Las bonificaciones pasivas se aplican después, sumadas entre sí y con un máximo del 90 %.
- Los hechizos (Inteligencia o Sabiduría) hacen daño mágico y las técnicas (Fuerza o Destreza) daño físico.
- Las habilidades de área solo dañan a monstruos y a criaturas que estén atacando al jugador. Las de un objetivo pueden golpear a cualquier criatura salvo al propio jugador, sus mascotas y los jugadores a los que no pueda atacar.

### Ejecución

- **Activas:** solo se llevan **3 habilidades equipadas**, una por tecla: **Z, X y C**. Se eligen en el menú del personaje arrastrando una habilidad desbloqueada a una de las tres casillas, rotuladas Z, X y C. Una casilla sin habilidad se ve como un cuadro vacío. Las teclas se pueden reasignar. En vanilla, X y C cargan y guardan barras en creativo; el mod usa el contexto de conflicto de teclas de NeoForge para no chocar con ellas.
- **Pasivas:** una vez desbloqueadas, se pueden activar o desactivar a voluntad desde el menú del personaje.
- Las habilidades activas gastan estamina (físicas) o maná (mágicas) y tienen tiempo de recarga, todo validado en el servidor.
- El daño de los hechizos escala con Inteligencia y el de las técnicas con Fuerza o Destreza, siempre con números fijos.

### Menú del personaje

Un menú muy cuidado, con el estilo de madera y pergamino del mod, que reúne en un solo sitio:

- **Resumen del personaje:** nombre, raza, clase, nivel y XP, y una descripción general.
- **Atributos y estadísticas:** lo que hoy muestra el libro del personaje, con sus descripciones.
- **Habilidades:**
  - las desbloqueadas, que se arrastran a las casillas Z, X y C para equiparlas;
  - las que faltan por desbloquear, con su requisito (qué misión y dónde se consigue);
  - de cada una: qué hace, si es activa o pasiva, su coste de estamina o maná, su tiempo de recarga y su daño o efectos, calculados con las estadísticas actuales del personaje.
- Antes de implementarlo se harán maquetas para elegir el diseño, como se hizo con el estilo de las pantallas.

## Mapa (Xaero)

Xaero's Minimap y Xaero's World Map son obligatorios en el cliente. Los edificios de la aldea se marcan solos, solo en el mapa grande. Las misiones que manden a un lugar concreto marcarán su destino en el mapa mientras estén activas (bloque 6), con el tipo «destino» de Xaero.
