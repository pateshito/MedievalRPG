# Medieval RPG

## Mods obligatorios

Sin ellos el juego no arranca. Van en el cliente y en el servidor, en sus versiones para NeoForge 1.21.1.

| Mod | Versión | Para qué |
|---|---|---|
| [Curios API](https://modrinth.com/mod/curios) | 9.6.1 o posterior | Las ranuras de los accesorios, la bolsa y la capa |
| [Towns and Towers](https://modrinth.com/mod/towns-and-towers) | 1.13.4 o posterior; probado con 1.13.11 | Los edificios de las aldeas humanas |
| [Cristel Lib](https://modrinth.com/mod/cristel-lib) | 3.1.7 o posterior | Lo exige Towns and Towers |

## Mods opcionales recomendados

El juego funciona sin ellos, pero mejora si los pones.

| Mod | Versión | Dónde | Qué añade |
|---|---|---|---|
| [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) | 26.6.0 o posterior | Cliente | Marca encargos, misiones y el siguiente paso de la historia en el minimapa |
| [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) | 1.47.0 o posterior | Cliente | Junto con el minimapa, marca los edificios de las aldeas en el mapa del mundo |
| [CTOV (ChoiceTheorem's Overhauled Village)](https://modrinth.com/mod/ct-overhaul-village) | Probado con [3.6.3](https://modrinth.com/mod/ct-overhaul-village/version/ztzRUnQ7) | Servidor, o cliente si juegas solo | Sus farolas, pozos y jardines en las aldeas humanas, en lugar de los del mod. Necesita [Lithostitched](https://modrinth.com/mod/lithostitched) |
| [Better Combat](https://modrinth.com/mod/better-combat) | 2.4.0 o posterior | Cliente y servidor | Cada arma golpea en su propio arco, con varios golpes seguidos, y el danzante lunar alterna las dos manos. Necesita [Cloth Config](https://modrinth.com/mod/cloth-config) y [playerAnimator](https://modrinth.com/mod/playeranimator) |
| [JEI (Just Enough Items)](https://modrinth.com/mod/jei) | Probado con 19.76.1.484 | Cliente y servidor | Consultar las recetas dentro del juego, también las de la mesa de armero. Necesita [MezzConfig](https://modrinth.com/mod/mezzconfig) |

- **Sin Xaero,** el diario, el tablero de misiones y la historia dicen a cuántos bloques y hacia dónde está cada destino. Si lo instalas, tiene que ser la versión indicada o una posterior: con una más antigua el juego no arranca.
- **Sin Better Combat,** las armas usan los golpes del mod: el mandoble, la alabarda y la guadaña también alcanzan a varios enemigos, y la segunda mano del danzante lunar sigue a cada golpe de la primera.
- **Sin CTOV,** el mod construye sus propias farolas, pozos y jardines.

Ninguno de estos mods viene dentro del JAR: cada jugador los descarga de su página.

## Sobre el mod

Mod RPG medieval para Minecraft Java Edition. Los fundamentos están probados y la progresión RPG inicial está implementada.

## Requisitos

- JDK 21 de 64 bits.
- Minecraft Java Edition 1.21.1 y NeoForge 21.1.268. El wrapper usa Gradle 8.8.
- Para ejecutar las tareas de desarrollo, Gradle necesita acceso a sus dependencias y a los sockets locales. El cliente necesita una sesión gráfica.

## Desarrollo e instalación

```sh
./gradlew build
./gradlew foundationChecks
./gradlew runClient
./gradlew runServer
```

En Windows, usa `gradlew.bat`. Para arrancar el servidor de desarrollo por primera vez, revisa la EULA de Minecraft y, si la aceptas, establece `eula=true` en `run/eula.txt`. Tras una compilación con Gradle, el JAR se genera en `build/libs/`. Copia el JAR a la carpeta `mods/` del cliente y del servidor NeoForge. Usa la misma versión en ambos extremos.

`./gradlew runClient` abre el juego con todos los mods obligatorios y recomendados de las listas de arriba: Gradle los descarga la primera vez, sin copiar nada a mano. Curios, los mapas de Xaero, Better Combat (con Cloth Config y playerAnimator) y JEI (con MezzConfig) se cargan directamente. Towns and Towers, Cristel Lib, CTOV y Lithostitched se copian en la carpeta `mods` de esa ejecución (`run/mods` o `run-trial/mods`). Si esa carpeta ya tiene un jar del mismo mod puesto a mano, lo deja como está y no añade una segunda copia. Si la copia es una que puso Gradle y es de otra versión, la sustituye. Las versiones están en `gradle.properties`.

Lo mismo vale para `runServer`, `runTrialServer` y los tests. Con `-PonlyRequired`, el cliente y los tests arrancan solo con los mods obligatorios, en carpetas aparte (`run-required` y `build/gametest/required-*`).

## Comandos

| Comando | Acceso | Uso |
|---|---|---|
| `/rpg player addxp <jugador> <cantidad>` | Operador nivel 2 o consola | Concede XP RPG para pruebas y administración. |
| `/rpg player info` | Jugador | Consulta el primer ingreso del perfil propio en UTC y vuelve a sincronizarlo. |
| `/rpg debug` | Operador nivel 2 o consola | Muestra la versión de perfil, el protocolo y el estado del registro de sincronización. |
| `/rpg reload` | Operador nivel 2 o consola | Valida y recarga los ajustes del servidor. |

## Creación de personaje

Si tu perfil aún no tiene personaje, el menú se abre durante la conexión y el servidor espera la confirmación antes de incorporarte al mundo. Escribe un nombre, elige raza y clase y revisa la vista previa antes de confirmar. Si cierras la pantalla antes de confirmar, puedes volver a conectarte para crear el personaje. Tras confirmar, **P** abre el libro con el nombre, la raza y la clase.

El servidor aplica la escala racial y los multiplicadores de raza y clase al confirmar. La actualización del protocolo requiere el mismo build en el cliente y el servidor.

### Clases especiales

Además de las diez clases de todos, cada raza tiene al menos una que casi nadie más puede elegir. Llevan una estrella en la lista:

| Clase | Razas | Lo que solo hace ella |
|---|---|---|
| Nigromante | No muertos, demonios, elfos oscuros | Levanta a los enemigos caídos |
| Alquimista de la peste | Hombres rata, goblins | Frascos, bombas y una peste que se contagia |
| Señor de las bestias | Bestiales, hombres lagarto | Un animal salvaje de compañero, que crece |
| Coloso | Gigantes, trols | Lanza rocas y enemigos |
| Guardián rúnico | Enanos | Runas en el suelo |
| Danzante lunar | Elfos, elfos oscuros | Un arma en cada mano y golpes encadenados |
| Chamán de tótems | Orcos | Tótems que curan o atacan |
| Cazador de monstruos | Humanos | Presas marcadas, trampas y aceites |
| Ingeniero | Gnomos (la única que tienen) | El robot de vapor |

## Manual del aventurero

Al empezar recibes el **Manual del aventurero**. Ábrelo con clic derecho: explica tu raza y tu clase, los sistemas del mod con tus propias teclas y una lista de primeros pasos que se marca sola. Si lo pierdes, fabrica otro con 2 de papel y un palo.

## Apariencia y armario

Pulsa **K**, o la percha del inventario, para elegir cómo se ve tu personaje. Solo cambia el tuyo, y los demás jugadores lo ven como tú decidas:

- **Personaje:** el modelo de tu raza o tu propia skin, y las animaciones del mod o las de Minecraft. Con tu skin se ve la armadura que llevas puesta.
- **Armario:** con el modelo de tu raza vistes la ropa de tu clase, y la armadura solo protege. Cada pieza que te pones una vez desbloquea su aspecto, que cada clase luce a su manera. Arrastra la figura para girarla.
- **Pantalla:** tamaño y esquina del HUD, marcas de encargo y cartel de los pueblos.

## Progresión

Pulsa **P** para abrir el menú del personaje: Resumen, Atributos, Estadísticas y Habilidades. En Atributos, los botones **+** y **−** editan el borrador. **Confirmar** envía la distribución al servidor y **Borrar cambios** descarta el borrador. La pestaña **Estadísticas** permite comparar los atributos derivados con los puntos preparados. Pulsa **O** para mostrar u ocultar el HUD RPG durante la sesión. Las dos teclas se pueden reasignar en Controles.

Un personaje empieza en nivel RPG 0, XP 0 y con todos los atributos base en 10. Por defecto, `/rpg player addxp @s 100` lleva un perfil nuevo al nivel 1 y entrega 5 puntos para repartir. También se gana XP al derrotar monstruos, picar minerales, cosechar, pescar, comerciar y cumplir encargos y misiones.

La ubicación de los ajustes y sus valores se describen en [CONFIGURATION.md](CONFIGURATION.md). El checklist de las 14 fases está en [PROGRESS.md](PROGRESS.md). Consulta el orden y los hitos en [ROADMAP.md](ROADMAP.md) y los resultados de las pruebas en [TESTING.md](TESTING.md).

## El rey de la capital

En lo alto de la Torre de la capital vive el rey. Para subir, pide el salvoconducto al maestro del gremio de la capital: necesitas rango B en cualquier gremio y no ser buscado allí. Desde el nivel 30 puedes aceptar su duelo; si lo superas te dará misiones con grandes recompensas, y cuando confíe del todo en ti, la que enseña la **habilidad definitiva** de tu clase, que se usa con **V**.

## La Corona y la Legión

Al crear el personaje eliges entre los Reinos de la Corona, los Pueblos Divididos y la Legión Sombría. Los divididos deciden por qué bando luchan. La Corona es el juego de siempre; con la Legión empiezas en la **Capital Malvada**, sirves al **Rey Oscuro** de su torre central y las aldeas son tus enemigas.

- **Asedio:** fabrica un estandarte de guerra (un estandarte negro, dos lingotes de oro, una espada de hierro y dos huesos) y clávalo cerca de la plaza de una aldea. Tras tres oleadas y un campeón, la aldea cae y se recupera a los 5 días. La capital no cae así: hay que matar a su rey.
- **Liberación:** alguien de la Corona puede matar al capitán que ocupa la aldea para que los vecinos vuelvan al momento.
- **Traición:** usa la Carta del Rey Oscuro (la sueltan a veces los capitanes) y toma una aldea, o el Indulto real (lo sueltan a veces los campeones) y mata al jefe de un bastión.

Para probarlo, `/rpg settlements fall` y `/rpg settlements recover` hacen caer o recuperan la aldea en la que estás.

**La guerra sigue sin ti.** Cada pocos días un ejército marcha contra una aldea y se avisa a todos. Con **H** ves el mapa de la guerra. `/rpg settlements attack` lanza un ataque para probarlo.

## Historia principal

En tu manual aparece una frase que nadie ha escrito, y una cronista te busca en la aldea más cercana. Sus misiones enseñan el mod y cuentan qué pasó con la quinta fundadora de los gremios. Pulsa **I** para ver qué hacer ahora, llamar a la cronista, quitar el marcador u **ocultar la historia**.

`/rpg story <paso> [name|burn|chair]` (operadores) lleva a un paso, por ejemplo `three`, `margin` o `done`.

## Dragones

Cuatro clases viven en cráteres repartidos por el mundo, y cada dragón está en una de cuatro fases, de menos a más grande y fuerte; en las aldeas te dicen dónde duerme el más cercano. Entra agachado para no despertarlo: al despertar mata a todo lo que tiene cerca, menos a los jugadores. Puedes hablar con él, pagarle un tributo, robarle, engañarlo o pelear. A veces uno ataca una aldea cercana, y se avisa a todos; los vecinos pueden morir. Para tener uno propio, gánate con comida a uno salvaje de fase 1 o cría uno desde el huevo. Crece según lo que le des de comer, y tarda de 5 a 10 horas en llegar a la fase 4.

`/rpg dragons show [fire|ice|venom|storm] [1-4]` (operadores) trae a tu lado un dragón que repite todas sus animaciones sin hacer daño; sin clase se turnan las cuatro y sin fase va creciendo, y `/rpg dragons show stop` lo quita. `/rpg dragons list` enseña las guaridas conocidas y `/rpg dragons raid [segundos]` manda al dragón más cercano contra la aldea más próxima. `/rpg dragons stage <0-4>` cambia de fase al que tengas más cerca, tuyo o salvaje. `/locate structure medievalrpg:lair_fire` (o `ice`, `venom`, `storm`) busca una guarida de fase 4; con `_1`, `_2` o `_3` detrás, las de las otras fases.

## El mar

En la costa hay puertos con un astillero donde comprar un barco, mejorarlo y repararlo; en las aldeas te dicen dónde está el más cercano. Clic derecho en el timón para llevarlo: adelante y atrás mueven las velas, los lados giran y el clic izquierdo dispara el costado al que miras. En el océano profundo hay piratas. Sus capitanes, y las botellas que flotan, llevan mapas de cuatro clases de islas del tesoro.

`/rpg ships give <sloop|caravel|galleon> [best]` (operadores) pone un barco en el agua más cercana, `/rpg ships pirates [cursed]` llama a unos piratas contra el barco en el que estás y `/rpg ships clear` quita los tuyos. `/locate structure medievalrpg:harbour` busca un puerto, y `isle_palms`, `isle_skull`, `isle_reef` o `isle_fire`, una isla.

## Tu propia aldea

Construye un edificio con techo, paredes y puerta, pon dentro una mesa de fundación y úsala para fundar tu aldea. Cuando haya una cama libre llegarán forasteros: habla con ellos para que se queden. Desde la mesa ves a los vecinos, qué le falta a cada edificio, encargas obras, nombras ayudantes, das fiestas y recoges los impuestos. Crece de campamento a ciudad. Los ataques se avisan siempre y nadie muere en ellos.

`/rpg hold sample <towns|grove|camp|lodge|hold|warren|cavern|peak|workshop>` (operadores) levanta una aldea entera donde estás. `/rpg hold stranger`, `feast`, `charge`, `day`, `hurry` y `attack <army|pirates>` hacen que pasen cosas en ella, y `/rpg hold clear` la deja; lo construido se queda.

## Tu familia

- **Hogar familiar** (tres tablones, cinco ladrillos y carbón): ponlo en tu casa, donde la hayas construido. Úsalo para ver el árbol, tener hijos, adoptar y dar órdenes.
- **Anillo de boda** (tres lingotes de oro y un diamante): úsalo con un aldeano que te quiera mucho, con otro jugador o con un hijo tuyo ya mayor para buscarle pareja.
- **Tener un hijo o adoptar** pide una cama libre y seis panes. Nace al día siguiente y crece en 20 días.
- **A los mayores** se les da armas, armadura y comida usándolas sobre ellos. Una etiqueta con nombre los renombra.
- `/rpg family` abre el árbol desde cualquier sitio. `/rpg family hasten` (operadores) hace crecer a todos y nacer a los que vienen.

## Grupos, sedes y fiestas

- **Grupo (Y):** hasta seis jugadores que ven la vida de los demás, no se hacen daño y comparten lo que matan si están cerca.
- **Sedes de los gremios:** casas repartidas por el mundo con una mazmorra debajo. Pulsa **Sede** en el tablero del gremio para saber dónde está la más cercana, reúne tres sellos y llévalos al altar del fondo.
- **Fiestas:** cada aldea celebra la suya cada doce días. Usa un puesto de la plaza para jugar o gastar tus fichas. `/rpg settlements festival` empieza o termina la de la aldea más cercana.

## Música

El mod tiene música propia en los combates contra jefes y reyes, las batallas, las capitales, las mazmorras de los gremios y las fiestas. Usa el volumen de música del juego y se apaga en el menú de apariencia (**K**, pestaña Pantalla).

## Habilidades de clase

Las habilidades se aprenden con misiones de clase, no con puntos. Las ofrecen el instructor de clase, un aldeano del gremio con hábito de clérigo, y el tablero del gremio, un gran panel de 3 bloques de ancho y 2 de alto junto a su puerta. Habla con el instructor, o usa el tablero y pulsa **Misiones de clase**, para ver las misiones de tu clase. Cada clase tiene veinte habilidades, diez activas y diez pasivas, que se desbloquean de los niveles 2 a 49. Cada una dice qué pide, qué enseña, la recompensa y el nivel que necesita. Puedes llevar tres a la vez. Para entregar una vuelve al instructor o al tablero. Las misiones de exploración marcan su destino en el minimapa y en el mapa de Xaero.

Las habilidades activas se usan con **Z**, **X** y **C** (reasignables en Controles) y gastan estamina o maná. Al aprender una se coloca sola en la primera tecla libre, y sus casillas aparecen a la derecha de la barra rápida con la recarga. En la pestaña Habilidades del menú del personaje puedes arrastrarlas a otra tecla, vaciar una tecla con clic derecho y activar o desactivar las pasivas. Para probar, `/rpg player addxp @s <cantidad>` sube de nivel: la primera misión pide nivel 2.

## Bolsa de monedas

Ponte la bolsa en la ranura de cinturón de Curios (clic derecho con ella en la mano, o arrástrala en la pestaña de Curios del inventario) y pulsa **B** para abrir el saldo y retirar una cantidad de 1 a 64 monedas de la denominación elegida. La retirada usa una pila compatible o una ranura libre del inventario. Puedes reasignar la tecla en Controles.

Cada 15 minutos de juego, los aldeanos de la aldea en la que estés ofrecen encargos: un «!» dorado sobre la cabeza indica que tienen uno. Habla con ellos y pulsa **Encargo** para ver qué piden, la recompensa y cuánto le queda a la oferta, que caduca a los 30 minutos. Los encargos aceptados muestran un «?» gris sobre el aldeano, y un «?» dorado cuando ya puedes entregarlos. **J** abre el diario con tus encargos. La configuración está en `errands.json` (ver [CONFIGURATION.md](CONFIGURATION.md)). `/rpg errands round` fuerza una ronda para probar.

Además de traer objetos y cazar, te pueden pedir que fabriques algo, que explores un lugar lejano o que vayas a ver a un familiar o a un vecino. El diario dice a cuántos bloques y hacia dónde está el destino de cada uno. Si tienes Xaero's Minimap, también aparecen como puntos en el minimapa.

Cada aldea tiene un gremio. En el **tablero del gremio** (o hablando con el maestro del gremio) puedes inscribirte gratis, ver tu rango (de E a SS) y aceptar contratos más difíciles y mejor pagados, que dan reputación para subir de rango. El tablero también tiene el botón de las misiones de clase. Un «!» azul sobre el maestro indica que hay contratos publicados.

## Aldeanos RPG

Prueba la **Ficha de aldeano medieval** desde la pestaña Medieval RPG del creativo. Usa la ficha sobre el suelo para generar un adulto o mantenla con Mayús para generar un niño. Haz clic derecho con la mano vacía para conversar. Los aldeanos RPG cargan automáticamente las skins elegidas por el servidor. Si no hay una URL o la descarga falla, usan una apariencia humanoide local. La identidad se conserva al guardar el mundo.

## Aldea inicial

En un mundo nuevo, Medieval RPG intenta construir la aldea con la plaza centrada en el spawn. Si el terreno no admite el asentamiento, comprueba primero ubicaciones cercanas y sitúa al personaje en la plaza que construya. Las viviendas se apoyan a la altura del punto más alto de su parcela y los caminos del perímetro alcanzan como mínimo la superficie exterior, incluida la nieve. Las aldeas ya construidas conservan su trazado al actualizar. Tras confirmar el personaje, el primer ingreso se sitúa en la plaza de la aldea. Cada parcela se nivela a su propia altura y las calles siguen el terreno y tienen tres bloques pavimentados de ancho, con adoquín, pizarra pulida y ladrillos de pizarra profunda. Las casas, los edificios de servicio, las granjas y la plaza usan plantillas NBT de ChoiceTheorem’s Overhauled Village (CTOV). Para generar una aldea nueva, la instancia que ejecuta el mundo necesita CTOV 3.6.3 y Lithostitched 1.8.1 para NeoForge 1.21.1. Las plantillas se leen desde CTOV mediante `StructureTemplate`. Las parcelas se ajustan a las dimensiones y a la orientación de cada plantilla, y las viviendas y el mercado levantan su cimiento un bloque y sus senderos de pizarra profunda llegan al umbral con descansillos y losas de ladrillos de pizarra profunda. Los demás edificios de servicio alinean el acceso con la superficie de su parcela. La aldea usa un solo conjunto de CTOV, el de taiga, con tres variantes residenciales y edificios de servicio de la misma familia. El ayuntamiento usa la casa del cartógrafo y el gremio, la biblioteca. Los accesos del cuartel y de viviendas con puerta doble tienen cuatro bloques de ancho y los demás tienen tres. La generación natural de aldeas vanilla está desactivada. Los mundos que ya se han jugado conservan su terreno y las reapariciones posteriores siguen las reglas de Minecraft. En un mundo de tipo normal puedes crear el personaje mientras el servidor prepara la aldea. Al confirmar, el botón muestra «Preparando la aldea…» hasta que la plaza esté lista. En terreno irregular, el generador puede escalonar las parcelas según la pendiente. Si ningún sitio cumple los límites del terreno, el servidor informa del fallo y vuelve a intentarlo al abrir la partida.

Las aldeas nuevas se construyen con edificios tudor y chalés suizos de Towns and Towers, que es obligatorio. Cada oficio usa un edificio tudor o uno suizo, y las viviendas mezclan cinco casas tudor y siete suizas. Instala [Towns and Towers 1.13.11](https://modrinth.com/mod/towns-and-towers) y [Cristel Lib 3.1.7](https://modrinth.com/mod/cristel-lib) para NeoForge 1.21.1. CTOV es opcional: si está, se usan sus farolas, pozos y jardines; si no, los del mod. En mundos muy antiguos también hace falta para que los granjeros de las aldeas del formato anterior reconozcan sus cultivos. Edificios de Towns and Towers por Kaisyn y el equipo de Towns and Towers, con licencia CC BY-NC-SA 4.0. Medieval RPG los lee del mod instalado y no los redistribuye.

Plantillas por ChoiceTheorem y Vichy0623. [CTOV 3.6.3](https://modrinth.com/mod/ct-overhaul-village/version/ztzRUnQ7) · [Lithostitched 1.8.1](https://modrinth.com/mod/lithostitched/version/cZu4cHY3).

## Familias y vida de los residentes

Agáchate y haz clic derecho con la mano vacía sobre un residente para ver su árbol genealógico. Para ofrecer pan, agáchate y haz clic derecho con pan en la mano. Los hogares fundadores tienen parejas, padres con hijos o hermanos. Los residentes de aldeas existentes entran al registro conforme se cargan.

Los nacimientos requieren adultos emparejados, seis panes entre ambos y una cama disponible cerca del hogar. Los residentes crecen con el tiempo del mundo y su genealogía permanece después de su muerte. Consulta las opciones en [CONFIGURATION.md](CONFIGURATION.md).


## Comercio

Las aldeas nuevas incluyen casas señoriales de dos plantas y los trabajadores duermen en su edificio cuando hay sitio. Cada tienda se reconoce por el cartel con su nombre y el estandarte de la entrada: herrería (gris y naranja), granja (amarillo y verde), sastrería (púrpura y blanco), taberna (rojo y naranja) y gremio (azul y dorado). El comerciante siempre está dentro de su edificio. Haz clic derecho con la mano vacía sobre el herrero, el granjero, el sastre, el tabernero o el maestro del gremio para abrir su tienda. Elige la pestaña **Comprar** o **Vender**, ajusta la cantidad con **−** y **+** (Mayús cambia de 10 en 10) y confirma. Si llevas una bolsa equipada, el pago sale primero de ella y el cambio vuelve a ella. Si no, se usan las monedas del inventario.

Los comerciantes solo venden lo que tienen y compran mientras tengan dinero y espacio. Fabrican su mercancía en el puesto de trabajo con los materiales que les vendes. Para conseguir las primeras monedas, vende hierro, carbón o pedernal al herrero, o cuero, hilo o lana al sastre. Los precios y las recetas se configuran en `trade.json`; consulta [CONFIGURATION.md](CONFIGURATION.md).

Algunos aldeanos trabajan para ti en la pestaña **Servicios**: el herrero repara lo que llevas en la mano, los guardias del cuartel te curan y el tabernero te alquila una habitación (te cura, te alimenta y reapareces en la taberna). El guardia, el escribano del ayuntamiento y el guarda del almacén también tienen tienda. Los precios suben cuando escasea algo y bajan cuando sobra, y el almacén reparte entre los talleres lo que a unos les sobra y a otros les falta. Las monedas que recoges del suelo van directas a la bolsa equipada.

Estas mercancías no tienen receta y solo se consiguen comprándolas:

| Comerciante | Objeto | Efecto |
|---|---|---|
| Herrero | Piedra de afilar | Con la piedra en el cursor, haz clic derecho sobre una espada o un hacha: +2 de daño cuerpo a cuerpo durante 5 minutos. |
| Herrero | Kit de reparación | Con el kit en el cursor, haz clic derecho sobre un objeto dañado: repara el 25 % de su durabilidad. |
| Granjero | Semillas de trigo mejoradas | Plantan trigo que crece unas dos veces más rápido. Al cosecharlo da trigo y semillas normales. |
| Granjero | Ración de campaña | Alimenta y cura 3 corazones al instante. |
| Sastre | Capa de viajero | Puesta en la ranura de espalda de Curios, da +10 % de velocidad de movimiento. |
| Sastre | Bolsa de monedas | Guarda el dinero; se lleva en la ranura de cinturón de Curios. |
| Maestro del gremio | Pergamino de renacimiento | 10 platas. |
| Tabernero | Estofado contundente | Comida abundante con regeneración durante 10 s. |
| Tabernero | Hidromiel | Absorción y resistencia durante 2 minutos. |

## Armas

Hay 16 tipos de arma en 11 materiales, espadas y hachas de los metales nuevos y 44 armas con nombre propio. Se guardan en cofres de todo el mundo, las venden los herreros y otros artesanos, y las llevan los guardias, los soldados y los enemigos de cada pueblo.

| Tipo | Familia | Qué hace |
|---|---|---|
| Daga | Ligera | Por la espalda hace el doble de daño. |
| Estoque | Ligera | Atraviesa la mitad de la armadura. |
| Katana | Ligera | El primer golpe tras 3 segundos sin atacar hace un 50 % más de daño. |
| Cimitarra | Ligera | Sus cortes hacen sangrar. |
| Mandoble | Pesada, a dos manos | Alcanza a todos los enemigos que tengas delante. |
| Hacha de guerra | Pesada, a dos manos | Aparta los escudos y agrieta la armadura con cada golpe. También tala. |
| Martillo de guerra | Pesada, a dos manos | Un golpe completo aturde un segundo. Los jefes aguantan. |
| Lanza | De asta | La de más alcance. Si vas montado, o tu enemigo lo va, hace un 40 % más de daño. |
| Alabarda | De asta | Mucho alcance, golpea en arco y derriba a los jinetes. |
| Guadaña | De asta | Siega a todos los enemigos que tengas alrededor. |
| Bastón | De asta | Empuja a cada golpe. Con el clic derecho paras más de la mitad del daño que venga de frente. |
| Arco largo | A distancia | Tarda más en tensarse, pero dispara más lejos y más fuerte. |
| Arco corto | A distancia | Se tensa en medio segundo. |
| Ballesta pesada | A distancia | El virote atraviesa a un enemigo y sigue. Necesita un respiro entre disparos. |
| Cuchillo arrojadizo | A distancia | Clic derecho para lanzarlo. Se recupera donde caiga. |
| Hacha arrojadiza | A distancia | Clic derecho para lanzarla. Vuela menos y pega mucho más. Se recupera donde caiga. |

Las armas a dos manos solo dan su golpe especial con la otra mano libre. Ninguna se rompe: al gastarse del todo queda inutilizable hasta que se repara.

| Metal | Cómo se consigue |
|---|---|
| Bronce | Tres lingotes de cobre y un pedernal dan tres mezclas, que se funden en un horno. |
| Acero | Lingotes de hierro en un alto horno. También lo venden los herreros. |
| Plata | En menas entre las capas -48 y 40, más cerca de la 0. Pide un pico de hierro. Un 35 % más de daño a los no muertos. |
| Mithril | En menas de pizarra profunda, por debajo de la capa -16. Pide un pico de diamante. Ligero: se maneja más rápido. |

Las armas de madera y de piedra, y las espadas y hachas de cada metal, se hacen en la mesa de trabajo. Las demás se hacen por piezas en la **mesa de armero** (tres lingotes de hierro, una mesa de herrería y cuatro tablones): se eligen el arma y el metal, y la mesa enseña cada pieza y lo que pide. Usa lo que llevas encima.

| Arma | Lingotes en total |
|---|---|
| Daga | 3 |
| Lanza, bastón, arco corto | 4 |
| Estoque, cimitarra | 5 |
| Katana, arco largo | 6 |
| Alabarda, guadaña, ballesta pesada | 8 |
| Mandoble, hacha de guerra | 10 |
| Martillo de guerra | 12 |
| 4 cuchillos arrojadizos | 3 |
| 3 hachas arrojadizas | 5 |

Aparte van el mango o el asta, de palos, cuero e hilo. Las de diamante piden una vara de blaze y las de mithril, una lágrima de ghast. Las de netherita se hacen ahí mismo mejorando una de diamante con una plantilla de mejora, una escama de dragón y uno o dos lingotes de netherita, y conservan los encantamientos.

<details>
<summary>Las 44 armas con nombre, con lo que hace cada una y de dónde sale</summary>

| Arma | Tipo | Qué hace | Cómo se consigue |
|---|---|---|---|
| Beso de la viuda | Daga | Envenena, y cada golpe hace más fuerte el veneno. | En el tesoro de una fortaleza de elfos oscuros. |
| La Ratera | Daga | A veces le saca monedas del bolsillo a quien golpea. | En el tesoro de una fortaleza goblin. |
| Paso de sombra | Daga | Clic derecho: desapareces 5 segundos y corres más. El golpe que des entonces hace el doble de daño. | En los cofres de la sede del gremio de mercaderes. |
| Aguja de la peste | Estoque | Envenena. Si el enemigo muere, el veneno pasa a los que tenga cerca. | En el tesoro de una fortaleza de hombres rata. |
| Pez espada | Estoque | Hace un 60 % más de daño a quien esté mojado. En la mano, nadas como un delfín. | Pescando, muy de vez en cuando. |
| Colmillo del End | Estoque | Clic derecho: apareces detrás del enemigo al que miras, hasta a 14 bloques. | En los cofres de las ciudades del End. |
| Hoja del eco | Katana | Cada golpe se repite solo un segundo después, con la mitad de fuerza. | En los cofres de una ciudad antigua. |
| Tizón infernal | Katana | Prende fuego, y hace un 30 % más de daño a quien ya arde. | En el tesoro de una fortaleza de demonios. |
| Filo del alba | Cimitarra | De día hace un 40 % más de daño. Quema a los no muertos. | En los cofres de una pirámide del desierto. |
| Hoja de otoño | Cimitarra | Cada enemigo que cae te cura dos corazones y deja una flor. | La venden en los mercados de los elfos. |
| Juramento de sangre | Cimitarra | Te cura una parte del daño que haces. | A veces la lleva un evocador. |
| Acero aprendiz | Cimitarra | Aprende contigo: cada 20 enemigos vencidos hace medio punto más de daño. | Regalo por llegar al nivel 10. |
| Guardajuramentos | Mandoble | Un 10 % más de daño por cada aliado, mascota o vecino que tengas cerca, hasta un 50 %. | La venden en los cuarteles de las aldeas. |
| Glaciar | Mandoble | Ralentiza, y el cuarto golpe congela al enemigo. | En el tesoro de un dragón de hielo. |
| Matadragones | Mandoble | El doble de daño a los dragones y un 35 % más a todo lo que sea enorme. | Recompensa por matar a un dragón. |
| Partecráneos | Hacha de guerra | Cuanta menos vida te queda, más daño hace: hasta un 80 % más. | En el tesoro de una fortaleza orca. |
| Tajadora dorada | Hacha de guerra | Los enemigos que mata sueltan pepitas de oro. | Cambiando oro con los piglins. |
| Hacha del verdugo | Hacha de guerra | Remata a quien le quede menos de una quinta parte de la vida. Los jefes no cuentan. | A veces la lleva un vindicador. |
| Corazón de la montaña | Martillo de guerra | Un golpe completo levanta una onda que alcanza a todos los enemigos de alrededor. | La venden en las herrerías de los enanos. |
| Tronco arrancado | Martillo de guerra | Un golpe completo manda al enemigo por los aires. | En el tesoro de una aldea de gigantes. |
| Fémur de trol | Martillo de guerra | Cada golpe te hace regenerar vida unos segundos. | En el tesoro de una fortaleza de trols. |
| Estrella caída | Martillo de guerra | Cuanto más alto caes al golpear, más daño hace. En la mano, las caídas no te hieren. Prende fuego. | En el cofre de un portal en ruinas. |
| Lanza de colmillos | Lanza | Al golpear corres más. Si golpeas a la carrera, el enemigo sangra. | En el tesoro de una aldea del pueblo bestia. |
| Colmillo de dragón | Lanza | Clic derecho: una línea de fuego que quema a los enemigos y a nada más. | En el tesoro de un dragón de fuego. |
| Lanza de coral | Lanza | Un 50 % más de daño en el agua o bajo la lluvia. Atrae al enemigo hacia ti. | En el tesoro de una fortaleza de hombres lagarto. |
| Lanza olvidada | Lanza | Atraviesa a todos los enemigos que haya en línea, hasta a 7 bloques. | Excavando con el pincel en unas ruinas del camino. |
| Alabarda de vapor | Alabarda | Cada cuarto golpe suelta un chorro de vapor que hiere y empuja a los de alrededor. | Se fabrica con una alabarda de acero, engranajes y una caldera. |
| Guja del vendaval | Alabarda | Clic derecho: el viento te lanza hacia delante y golpeas a quien pille. | En las cámaras siniestras de una sala de desafíos. |
| Libertadora | Alabarda | Un 40 % más de daño a quien tenga más vida que tú. | Recompensa por liberar una aldea. |
| Segadora de almas | Guadaña | Guarda el alma de cada enemigo vencido. Con cinco, el siguiente golpe las suelta contra los de alrededor y te cura. | En el tesoro de una fortaleza de no muertos. |
| Luna de cosecha | Guadaña | De noche hace un 35 % más de daño. Los enemigos que caen dan de comer. | Regalo por celebrar un banquete en tu propia aldea. |
| Vara ígnea | Bastón | Clic derecho: tres llamas que queman a los enemigos y no a los bloques. Al golpear, prende. | A veces la suelta un blaze. |
| Bastón del archimago | Bastón | Cada golpe te devuelve maná. | En los cofres de la sede del gremio de magos. |
| Bastón de espinas | Bastón | Quien te golpea mientras lo llevas se pincha y se queda enredado. | Se fabrica con un bastón de plata, rosales y bayas dulces. |
| Arco lunar | Arco largo | Las flechas se curvan solas hacia el enemigo. | En el tesoro de una aldea de elfos. |
| Arco de tuétano | Arco largo | No necesita flechas, y las suyas ralentizan. | A veces lo suelta un esqueleto glacial. |
| Arco de la marea | Arco corto | El agua no frena sus flechas. Un 40 % más de daño a quien esté mojado. | En un tesoro enterrado. |
| Arco de feria | Arco corto | Cada flecha estalla en fuegos artificiales que hieren a los enemigos cercanos. | Por fichas, en un festival. |
| Repetidora | Ballesta pesada | Con una sola flecha dispara tres virotes seguidos. | En los cofres de un puesto de saqueadores. |
| Ballesta de asedio | Ballesta pesada | El virote explota donde da. No rompe bloques ni daña a los tuyos. | Recompensa por defender una aldea de un asedio, con suerte. |
| Colmillo de ponzoña | Cuchillo arrojadizo | Deja una nube de veneno donde se clava y vuelve a tu mano. | En el tesoro de un dragón de veneno. |
| Cuchillos estelares | Cuchillo arrojadizo | Salen tres a la vez, en abanico, y vuelven a tu mano. | A veces los vende el comerciante errante. |
| Llamatormentas | Hacha arrojadiza | Un rayo salta del enemigo a los que tenga cerca. Vuelve a tu mano. | En el tesoro de un dragón de tormenta. |
| Arpón | Hacha arrojadiza | Arrastra al enemigo hacia ti y vuelve a tu mano. El agua no lo frena. | Lo venden en los puertos. |

</details>

## Accesorios

Hay 62 accesorios, además de la bolsa de monedas y la capa de viajero. Puedes llevar a la vez un sombrero, un collar, una capa, una prenda de abrigo, un brazalete, unos guantes, dos anillos, un cinturón, un amuleto y uno más de cualquier tipo. Cada uno hace algo distinto, se consigue de una manera y no quita nada a cambio. Llevar dos iguales no sirve de más.

- Las ranuras son de [Curios API](https://modrinth.com/mod/curios) y se abren con **I** o desde el inventario. Para ponerte un accesorio, haz clic derecho con él en la mano.
- Se ven puestos sobre el modelo de cualquier raza y sobre tu propia skin. El botón de cada ranura oculta el suyo sin quitarle el efecto.
- Catorce son artesanía de un pueblo, pero cualquiera puede llevarlos.
- Un sombrero ocupa el sitio del aspecto del casco, que te sigue protegiendo.

<details>
<summary>Lista completa, con lo que hace cada uno y de dónde sale</summary>

| Ranura | Accesorio | Qué hace | Cómo se consigue |
|---|---|---|---|
| Cabeza | Sombrero de paja | Los cultivos que tienes cerca crecen mucho más deprisa. | Lo vende el granjero de cualquier aldea. |
| Cabeza | Sombrero de explorador | Los cofres cercanos brillan y una chispa te señala hacia dónde están. | Lo vende el escribano del ayuntamiento. |
| Cabeza | Corona de flores | Los animales te siguen, las abejas no se enfadan y las crías nacen de dos en dos. | Se fabrica con flores pequeñas y enredadera. |
| Cabeza | Gorro con pluma | Tus flechas vuelan un 30 % más rápidas: llegan más lejos y hacen más daño. | En la cámara de la sede de los aventureros. |
| Cabeza | Monóculo | Ganas un 50 % más de experiencia de los orbes y un 25 % más para tu personaje. | Lo vende el maestro del gremio. |
| Cabeza | Corona caída | Los enemigos que se te acercan se vuelven débiles y lentos. | La lleva el Rey Oscuro en su capital. |
| Cabeza | Máscara de la peste | No te afectan el veneno, la descomposición, el hambre, la náusea ni la ceguera. | La lleva el Rey de la plaga. |
| Collar | Colgante del curandero | Recuperas vida poco a poco cuando llevas 5 segundos sin recibir daño. | Lo vende el curandero de tu propio pueblo. |
| Collar | Collar de colmillos | Cada monstruo que derrotas te da Fuerza durante 8 segundos. | Se fabrica con hueso, hilo y un ojo de araña. |
| Collar | Collar de perlas | Respiras, ves y picas bajo el agua como en tierra. | Lo guarda el guardián anciano de los monumentos del océano. |
| Collar | Amuleto del sol | Los no muertos que se te acercan arden, también de noche. | Enterrado en los templos del desierto: hay que buscarlo con un pincel. |
| Collar | Amuleto de la luna | Ves en la oscuridad. | Lo sueltan a veces las brujas. |
| Collar | Colgante de llama eterna | Ni el fuego ni la lava te hacen daño. | En el tesoro de un dragón de fuego. |
| Collar | Medalla del gremio | Cobras un 50 % más por cada encargo que entregas. | Los gremios la dan a quien llega al rango B. |
| Collar | Trofeo de huesos | Cuanta menos vida te queda, más daño haces: hasta un 50 % más. | Lo llevan algunos capitanes orcos. |
| Espalda | Capa de planeo | Mantén el salto mientras caes y planeas sin hacerte daño. | En la cámara de la sede de los magos. |
| Espalda | Capa de la noche | Al agacharte te vuelves invisible, hasta que golpeas. | La lleva la Matriarca de la noche. |
| Espalda | Capa del conquistador | Haces un 6 % más de daño por cada enemigo que te rodea, hasta un 36 %. | La recibe quien conquista una aldea. |
| Torso | Arnés de andamio | Puedes caer 9 bloques más sin hacerte daño. | Lo vende el constructor de tu propio pueblo. |
| Torso | Manto de pieles | No te congelas, caminas sobre la nieve polvo y los golpes apenas te empujan. | Se fabrica con lana y cuero. |
| Torso | Tabardo de la milicia | Dos corazones dorados te protegen. Vuelven solos tras 10 segundos sin recibir daño. | A veces lo recibe quien defiende una aldea de un asedio. |
| Torso | Mandil de la primera fragua | Todo lo que llevas puesto o en las manos se repara solo. | Lo lleva el Maestro de la primera fragua, bajo la sede de los herreros. |
| Torso | Casaca de capitán | Nadas el doble de rápido. | La llevan algunos capitanes piratas. |
| Torso | Pellejo de trol | Con menos de media vida tus heridas se cierran solas, salvo que estés ardiendo. | Lo lleva el Devoramontañas. |
| Brazalete | Muñequera de arquero | Tensas el arco mucho más deprisa. | Se fabrica con cuero, hilo y pepitas de hierro. |
| Brazalete | Brazalete de pinchos | Quien te golpea de cerca se pincha y recibe daño. | Lo vende el herrero de casi cualquier aldea. |
| Brazalete | Brazalete del gladiador | Atacas un 25 % más deprisa. | En las bóvedas de las cámaras de desafío. |
| Brazalete | Pulsera de fiesta | Cada monstruo que derrotas estalla en fuegos artificiales y te hace correr más. | En el puesto de los festivales, a cambio de 10 fichas. |
| Brazalete | Brazalete de la tormenta | Cada cinco golpes cae un rayo sobre tu enemigo y otros dos cercanos. | En el tesoro de un dragón de tormenta. |
| Brazalete | Zarpa ancestral | Tus golpes abren heridas que sangran durante 4 segundos. | La recibe quien cría su primera montura. |
| Manos | Guantes de jardinero | Recoges un cultivo maduro con el clic derecho y queda sembrado de nuevo. | Los recibe quien termina su primer encargo. |
| Manos | Guantes de púgil | Con las manos vacías haces 6 puntos más de daño. | Los vende el guardia del cuartel. |
| Manos | Guantes de ladrón | Las ganzúas no se te rompen. | Los recibe quien fuerza su primera cerradura. |
| Manos | Guantes de fundador | Colocas y rompes bloques 2 bloques más lejos. | Los recibe quien funda su propio pueblo. |
| Manos | Guantes ígneos | Las menas que rompes salen ya fundidas. | Los lleva el Archidemonio. |
| Manos | Guantes de seda de araña | Cada 4 segundos, tu golpe envuelve al enemigo en seda y no puede moverse. | En los tesoros de los fuertes de los elfos oscuros. |
| Anillos | Anillo de ascuas | Tus golpes prenden fuego al enemigo. | En los cofres de las fortalezas del Nether. |
| Anillos | Anillo de escarcha | Tus golpes congelan al enemigo y lo dejan lento. | En el tesoro de un dragón de hielo. |
| Anillos | Anillo de veneno | Tus golpes y tus flechas envenenan. | En el tesoro de un dragón de veneno. |
| Anillos | Anillo de sangre | Cada golpe te devuelve parte del daño como vida. | Lo llevan algunos capitanes de los elfos oscuros. |
| Anillos | Anillo del cantero | Picas y cavas un 40 % más deprisa. | Lo vende el cantero de tu propio pueblo. |
| Anillos | Anillo del pescador | Sacas dos piezas en lugar de una cada vez que pescas. | Pescando, con mucha paciencia. |
| Anillos | Anillo de los piglins | Los piglins te tratan como a uno de los suyos, vistas lo que vistas. | A veces lo dan los piglins a cambio de oro. |
| Anillos | Sello real | Pagas un 15 % menos en todas las tiendas de las aldeas. | El rey se lo da a quien supera su duelo. |
| Anillos | Anillo de gigante | Al caer desde alto, el suelo tiembla y derriba a los enemigos que te rodean. Aguantas 3 bloques más de caída. | En los tesoros de las aldeas de gigantes. |
| Cinturón | Cinturón de pociones | Las pociones que bebes duran un 50 % más. | Lo trae el mercader ambulante, por esmeraldas. |
| Cinturón | Cinturón del campeón | Tienes 4 corazones más. | Lo lleva el Señor de la guerra. |
| Cinturón | Cinturón de jinete | Tu montura corre un 25 % más. | Lo vende el mozo de cuadra de tu propio pueblo. |
| Cinturón | Fajín del corredor | Correr no te da hambre y subes bloques enteros sin saltar. | En los cofres de los puestos de saqueadores. |
| Cinturón | Cucharón del tabernero | Toda la comida te alimenta un 50 % más. | Lo vende el tabernero de cualquier aldea. |
| Cinturón | Cinturón rúnico | La mitad de las menas que rompes da el doble. | Se fabrica con una piedra rúnica, oro, cuero y un diamante. |
| Amuleto | Pata de la suerte | Uno de cada tres monstruos suelta el doble de cosas. | Se fabrica con una pata de conejo, oro e hilo. |
| Amuleto | Pluma de nube | Puedes dar un segundo salto en el aire. | La sueltan a veces los fantasmas de la noche. |
| Amuleto | Reliquia del campeón | Te salva de un golpe mortal y te deja con media vida. Vuelve a servir a los 10 minutos. | La guarda el Campeón olvidado, bajo la sede de los aventureros. |
| Amuleto | Moneda trucada | La mitad de los monstruos que derrotas suelta monedas de cobre. | La guarda la Reina de los contrabandistas, bajo la sede de los mercaderes. |
| Amuleto | Reloj de arena | Tus habilidades se recargan un 20 % antes. | Lo guarda la Archimaga perdida, bajo la sede de los magos. |
| Amuleto | Eco del abismo | Al agacharte distingues a todos los seres vivos cercanos a través de las paredes. | En los cofres de las ciudades antiguas. |
| Amuleto | Broche de hoja | La mitad de las flechas que disparas vuelve a tu inventario. | Lo venden los sastres elfos en su mercado. |
| Amuleto | Petardo goblin | A veces, cuando te hieren, estalla y lanza por los aires a los enemigos. A ti no te hace nada. | Lo lleva el Rey bombardero. |
| Amuleto | Imán de bolsillo | Atrae lo que hay por el suelo a 6 bloques. Agáchate para que pare. | Se fabrica con chatarra, engranajes, hierro y cobre. |
| Amuleto | Farol de ánimas | Los no muertos te dejan en paz mientras no los ataques. | Lo lleva el Liche. |
| Amuleto | Caracola de las mareas | En el agua o bajo la lluvia recuperas vida y haces un 30 % más de daño. | La lleva el Señor de las mareas. |

</details>

En mundos de versiones anteriores, lo que hubiera en las ranuras propias del mod pasa solo a Curios al entrar, o al inventario si la ranura ya está ocupada.

## Oficios en la aldea

Durante su jornada, el granjero recoge trigo maduro de su granja, replanta y guarda la cosecha en su inventario. Los comerciantes fabrican su mercancía junto a su puesto según las recetas de `trade.json`. Por ejemplo, el herrero hace piedras de afilar con hierro y pedernal, y kits de reparación con hierro y carbón. Para darle materiales sin cobrar, agáchate y haz clic derecho sobre el herrero con hierro, carbón o pedernal en la mano. Los productos quedan en el inventario del NPC y se venden en su tienda.

El guardia patrulla los cruces de la plaza, regresa al cuartel al terminar el turno y reacciona a monstruos dentro del asentamiento. Los niños visitan el gremio por la mañana, juegan y visitan a sus familiares antes de volver a su cama.
