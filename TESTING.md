# Verificación

## Fase 1

Entorno de esta revisión: Linux x86-64, OpenJDK 21.0.13.1, Gradle 8.8 y artefactos mapeados de NeoForge 21.1.268 disponibles localmente.

| Comprobación | Resultado |
|---|---|
| `./gradlew --version` | Correcto. Arrancó el wrapper 8.8 con Java 21. |
| `javac --release 21 -proc:none` con el JAR mapeado y las dependencias de ModDevGradle | Correcto tras ajustar el códec de `long` a la API de 1.21.1. Compilaron las fuentes principales y de prueba. |
| `java -cp … rpg.medievalrpg.networking.FoundationChecks` | Correcto. Creación de defaults, recarga válida y rechazos de JSON inválido sin sobrescribir el archivo, serialización de perfil y preservación de NBT inválido o futuro, codificación y decodificación del paquete. Los errores de configuración en el registro eran parte de la prueba. |
| `./gradlew build` y `./gradlew --offline build` | Bloqueados antes de ejecutar tareas. Gradle devuelve `Could not determine a usable wildcard IP for this machine`. Un intento de daemon de un solo uso devuelve `SocketException: Operation not permitted`. |
| `./gradlew --offline runClient` y `./gradlew --offline runServer` | Bloqueados por el mismo error de Gradle. El entorno denegó crear sockets AF_INET. |
| Arranque directo de NeoForge con los artefactos ModDevGradle de la caché | El servidor dedicado cargó el mod hasta la apertura del puerto, donde Netty falló con `SocketException: Operation not permitted`. El cliente falló en `glfwInit`. El entorno también denegó la conexión a X11 y Wayland. |
| Servidor de GameTest iniciado directamente con un caso de prueba temporal | Correcto. El mundo arrancó y el servidor terminó con una prueba obligatoria superada. Se verificaron la creación del JSON, permisos y resultados de `rpg debug` y `rpg reload`, rechazo de JSON inválido, serialización y carga del attachment mediante Minecraft, y copia al clonar un jugador simulado. |
| JAR disponible en `build/libs/` | Revisados la integridad del archivo, los metadatos de Minecraft y NeoForge, las clases y las traducciones. Esta revisión no incluye el registro del build que lo generó. |
| Localización | Las ocho claves coinciden entre idiomas y existen las referencias utilizadas por los comandos. |

La tarea `./gradlew foundationChecks` se incluye en `check` y en `build`. En esta revisión las mismas comprobaciones se ejecutaron directamente con Java. El caso temporal de GameTest ejercitó un jugador simulado en un mundo. Quedan pendientes el build mediante Gradle y el ciclo completo con un cliente real conectado.

## Pruebas de juego pendientes

1. Arrancar el cliente con `./gradlew runClient`, crear un mundo y ejecutar `/rpg player info`. Revisar el mensaje en inglés y español y buscar `Applied Medieval RPG profile snapshot` en el registro de depuración del cliente.
2. Arrancar `./gradlew runServer` con NeoForge y el mod, y conectar un cliente con la misma versión. Validar que carga sin integraciones (T36). Confirmar que `/rpg player info` funciona para un jugador sin permisos elevados y que el operador o la consola pueden usar `rpg debug` y `rpg reload`.
3. Registrar el primer ingreso que devuelve el comando. Salir, volver, morir, reaparecer, cambiar de dimensión y reiniciar el servidor. Comparar el valor y revisar que el cliente aplica el snapshot después de cada transición (parte de T29).
4. Cambiar `log_player_sync` a `true`, aplicar `/rpg reload` y comprobar que se registra el siguiente envío. Introducir JSON inválido y repetir la recarga. El comando debe fallar con un error descriptivo y conservar el ajuste vigente (parte de T35).

## Fase 2

El usuario confirmó el funcionamiento de la fase 1. Los registros del cliente local muestran que el servidor integrado arrancó y que el mismo perfil llegó varias veces al cliente.

| Comprobación | Resultado |
|---|---|
| Compilación directa con `javac --release 21`, fuentes principales y de prueba contra NeoForge 21.1.268 | Correcta. |
| `FoundationChecks` con Java 21 | Pasaron la curva y el tope, los saltos de varios niveles, la estabilidad de atributos al ganar XP, la asignación válida, negativa, excesiva y repetida, la lectura de perfiles previos y la conservación de NBT futuro. También pasaron los códecs y los casos de configuración predeterminada, válida e inválida. |
| Servidor NeoForge de GameTest con un caso temporal | Una prueba obligatoria superada. Verificó el registro del comando, nivel inicial, independencia de XP vanilla, ganancia de dos niveles sin alterar la vida máxima, asignación manual de vitalidad sin curación, conservación de salud y puntos por NBT o clonación, y rechazo de una revisión repetida. |
| Recursos de idioma | 49 claves consistentes entre inglés y español. |
| `./gradlew --offline build` | Correcto con ejecución autorizada fuera del sandbox. Se ejecutaron `foundationChecks` y `check` y se generó el JAR de la fase 2. |
| Arranques con `runClient` y `runServer` | Cliente gráfico inicializado y servidor dedicado listo en un mundo temporal aislado, escuchando solo en localhost. El cliente se conectó y recibió el perfil. Falta comprobar visualmente el HUD y la interacción con la pantalla de atributos. |

### Prueba con cliente

1. Ejecutar `./gradlew build` y `./gradlew runClient` desde la raíz. Abrir un mundo con comandos habilitados y pulsar **P**. Comprobar nivel RPG 0, XP 0 y la barra vanilla.
2. Con la configuración predeterminada, ejecutar `/rpg player addxp @s 225`. El libro debe mostrar nivel RPG 2, XP 0, 10 puntos disponibles y todos los atributos base intactos. Dar XP vanilla mediante `/experience add @s 10 points` y comprobar que los valores RPG siguen iguales.
3. Preparar 4 puntos de vitalidad y 2 de fuerza. Revisar la vista previa y pulsar **Borrar cambios**. Repetir y confirmar. Deben quedar 4 puntos disponibles, +2 de vida máxima y +0,4 de daño físico. Los clics repetidos de confirmación solo deben aplicar el borrador una vez.
4. En supervivencia, derrotar cuerpo a cuerpo a un monstruo generado de forma natural. Comprobar +10 de XP RPG. Un monstruo de huevo, comando o generador carece del origen válido para esta recompensa.
5. Cambiar de dimensión, morir, reconectar y reiniciar el mundo. Comparar XP, puntos restantes e inversiones. Repetir en servidor dedicado con la misma versión del mod en ambos extremos y revisar `/rpg player addxp` con y sin permisos.
6. Probar **P**, **O**, las pestañas y el borrador con español e inglés en varias escalas de GUI.

El usuario confirmó el funcionamiento de la fase 2 y autorizó continuar. Quedó registrada su observación sobre el diseño básico del menú.

## Fase 3 — Catálogo inicial

`./gradlew --offline build` completó correctamente. `foundationChecks` cargó el catálogo del classpath y verificó el número de opciones, el tamaño humano de referencia, las dimensiones objetivo y afinidades del enano y los multiplicadores del mago. La comprobación geométrica es sobre las definiciones. El paso en un túnel y las colisiones siguen pendientes en Minecraft.

Tras reiniciar el cliente o servidor con el nuevo build, `/rpg character options` debe listar seis razas y diez clases en el idioma del jugador. La ejecución del comando dentro del juego sigue pendiente.

### Identidad de personaje

`./gradlew --offline build` pasó con las comprobaciones de nombre inválido, creación duplicada, persistencia NBT, conservación del progreso y preservación de un bloque de identidad inválido. Está pendiente ejecutar los comandos de creación y consulta en un cliente con este build y repetir la consulta tras reconectar.

### Creación visual

`./gradlew --offline build` pasó con los códecs de creación y estado del personaje. Un cliente con protocolo 3 se conectó al servidor de prueba. Tras la confirmación del usuario, se comprobó que el archivo NBT contenía los campos de nombre, raza y clase. Queda pendiente observar una reconexión y comprobar que muestra el libro sin volver a abrir la creación.

El menú de creación se redujo de 224 a 190 píxeles de GUI y reserva espacio superior para el aviso vanilla cuando cabe. `./gradlew --offline build` pasó. Queda por observar el resultado en Minecraft con el tutorial visible.

La captura de la prueba mostró que el aviso de chat y el tutorial podían apilarse. Se reemplazó la reserva de espacio por un mixin de cliente que aplaza el renderizado de avisos vanilla durante la creación, sin vaciar la cola ni cambiar las preferencias. El build completo pasó.

### Aplicación de identidad

`./gradlew --offline build` pasó. Queda pendiente verificar en cliente y servidor la cámara, hitbox y movimiento en un túnel de un bloque de alto, además de la reaplicación al morir y reconectar. La creación previa a la aparición en el mundo sigue pendiente.

### Creación previa a la aparición

`./gradlew --offline build` pasó para el protocolo 4. Se inició un servidor temporal solo en localhost. Para la comprobación visual, abrir el menú con el perfil nuevo, confirmar un enano y revisar en tercera persona la escala frente a bloques de un metro. Después, volver a entrar y comprobar que se omite la creación. La prueba de tránsito por un túnel 1 × 1 sigue pendiente.

En la prueba local con un perfil nuevo, el cliente inició la conexión a las 19:19:50 y el servidor registró su incorporación al mundo a las 19:20:00. Los mixins de incorporación se cargaron correctamente y el cliente recibió el perfil al entrar. La medición de la hitbox y la reconexión siguen pendientes.

La reconexión del perfil de prueba conservó la identidad de enano paladín y la marca de primer ingreso. El registro mostró conexión e incorporación normal sin nueva confirmación. Esta prueba no midió la hitbox.

Se compiló el catálogo de habilidades con `./gradlew --offline build`. Las comprobaciones verificaron que hay diez definiciones y que la habilidad del mago está vinculada al requisito de nivel 5. La disponibilidad de la vista previa durante creación sigue pendiente de revisión visual.

## Fase 4 — Pergamino de Renacimiento

`./gradlew --offline build` pasó. La prueba automatizada confirmó el reintegro de puntos invertidos, la conservación de los disponibles y de nivel/XP, y el rechazo de revisiones antiguas o repetidas. Falta probar dentro de Minecraft el flujo visual y el consumo único.

En un mundo de prueba con puntos invertidos, obtén el pergamino desde Herramientas y utilidades en creativo y úsalo con clic derecho. Cancelar debe conservar el objeto y los puntos. Confirma tras abrirlo de nuevo y comprueba en el libro que los atributos quedaron sin inversiones y que se descontó un solo pergamino.

## Fase 5 — Monedas y depósito de inventario

`./gradlew --offline build` pasó con comprobaciones de equivalencias 100:1 y límites del saldo. Los modelos y texturas están incluidos en el JAR. Queda probar el flujo de inventario y la persistencia dentro de Minecraft.

Para la prueba, toma monedas y una bolsa desde Herramientas y utilidades. Pon la bolsa en una ranura y haz clic derecho sobre ella con monedas en el cursor para depositar. Con el cursor vacío, haz clic derecho para retirar una pila de la denominación mayor disponible. Comprueba que el saldo total se conserva y que los sobrantes se quedan en el cursor si la bolsa alcanza su capacidad.

### Ranura de bolsa equipada

El build con Gradle pasó. La ranura se coloca debajo de la cuadrícula de fabricación en el inventario de supervivencia. El inventario creativo sirve para obtener el objeto. Cambia a supervivencia para comprobar el equipamiento.

Pruebas pendientes con cliente real: arrastra la bolsa a la ranura, prueba que rechace cualquier otro objeto y alterna equipar/desequipar con Mayús+clic. Repite tras reconectar, al morir con `keepInventory` y al morir sin esa regla. En el último caso debe caer una única bolsa con el mismo saldo.

### Retirada desde la bolsa equipada

`./gradlew --offline build` pasó. Las comprobaciones abarcaron saldo exacto, saldo insuficiente, límite de 64, denominaciones y serialización del paquete.

Con la bolsa equipada, pulsa **B**, elige una denominación y retira una cantidad de 1 a 64. Repite con el inventario lleno, una pila que admite la cantidad y un saldo insuficiente. Verifica que cada operación exitosa entregue exactamente la cantidad elegida y que el saldo se mantenga si la retirada falla. Quedan pendientes estas acciones y las pruebas de persistencia dentro de Minecraft.

## Verificación conjunta de fases 5–7

El build con Gradle pasó y el servidor dedicado aislado llegó a `Done`. Se cargó el mixin de cosecha y se generó `villager_skins.json` con las cuatro categorías. Las pruebas automatizadas comprobaron las conversiones de la bolsa y las afinidades enanas de minería, tala y hachas. Queda reproducir en juego la retirada con inventario lleno, la obtención de XP mediante acciones reales y el guardado de un aldeano creado con la ficha.

La ficha de aldeano está en la pestaña Medieval RPG del inventario creativo. El prototipo usa el modelo y comportamiento del aldeano vanilla. La validación de skins se limita al formato y esquema HTTPS. La descarga, caché, variantes visuales y validación efectiva de destinos quedan pendientes.

### Identidad, apariencias y navegación de NPC

`./gradlew --offline build` pasó. Las pruebas de skins cubren esquemas no permitidos, credenciales, puertos, IP privadas o reservadas, formatos PNG y dimensiones. Se probó en GameTest una hitbox de 0,90 bloques y la conservación de nombre, edad, raza, rasgo, URL y escala tras guardar y cargar NBT. Con el cerebro aislado y la navegación vanilla activa, el NPC cruzó un túnel de cuatro bloques de longitud, de ancho y alto de un bloque, y llegó a su salida. Con el cerebro activo, el aldeano encontró una ruta y avanzó, pero no completó el recorrido en el escenario de prueba. Queda pendiente comprobar el recorrido autónomo y una descarga y renderizado de skin real.

## Fase 8 — Generación de la aldea inicial

- `./gradlew --offline clean build` y `./gradlew --offline build` finalizaron correctamente. Las pruebas de base cubren la selección de terreno, el plano y los límites de protección.
- El servidor dedicado generó automáticamente 49 parcelas y 87 residentes en un mundo plano con semilla 54 y en un mundo natural con semilla 34231. Se comprobaron los registros persistentes de ambos mundos y las 87 entidades guardadas del mundo natural.
- Al reiniciar el mundo plano, el servidor inició sin generar ni poblar de nuevo la aldea.
- Un GameTest temporal comprobó que dos jugadores de prueba reciben el mismo punto seguro de aparición y que una segunda generación se rechaza. El JAR final incluye el plano y excluye el GameTest temporal.
- Queda verificar recorridos en el cliente con todas las razas y probar más semillas con terrenos extremos.

### Nivelación por parcelas

- La compilación y las pruebas de base pasaron con `./gradlew --offline build`.
- La semilla superplana 54 generó las 49 parcelas y los 87 residentes con la plaza en Y=-60, a la altura original del suelo.
- La semilla natural 34231 agotó la búsqueda de emplazamientos con el nuevo límite de nivelación. La generación anterior en esa semilla correspondía a la versión con plataforma. La garantía de aparición sigue pendiente para este caso.
- Falta una revisión visual en el cliente.

### Variedad de edificios y accesos

- Un GameTest en un mundo temporal confirmó 49 parcelas, 87 residentes y 46 puertas completas, repartidas entre las cuatro orientaciones y tres maderas. Verificó el espacio sobre las puertas y el paso libre frente a cada entrada.
- La inspección del asentamiento generado confirmó la ausencia de carteles. También pasó la prueba de aparición inicial en la plaza y el rechazo de una segunda generación.
- La compilación final pasó con `./gradlew --offline build`. La revisión estética en el cliente sigue pendiente.

### Molde residencial del mundo CASAS

- Un GameTest superplano generó 49 parcelas y 87 residentes. Contó 39 pares de puertas de abeto distribuidos en las cuatro orientaciones, 78 mitades de cofres y 78 camas. Comprobó que no se colocó el concreto negro ni rojo de referencia.
- El JAR incluye la plantilla extraída de 24 × 10 × 12 bloques. El mundo CASAS se leyó para extraer la plantilla.
- Falta comprobar visualmente el trazado y la selección de emplazamientos naturales con la huella ampliada.

### Parcelas ajustadas a las estructuras

- Las pruebas de base comprueban que cada lote residencial mide 26 × 14 o 14 × 26 y queda dentro de la red de calles.
- El GameTest superplano verificó 49 parcelas, 87 residentes y las 39 copias del molde con sus puertas, camas y cofres en el nuevo trazado. La compilación pasó.

### Aldea con plantillas existentes

- Un GameTest superplano generó 49 parcelas y 87 residentes con las plantillas de llanura cargadas por `StructureTemplate`. Comprobó al menos 78 camas, 46 puertas, la campana y la ausencia de conectores de jigsaw sin procesar.
- La prueba verificó una posición libre compartida junto a la plaza para jugadores nuevos y que la aldea no se genera dos veces. La compilación final pasó con `./gradlew --offline build`.
- Queda por revisar el trazado en el cliente y ampliar las pruebas en terreno natural.

### Plantillas de CTOV y altura de las entradas

- Servidor dedicado con CTOV 3.6.3 y Lithostitched 1.8.1. En superplano se generaron 49 parcelas y 87 residentes.
- El GameTest verificó que las puertas principales de las 39 casas coincidieran con el nivel de su terreno. También verificó camas, campana, aparición segura y rechazo de una segunda generación.
- La compilación pasó con `./gradlew --offline build`.
- La semilla natural 34231 volvió a agotar la búsqueda sin encontrar un emplazamiento admisible. La limitación sigue abierta.

### Cimientos, puertas y caminos de tres bloques

- Un GameTest superplano confirmó que las puertas principales de las 39 viviendas están un bloque por encima del nivel de la parcela, con sus cimientos apoyados en el terreno. Verificó la orientación invertida y tres peldaños de andesita en cada acceso residencial.
- El mismo test confirmó tres columnas pavimentadas a lo largo del camino perimetral oeste y la presencia de andesita, diorita y grava. La compilación pasó con `./gradlew --offline build`.

### Accesos de viviendas con puerta doble

- En superplano, el GameTest verificó los cuatro peldaños de las viviendas CTOV con puerta doble, los tres de las viviendas con puerta simple y las tres columnas pavimentadas del perímetro.

### Viviendas alpinas y generación de aldeas vanilla

- Un GameTest superplano comprobó las 39 entradas alpinas a la altura del camino, con el acceso libre de bloques y pavimentado en tres o cuatro columnas según la puerta. También confirmó 49 parcelas y 87 residentes.
- El registro cargado en Minecraft confirmó que la frecuencia del conjunto `minecraft:villages` es cero. La compilación final pasó.

### Conjunto de taiga de CTOV

- El GameTest generó las 49 parcelas y los 87 residentes con el conjunto unificado. Verificó las 39 entradas residenciales, los anchos de tres y cuatro bloques, el punto libre de aparición y la frecuencia cero de las aldeas vanilla. Pasó la compilación final. Queda pendiente la revisión estética en el cliente.

### Viviendas elevadas y senderos de pizarra profunda

- En superplano el GameTest verificó las 39 puertas residenciales un bloque por encima de sus parcelas, los descansillos oscuros y sus losas de acceso, con el ancho de tres y cuatro columnas según la vivienda. También comprobó los materiales de las vías perimetrales. La compilación pasó.

### Calles oscuras y acceso al cuartel

- El GameTest superplano comprobó el sendero de cuatro bloques frente al cuartel, tres columnas de pizarra profunda en la vía perimetral y descansillos de ladrillos con losas de ladrillos en las 39 viviendas. La compilación final pasó.

### Altura del mercado

- El GameTest superplano comprobó la puerta del mercado un bloque sobre la parcela y su conexión de ladrillos y losa de pizarra profunda. La compilación final pasó.

## Fase 9 — Vida de los NPC

- Un GameTest con CTOV generó 87 residentes y verificó hogares con padres e hijos y con hermanos. Probó crecimiento a adulto, un nacimiento con cama y consumo de pan, bloqueo de reproducción vanilla, cooldown de nacimiento y afinidad.
- El mismo test comprobó el guardado y la recarga de vínculos y afinidad y la conservación del registro al fallecer un progenitor.
- En una copia temporal de una aldea existente se migraron 43 residentes en el primer arranque. Tras reiniciar y cargar el distrito completo, el guardado contenía 87 residentes vivos y 156 antepasados, con 243 UUID distintos.
- Pasó la compilación final con `./gradlew --offline build`. Queda por verificar en el cliente la pantalla familiar y observar trayectos y horarios autónomos.

## Regresión de carga al 100 % en mundos normales

- Cliente integrado con el generador normal, CTOV y una copia del `level.dat` de la partida afectada (semilla `1450343240220128257`). La prueba abrió la pantalla de creación, escribió un nombre y pulsó confirmar mientras se elegía el terreno. Se construyeron 49 parcelas y 87 residentes en la plaza (-184, 68, -552). El cliente situó al personaje en (-185, 69, -552). La preparación inicial de la aldea tardó aproximadamente entre 35 y 40 segundos en estas ejecuciones.
- En una primera prueba se pidió el cierre directo de la aplicación apenas apareció el personaje. El servidor integrado siguió descargando chunks y fue necesario detener esa copia temporal. En la repetición se jugó durante 20 segundos y se salió por el flujo de desconexión de Minecraft. El cliente confirmó el guardado de todas las dimensiones y terminó correctamente.
- En servidor dedicado, un guardado temporal que contenía `failed=true` se recuperó al reabrirlo. También se generaron las 49 parcelas y los 87 residentes en un mundo normal nuevo con la semilla `34231` y en superplano con la semilla `54`. Tras el cierre se verificaron `complete=true` y los 87 habitantes en el NBT de los tres servidores.
- Pasaron `./gradlew --offline build` y los controles de base del proyecto. Las partidas de desarrollo del usuario se utilizaron solo para leer los parámetros del caso de prueba.

## Regresión de desconexión tras descartar 12 emplazamientos

- En `New World (5)`, con la semilla normal `9085157040438699125`, el generador anterior descartó los 12 emplazamientos por desniveles, lava o volumen de tierra. Guardó `failed=true` y desconectó al jugador.
- Se reabrió una copia completa del guardado con el nuevo generador. El cliente confirmó el personaje y entró en (551, 70, -168), junto al centro de la plaza (552, 69, -168). El servidor construyó la aldea en terrazas con 49 parcelas y 87 residentes. La salida por el menú completó el guardado de las tres dimensiones.
- Se generaron desde cero dos mundos normales en servidor dedicado con CTOV y Lithostitched. Con la semilla afectada se obtuvo la misma plaza. Con la semilla `6504` se construyó en (-840, 67, 168). Ambos servidores registraron 49 parcelas y guardaron `complete=true` e `inhabitants=87`.
- Se reinició el servidor de la semilla afectada. El registro NBT de la aldea coincidió byte por byte con el del primer guardado y el registro de arranque confirmó que no se repitió la construcción.

## Aldea sobre la superficie y coste de preparación

- Se compararon dos arranques dedicados desde cero con la semilla de `New World (6)`, `-2063142754349497841`, los mismos mods y cinco procesadores disponibles para la JVM. Desde la preparación del spawn hasta la aldea lista se midieron 13,79 s en la versión anterior (dos sitios inspeccionados) y 5,83 s en la final (uno). El registro de la versión final desglosó 4,66 s de búsqueda y carga de chunks y 1,13 s de construcción. El lugar elegido cambió. Son medidas de esta semilla en el servidor local.
- Un comprobador temporal registró el terreno antes de colocar bloques. En el mundo normal y en una repetición con el bioma fijado a llanura nevada y generación de relieve normal, comparó las 28 224 columnas del distrito, el borde de cimentación de las 49 parcelas y las 668 columnas del perímetro. En ambos casos obtuvo cero columnas de suelo excavadas, cero bordes de parcela bajos y cero columnas perimetrales por debajo de la superficie exterior. En la llanura nevada midió rellenos localizados de hasta 13 bloques en el perímetro con respecto al terreno original de la columna.
- Una ladera de prueba con capas de nieve de uno a siete niveles verificó los cuatro lados, con cero bloques de vía hundidos y cero columnas de suelo excavadas. La generación conservó las 49 parcelas y los 87 residentes. La semilla de regresión `9085157040438699125` también generó el asentamiento completo.
- Pasó `./gradlew --offline build`. Las pruebas usaron guardados temporales y el comprobador de alturas quedó fuera del JAR.

## Primer intento en el spawn

- En superplano con semilla `54`, la plaza quedó centrada exactamente en las coordenadas X/Z del spawn (0, 0). Se inspeccionó un solo sitio y la aldea estuvo lista 1,4 s después del arranque del servidor.
- En el mundo normal con la semilla de `New World (7)`, `-3618817950401571953`, el spawn (288, -416) se descartó por agua extensa. La segunda inspección encontró terreno a 168 bloques, en (456, -416). El servidor dedicado registró 6,5 s de búsqueda y carga y 1,1 s de construcción. El registro previo del cliente con esa semilla había registrado 31,1 s de búsqueda y carga, con seis inspecciones.
- La semilla habitual de regresión `9085157040438699125` también generó 49 parcelas y 87 residentes. Encontró el terreno a 96 bloques del spawn. Pasó `./gradlew --offline build`.

## Rutinas y ficha familiar en el cliente

- Se abrió una copia de `New World (7)` en el cliente gráfico. La interacción de agacharse y hacer clic derecho con la mano vacía mostró la ficha familiar con sus controles. Durante el horario anterior al descanso adulto un niño caminó hasta su cama asignada y se acostó. El cliente salió por el menú y guardó el mundo.
- En el servidor integrado se aplicaron las seis escalas raciales sobre el mismo punto de primera aparición en la plaza. El servidor aceptó las seis al comprobar colisiones. Las rutas completas por los edificios siguen pendientes.

## Primeros oficios y patrulla

- El servidor dedicado verificó que el herrero conserva el carbón si faltan lingotes, fabrica un pico al consumir tres lingotes y un carbón, y respeta el tiempo entre fabricaciones.
- Se comprobó que el granjero deja intacto un cultivo fuera de su asignación, respeta `mobGriefing=false`, y con permiso recoge trigo maduro, guarda una unidad y replanta.
- Un guardia de la aldea recorrió la vía hacia su punto de patrulla y dañó a un zombi de prueba cercano con su espada. Se usaron copias temporales con el guardado de población existente.
- Pasó `./gradlew --offline build` con el código final. Los comprobadores temporales quedaron fuera del JAR.

## Verificación de las fases 3–6 con GameTest

Los casos están en `src/test/java/rpg/medievalrpg/gametest/PendingPhaseTests.java` y usan la plantilla `rpg_platform`. El conjunto de fuentes de prueba forma parte del mod solo en las ejecuciones de desarrollo. Los jugadores entran mediante `PlayerList.placeNewPlayer`, en modo supervivencia. Salir guarda sus datos con `PlayerList.remove`, y volver a entrar con el mismo perfil los carga de disco y dispara el evento de ingreso. La reaparición usa `PlayerList.respawn`. `./gradlew --offline runGameTestServer` superó los 5 casos obligatorios.

| Caso | Comprueba |
|---|---|
| `racialScaleSurvivesReconnectAndRespawn` | Hitbox de 1,2 y 1,5 bloques del enano más bajo y del más alto tras crear el personaje, reconectar y reaparecer. El duende cabe erguido en un túnel de 1 × 1; el enano y el humano vanilla no. |
| `dwarfVillagersAreBetweenTheirHeights` | Los aldeanos enanos miden entre 1,2 y 1,5 bloques, con las cinco estaturas, también los guardados con la escala anterior. |
| `rebirthScrollCancelSwapAndSingleUse` | Cancelar conserva el objeto y los puntos. Un token cancelado o repetido se ignora y cambiar el objeto en mano invalida la oferta. Confirmar consume un solo pergamino, devuelve los puntos y conserva nivel y XP. Sin inversiones no se abre oferta. |
| `coinPouchFlowsAndPersistence` | Ranura exclusiva, depósito y retirada con clic derecho, equipar y desequipar con Mayús+clic sin perder saldo. Retirada con **B**: correcta, con saldo insuficiente y con inventario lleno. Persistencia de la bolsa equipada al reconectar. |
| `coinPouchOnDeath` | Sin `keepInventory` cae una única bolsa con su saldo y no se conserva. Con `keepInventory` no cae y se conserva al reaparecer. |
| `trainingFromActionsPersists` | El enano gana 15 XP de minería con pico en mineral de hierro y 14 de tala con hacha en un tronco natural. Un tronco colocado por el jugador no da XP. Matar con espada un zombi de aparición natural da 10 XP de maestría. La XP persiste al reconectar y reaparecer. |

El golpe del caso de maestrías usa el mismo origen de daño `playerAttack` que un ataque cuerpo a cuerpo. Un jugador recién conectado tiene la barra de ataque vacía y su golpe no llegaba a matar al zombi.

El JAR no contiene clases ni plantillas de prueba.

## Aldea orgánica en una ladera costera

`OrganicVillageChecks` fallaba con «No layout on a coastal hillside». En el terreno de prueba, con una ensenada que ocupa cerca de un cuarto del distrito, la red inicial de 12 radios solo admitía 40 de las 49 parcelas. Quedaba terreno seco libre al este y al sur, pero ninguna calle llegaba hasta allí. Ahora `OrganicVillagePlan` hace crecer la red cuando una parcela no encuentra fachada. Traza una calle nueva desde la red existente hasta el punto alcanzable con más terreno seco libre alrededor, y admite hasta 16 extensiones. Las calles nuevas se apartan de las parcelas ya reservadas. Un trazado que antes se completaba no cambia, porque la extensión solo actúa donde antes el plano se descartaba.

- Con la semilla del caso de prueba, el trazado se completó con 6 extensiones. Superó las comprobaciones de solapamiento, terreno mojado, conexión de todas las calles con la plaza, pendiente máxima de un bloque, cobertura del suelo y repetibilidad.
- Un barrido temporal de 40 semillas sobre el mismo terreno completó 37 trazados con el generador nuevo y ninguno con el anterior. Los 37 cumplieron las mismas comprobaciones.
- Pasaron `./gradlew --offline build` y los 5 GameTests. No se generó un mundo real, porque el servidor dedicado requiere aceptar la EULA. Queda por comprobar en el cliente una aldea nueva junto a la costa.

### Revisión pendiente en el cliente

Estas comprobaciones requieren ver la pantalla o una conexión real:

1. Crear un enano, mirarlo en tercera persona frente a bloques y salir y volver a entrar. La cámara y el modelo deben mantener la escala.
2. Usar el pergamino y comprobar que el diálogo se cierra con Cancelar y con Confirmar y que el libro (**P**) refleja los puntos devueltos.
3. Arrastrar la bolsa a su ranura y abrir **B**. Comprobar el icono vacío de la ranura, el saldo mostrado y los mensajes de error.
4. Fase 7: configurar una URL HTTPS real en `villager_skins.json` y comprobar la descarga y el renderizado con dos clientes conectados al mismo servidor.

## Fase 11 — Comercio inicial

`./gradlew --offline build` y `./gradlew --offline runGameTestServer` pasaron con 9 casos obligatorios: los 5 de las fases 3 a 6 y 4 nuevos en `src/test/java/rpg/medievalrpg/npc/NpcTradeTests.java`.

| Caso | Comprueba |
|---|---|
| `walletPaysFromPouchThenCoinsWithChange` | Con 50 cobres en la bolsa y una plata física, un pago de 120 gasta la bolsa y la plata, devuelve 30 de cambio a la bolsa y entrega el producto. Un pago por encima de los fondos se rechaza sin cambios. |
| `walletRejectsWhenChangeDoesNotFit` | Con el inventario lleno, pagar un cobre con una moneda de oro se rechaza porque el cambio no cabe, y no se pierde ni se crea nada. Con espacio, el cambio vale exactamente 9 999 cobres. |
| `smithSellsStockAndBuysMaterials` | Capital y existencias iniciales al abrir la tienda. La compra mueve el pico y el dinero. Un token repetido y las existencias agotadas no comercian. La venta de 5 lingotes paga 100 cobres, se respeta el límite de compra y se rechazan lingotes renombrados. Fuera de alcance no hay operación, y el capital queda en el guardado. |
| `tailorSewsPouchesFromMaterials` | El sastre necesita un cuero y dos hilos junto al barril, cose una bolsa y respeta el tiempo de espera entre trabajos. |

### Mercancías exclusivas y accesorios

`./gradlew --offline build` y `./gradlew --offline runGameTestServer` pasaron con 14 casos obligatorios. `smithSellsStockAndBuysMaterials` ahora compra el kit de reparación, y `coinPouchFlowsAndPersistence` localiza la ranura de la bolsa por su tipo. Los casos nuevos están en `src/test/java/rpg/medievalrpg/npc/ExclusiveGoodsTests.java`:

| Caso | Comprueba |
|---|---|
| `exclusiveGoodsHaveNoRecipeAndAreSold` | Ninguna mercancía exclusiva tiene receta, todas las vende algún oficio, el catálogo predeterminado es válido y el gremio cobra 1 000 cobres por el pergamino. |
| `guildAndInnProduceFromInputs` | El maestro del gremio no escribe un pergamino con materiales insuficientes y sí con 3 papeles y 2 lapislázulis, que se consumen. El tabernero cocina un estofado y respeta la espera. |
| `smithGoodsSharpenAndRepair` | El kit repara un 25 % y se gasta. La piedra afila la espada, y un golpe afilado hace más de un punto extra de daño que uno sin afilar. |
| `farmGoodsHealAndPlant` | La ración cura al instante y las semillas mejoradas plantan el cultivo mejorado. |
| `cloakWornInBackSlotGivesSpeed` | La ranura de espalda rechaza una espada. Mayús + clic equipa y quita la capa, y la bonificación de velocidad aparece y desaparece con ella. |

### Tiendas reconocibles y trabajadores en su edificio

16 casos obligatorios pasan. Los nuevos están en `src/test/java/rpg/medievalrpg/npc/WorkerHomeTests.java`:

| Caso | Comprueba |
|---|---|
| `workersStayInsideTheirPlot` | Se cancela un paseo fuera de la parcela, se mantiene uno dentro, un herrero fuera vuelve a su puesto, el guardia no queda confinado y la parcela se guarda. |
| `shopsHaveSignAndBanner` | La taberna recibe un cartel encerado y luminoso con su nombre traducible y un estandarte con emblema. Una vivienda no recibe nada. |

### Edificios más completos

17 casos obligatorios pasan. `TemplateFurnishingTests.serviceBuildingsAreFurnished` coloca las plantillas reales de CTOV de los ocho edificios de servicio y la casa señorial sobre la zona de prueba. Comprueba que se sustituyen 8 bloques en el almacén y 1 en la taberna y el cuartel, que ningún otro edificio cambia, que al menos 5 trabajadores tienen cama dentro de su parcela y que la casa señorial tiene cabeceras de cama donde se asigna a la familia. Resultado: cama en herrería, taberna, gremio, ayuntamiento y almacén. La granja y la sastrería no tienen sitio. `OrganicVillageChecks` comprueba que la ladera costera conserva sus 49 edificios con como mucho tres casas señoriales, y que en terreno llano aparece al menos una.

### Aldea más natural

18 casos obligatorios pasan. `buildingsSitAtTheirStreetJigsaw` lee el NBT de CTOV de cada plantilla y comprueba que la elevación del edificio es igual a 1 menos la capa del conector de calle. `OrganicVillageChecks` comprueba en la ladera costera y en terreno llano que ninguna decoración pisa calles, edificios u otras decoraciones, que hay al menos 6 farolas y exactamente un pozo o fuente, y que se mantienen los 49 edificios conectados. `./gradlew villagePreview` genera planos de seis aldeas de ejemplo para revisarlos a ojo.

### Menos muros de tierra en ladera

22 casos obligatorios pasan. `OrganicVillageChecks` genera una aldea en las colinas escarpadas de `VillagePreview.mountains`. Exige los 49 edificios y como máximo 150 escalones de dos bloques o más entre columnas vecinas una vez nivelado el terreno; en la práctica quedan entre 74 y 105 según la semilla, frente a unos 390 antes. La comprobación de altura de las parcelas admite ahora recortes de hasta 6 bloques.

No probado: el aspecto de los muros de contención de piedra en un mundo real.

### Terreno en pendiente alrededor de los edificios

22 casos obligatorios pasan. `RoadTests.plotsSitOnSlopesNotPillars` comprueba que alrededor de una parcela 10 bloques por encima del terreno el talud baja un bloque por cada bloque de distancia, que la parcela y el terreno más allá de 8 bloques no se tocan, y que alrededor de una parcela excavada en una colina el terreno vuelve a subir en escalones.

No probado: el aspecto en un mundo real, en especial donde los taludes de dos parcelas vecinas o de una parcela y una calle se cruzan.

### Edificios tudor y suizos

21 casos obligatorios pasan con Towns and Towers 1.13.11 y Cristel Lib 3.1.7 en `run/mods`. `townsAndTowersTemplatesMatch` coloca cada plantilla nueva y comprueba que existe, que su tamaño es el registrado, que hay un conector de calle en la entrada con la orientación correcta, que las camas de las viviendas son cabeceras de cama, que cada oficio tiene su estación y que existe su lista de procesadores. `OrganicVillageChecks` comprueba que todos los edificios son de Towns and Towers, que en terreno llano aparecen al menos 8 casas distintas y que salen los dos estilos.

No probado: la aldea construida en un mundo real con estos edificios (letreros junto a las fachadas nuevas, camas añadidas en casas de una cama y granjero con un campo pequeño).

### Caminos en terreno montañoso

20 casos obligatorios pasan. `RoadTests.roadsidesSlopeInsteadOfWalls` comprueba que junto a una calle que atraviesa una loma la diferencia de altura no supera la distancia, que no se tocan edificios, la propia calle ni el terreno más allá del arcén, y que un terraplén baja en rampa. `RoadTests.pavingHasSlabsAndBlendsToEarth` comprueba las losas de cada pavimento y que no hay tierra en el centro ni adoquín en las afueras. `OrganicVillageChecks` admite ahora calles hasta 2 bloques por debajo del terreno. `villagePreview` informa del corte y relleno de las calles. En el terreno escarpado de ejemplo, los tramos con más de 3 bloques bajaron de 172–193 a 92–101.

No probado: la aldea construida en un mundo real (orientación de las farolas, pozo y jardines en el terreno, aspecto de las calles diagonales).

No probado: el aspecto de las casas señoriales en una aldea real, ni que los trabajadores lleguen a dormir en su cama durante una noche en el cliente.

No probado: que el cartel y el estandarte encuentren sitio libre en cada plantilla de CTOV de una aldea real, y el comportamiento de los trabajadores durante una noche completa en el cliente.

No probado: el crecimiento acelerado del trigo mejorado (aleatorio), la ranura `back` con Curios instalado y el aspecto de las texturas y de la ranura en el cliente.

Pendiente en el cliente: abrir la tienda de los tres oficios en una aldea nueva, comprar la bolsa con monedas físicas, comprobar el cambio y revisar el aspecto de la pantalla en español e inglés y con distintas escalas de interfaz.

## Interfaz medieval

`./gradlew --offline build` termina bien. `FoundationChecks` comprueba ahora que los 12 sprites de `MedievalGui.SPRITES` existen y que el tamaño declarado en cada `.mcmeta` coincide con el de la imagen. `./gradlew --offline runGameTestServer`: 22 casos obligatorios pasan. Las maquetas de los tres estilos y los sprites ampliados se revisaron como imágenes generadas con `tools/gui_art.py` (en `build/gui-mockups/`).

No probado en el cliente: el aspecto de las pantallas nuevas (carta de personaje, libro del personaje, comercio, bolsa, árbol genealógico y Renacimiento), el HUD y las ranuras del inventario. Hay que revisar que no se solapen textos con escalas de interfaz 2, 3 y 4 y en español e inglés, que la cinta del título no se recorte en ventanas pequeñas, que la tienda se desplace con la rueda cuando un oficio vende 8 artículos y que los tooltips cambien de color solo en las pantallas del mod.


## Roles y rutina de los aldeanos

`./gradlew --offline build` termina bien, con `foundationChecks`. `./gradlew --offline runGameTestServer`: 25 casos obligatorios pasan. Los nuevos están en `src/test/java/rpg/medievalrpg/npc/VillagerRoleTests.java`:

| Caso | Comprueba |
|---|---|
| `residentsIgnoreJobBlocks` | Junto a un compostador y un atril, en 300 ticks, ni un vecino sin profesión ni un herrero del asentamiento reclaman un bloque de trabajo. El vecino sigue sin profesión y el herrero conserva la suya sin mesa de herrería. Como control, un aldeano vanilla en la misma situación pierde la profesión. |
| `apprenticesSucceedTheirParents` | Un trabajador puede casarse con un vecino, dos trabajadores no, y dos vecinos a 200 bloques tampoco. El hijo hereda el oficio del trabajador. Al morir el herrero, el aprendiz adulto se muda a la herrería con su parcela y su cama, y el puesto deja de estar vacante. Una granja sin aprendiz la ocupa el vecino sin oficio. Ni el niño aprendiz ni otros vecinos cambian de rol. El oficio se guarda y se carga, y un guardado anterior sin él toma el rol del trabajador. |
| `neighboursStayHomeAndRunErrands` | Con 400 vecinos, cada uno hace como mucho un recado al día, siempre de día y a un comercio. A mediodía está fuera entre el 2 % y el 25 %, más curiosos que reservados. Se cancela un paseo a 30 bloques de casa, se respeta uno alrededor de la casa y no se retiene a quien hace un recado. Pareja e hijos cuentan como familia y los desconocidos no. Solo algunas parejas de desconocidos se tratan en un día dado. |

No probado en el cliente: una aldea durante un día completo (vecinos dentro de casa y en el jardín, recados que entran en los comercios y la vuelta a casa), la sucesión con entidades cargadas tras la muerte de un trabajador (mudanza, cama y cambio de aspecto) y la carga de un mundo existente cuyos vecinos tenían profesión.

## Fase 11 — Servicios y economía de la aldea

`./gradlew --offline build` termina bien y `./gradlew --offline runGameTestServer` pasa los 50 casos obligatorios. Los nuevos están en `src/test/java/rpg/medievalrpg/npc/EconomyTests.java`:

| Caso | Comprueba |
|---|---|
| `servicesRepairHealAndLodge` | La reparación de un pico a media vida cuesta 5 décimas y lo deja nuevo; no se repara dos veces. No se cobra curar a quien está sano; con veneno y poca salud, la cura lo arregla. La habitación llena el hambre y fija la reaparición en el tabernero. El total cobrado es exacto, y sin dinero no se presta el servicio. |
| `pricesFollowSupplyAndDemand` | Precio normal con la existencia habitual, +25 % con escasez, −10 % con exceso; compra a precio entero con poco almacenado y a mitad de precio con el límite lleno. |
| `storehouseCarriesSurplusToWorkshops` | Con 30 de trigo en la granja, el almacén se lleva el sobrante (la granja se queda 12), la taberna recibe los 8 que necesita y el almacén guarda el resto. La suma de capitales no cambia y la granja cobra. |

No probado en el cliente: la pestaña «Servicios» y sus textos, la recogida de monedas a la bolsa y el reparto del almacén en una aldea real durante un día.

## Contenido y sistemas sin arte

`./gradlew --offline build` termina bien. `FoundationChecks` exige ahora 200 habilidades, 20 por clase con 10 activas, y comprueba que, sin puntos invertidos, cada combinación de raza y clase puede pagar todas las activas de su clase. Esa comprobación bajó el coste de siete habilidades nuevas que superaban el mínimo (por ejemplo, la Lluvia de flechas de un arquero, que necesita 19 de estamina). `./gradlew --offline runGameTestServer` pasa los 66 casos obligatorios. Los nuevos son:

| Caso | Comprueba |
|---|---|
| `professionPerksScaleWithRank` (`ContentTests`) | La velocidad de picar, el botín extra y la durabilidad de lo fabricado crecen con el rango, también en una mesa de trabajo real. |
| `transportParcelDeliveredAndPaid`, `escortAndLostKeepsake`, `errandCatalogVersionTwoGainsNewErrands` (`ErrandTests`) | Entregar un paquete, escoltar a un vecino, recuperar un objeto perdido y migrar `errands.json` de la versión 2 a la 3. |
| `crimesAlertGuardsAndFinesClearThem` (`VillageSystemsTests`) | La agresión y el vandalismo suman notoriedad, los guardias reciben el aviso y la multa lo borra todo. |
| `workersLodgeAtTheInnAndTheStorekeeperWalks` | Los trabajadores sin cama duermen en la posada y el porteador recorre los talleres a pie. |
| `schoolLunchAndFeast` | Lecciones de los niños, comida en la posada y fiesta del séptimo día. |
| `caravanTradesWithAnotherVillage` | La caravana carga solo el excedente, tarda según la distancia, ofrece la escolta, vende, compra lo que les falta a los talleres y vuelve con mercancía y dinero. |
| `themedGuildsPostTheirOwnContractsAndGivePerks` (`GuildTests`) | El herrero publica contratos del gremio de herreros, que exigen ser miembro de ese gremio. Las ventajas de precio y de recarga corresponden al rango. |
| `sharedHuntsSplitTheWork` | Un segundo miembro se une a una cacería compartida, puede entregarla y los dos reciben la reputación. |
| `guildCatalogVersionOneGainsThemedContracts` | Migración de `guilds.json` de la versión 1 a la 2 con copia de seguridad. |

No probado en el cliente:

- El texto de las habilidades nuevas y sus iconos (objetos vanilla).
- El nombre del gremio temático en el diario y el contador de grupo.
- El refugio de los vecinos durante una alerta.
- La búsqueda de la aldea de destino de las caravanas en semillas reales.

## Revisión y pulido

`./gradlew --offline build` termina bien. `FoundationChecks` exige ahora 100 habilidades, 10 por clase, con sus traducciones, y escribe y relee los catálogos por defecto de `guilds.json`, `errands.json`, `trade.json`, `professions.json` y `xp_sources.json`: así se detectó que el `guilds.json` por defecto no se podía escribir. `./gradlew --offline runGameTestServer` pasa los 55 casos obligatorios. Nuevo en `SkillTests`:

- `everySkillIsWiredAndUsable`: para las 100 habilidades comprueba que existen el icono, el efecto, el atributo y el objetivo de la misión; con un jugador de cada clase que las tiene todas, que cada pasiva de atributo pone su modificador y que cada activa surte efecto con un zombi delante.

Se comprobó además que, sin puntos invertidos y con cualquier raza, el maná y la estamina máximos de cada clase alcanzan para el coste de sus habilidades (la más justa es la Imposición de manos de un paladín orco: 16 de 16).

No probado en el cliente: los efectos, iconos, textos y misiones de las 40 habilidades nuevas.

## Fase 14 — Pruebas finales

`./gradlew --offline build` termina bien (incluye `FoundationChecks`, que ahora exige 60 habilidades, 6 por clase, con sus traducciones). Las repeticiones de `./gradlew --offline runGameTestServer` destaparon dos fallos intermitentes de tests anteriores, no del juego:

- `smithGoodsSharpenAndRepair` comparaba un golpe afilado con uno sin afilar, y a veces el segundo salía crítico RPG (los críticos son aleatorios). Ahora toma el mínimo de cinco golpes de cada tipo.
- `classQuestUnlocksAndUsesSkill` («power strike did not work on a zombie in front») hacía aparecer el zombi objetivo como aparición natural, que a veces da un zombi bebé o un jinete de gallina, más bajo de lo que apunta el golpe. Ahora el test lo fuerza a adulto y sin montura. Este es el fallo que ya se veía en la fase 12.

Tras las dos correcciones, 14 ejecuciones seguidas pasaron los 54 casos obligatorios.

No probado en el cliente: las habilidades nuevas (efectos, iconos, textos y misiones), las dos opciones de marcas y, en general, todas las pantallas nuevas de las fases 11 a 13.

## Fase 13 — Gremios y contratos

`runGameTestServer` pasa los 54 casos obligatorios. Nuevos en `src/test/java/rpg/medievalrpg/npc/GuildTests.java`:

| Caso | Comprueba |
|---|---|
| `contractsNeedMembershipAndRankAndGiveReputation` | Los contratos apartan su recompensa de la tesorería y duran 2 horas. Un no miembro no acepta. Inscribirse dos veces falla, y el rango E no acepta un contrato D pero sí uno E. Entregarlo paga y da 10 de reputación. El maestro muestra el «!» azul. Con 55 de reputación (rango D) se acepta el contrato D. Al darse de baja se pierde la reputación. |
| `contractPassesToSuccessorAndExpiresIntoTreasury` | Al morir el maestro, el sucesor se queda el contrato. Al caducar, la recompensa vuelve a la tesorería, y el gremio publica otro. |

No probado en el cliente: la pantalla del tablero (cabecera, botones, filtro y rangos entre corchetes), el botón de misiones de clase y el «!» azul.

## Fase 12 — Exploración, visitas y minimapa

`runGameTestServer` pasa los 52 casos obligatorios. Los de los encargos eligen ahora el tipo con un filtro, porque cada oficio puede sacar también exploraciones y visitas. Nuevos en `ErrandTests`:

| Caso | Comprueba |
|---|---|
| `visitErrandLeadsToARelative` | La visita lleva al familiar, el mapa muestra a la persona, llegar junto a ella lo deja listo, el mapa pasa a señalar al que lo encargó y la entrega paga. |
| `exploreErrandAndDeadPersonFails` | La patrulla sortea un lugar a 80–160 bloques, el mapa lo muestra y llegar a él cuenta. Una visita fracasa cuando muere la persona que había que ver. |

No probado en el cliente: los waypoints en Xaero's Minimap y en el mapa del mundo, y los títulos nuevos en el diario.

## Fase 12 — Encargos

`./gradlew --offline build` termina bien. `./gradlew --offline runGameTestServer` pasó tres veces seguidas con 47 casos obligatorios. Los nuevos están en `src/test/java/rpg/medievalrpg/npc/ErrandTests.java`:

| Caso | Comprueba |
|---|---|
| `errandOfferedAcceptedAndDelivered` | El herrero ofrece un encargo de entrega y aparta la recompensa de su capital, y no ofrece un segundo. No se puede entregar sin aceptar, y un segundo jugador no puede aceptar uno ya aceptado. El jugador ve la marca. Sin los objetos no se entrega. Con ellos pasa a `READY_TO_TURN_IN`, y al entregar se quitan exactamente las unidades pedidas, se paga la recompensa una sola vez y el herrero guarda los objetos. |
| `unacceptedOfferExpiresAndRefunds` | La oferta dura 30 minutos de reloj activo: sigue abierta un tick antes, caduca al llegar y devuelve la recompensa al capital. |
| `huntErrandCountsKillsAndGiverDeathFails` | El guardia pide una caza. Las muertes causadas por el jugador cuentan hasta `READY_TO_TURN_IN`, y la entrega paga. Un segundo encargo fracasa al morir el guardia. |

Los tests fijan la amistad en 30, porque la actitud innata sale de los UUID aleatorios y un resultado hostil rechazaría el encargo. En una de las ejecuciones previas falló una vez `classQuestUnlocksAndUsesSkill` («power strike did not work on a zombie in front»). Ese test no usa los encargos y pasó en las tres ejecuciones siguientes, así que parece un fallo intermitente que ya existía.

No probado en el cliente: el botón «Encargo» de la conversación, la ventana y el diario (tecla J), las marcas «!» y «?» sobre los aldeanos y los textos en los dos idiomas. Para probarlo rápido: `/rpg errands round` cerca de una aldea, hablar con el aldeano que tenga el «!» y consultar el estado con `/rpg errands list`.

## Pueblos con nombre y cartel de bienvenida

`./gradlew --offline build` termina bien y `./gradlew --offline runGameTestServer` pasa los 68 casos obligatorios. Nuevos en `src/test/java/rpg/medievalrpg/village/VillageNameTests.java`:

| Caso | Comprueba |
|---|---|
| `namesAreWellFormedAndPlenty` | Las listas dan más de 100 000 nombres posibles. Las uniones siguen la ortografía (Villarrubia, Villalta, Torreonsalado, Peñafría) y la coletilla no repite el nombre. En 1000 sorteos sueltos salen al menos 920 nombres distintos. |
| `eachVillageKeepsItsOwnName` | 3000 pueblos reciben 3000 nombres distintos sin recurrir a numerar. Un pueblo conserva su nombre aunque cambie la semilla, los nombres sobreviven a guardar y cargar, y un pueblo nuevo tras recargar no toma uno usado. El área del pueblo y el margen para darlo por abandonado. |

No probado en el cliente: el aspecto del cartel (pergamino, fundido, tamaño del nombre en distintas escalas de GUI), que salga al aparecer en la aldea inicial tras la pantalla de creación de personaje y al entrar caminando en una aldea vanilla, y la opción para desactivarlo.

## Aldeas y modelos por raza

`./gradlew --offline build` termina bien y `./gradlew --offline runGameTestServer` pasa los 80 casos obligatorios. Nuevos en `src/test/java/rpg/medievalrpg/village/SettlementTests.java` y `ProceduralBuildTests.java`:

| Caso | Comprueba |
|---|---|
| `everyRaceHasACultureAndHabitat` | Goblins y gigantes son razas, el goblin cabe en un túnel de un bloque y el gigante es más alto que una puerta. Cada raza tiene cultura y los hábitats de humanos, elfos, enanos, goblins y gigantes. |
| `registryKeepsVillagesByRace` | El registro guarda una aldea enana con su hábitat, su distrito bajo tierra y sus granjas, la registra como inicial de su raza, la encuentra por posición, sobrevive a guardar y cargar, y la aldea tiene nombre propio. |
| `residentsTakeTheVillageRace` | Los vecinos nacen con la raza de su aldea. |
| `aHomeHasADoorTwoBedsAndAChest` | Una casa procedural tiene puerta, la entrada despejada, dos camas dentro y un cofre. |
| `aWorkshopGetsItsStationBlock` | La herrería trabaja en una mesa de herrería y el herrero duerme allí. Todos los oficios tienen bloque de trabajo. |
| `everyHabitatHasAStyleAndVillagesHaveTheirServices` | Cada hábitat tiene estilo, las aldeas de los dos tamaños tienen mercado, herrería, posada, gremio, granja y casas, la inicial es mayor y los gigantes tienen puertas y salas más altas. |
| `worldVillageSpotsAreFixedAndInsideTheirCell` | Cada celda del mundo tiene siempre el mismo punto, dentro de la celda con su margen, distinto del de las demás y dependiente de la semilla. |

### Servidor de prueba

`./gradlew --offline runTrialServer` arranca un servidor dedicado en `run-trial/` (RCON en el puerto 25599). Con `/rpg settlements build <raza>` y `/rpg settlements starter <raza>` se construyeron en mundos nuevos aldeas de las ocho culturas: la inicial humana (49 parcelas, 86 vecinos), la enana (29 edificios, 50 vecinos), la élfica, la orca y la goblin (37 edificios y 66 vecinos cada una) y la de gigantes (16 de 17 edificios, 25 vecinos), y aldeas medianas élficas, orcas, de hombres bestia, goblins, de elfos oscuros, enanas y de gigantes (en una cumbre a la altura 169), cada una con 10–16 edificios y 14–25 vecinos. Con los caminos rectos a la plaza, las aldeas de superficie no pasaban de 15 edificios; con las calles en anillo caben los 37 de una inicial. Se revisaron cortes del mundo guardado: salas, galerías, túneles, la escalera en espiral y la disposición de casas y caminos.

### Apariencia del personaje

`FoundationChecks` comprueba que la apariencia (colores RGB, elecciones, complexión y estatura) sobrevive al guardado del perfil y a los paquetes `Create` y `Status`, que un personaje guardado sin apariencia carga la de por defecto, que se rechazan una elección, un color y una complexión fuera de rango y que la apariencia al azar de un aldeano es estable. Las 75 GameTests pasan. El generador compone en Python las mismas texturas que `RaceTextures` y dibuja en las vistas previas (`art/blockbench/previews/<raza>.png` y `<raza>_heads.png`) los once atuendos de frente y de espalda y cada peinado, barba, nariz, oreja, accesorio y sello de la cara.

Comprobado en el cliente con `DevShots`: las pestañas Pelo (humano druida), Cara (enano paladín) y Cuerpo con el selector de color abierto (goblin hechicero) se ven bien a 1600×900. La barba se ve sólida desde atrás. No probado: hacer clic y arrastrar en el selector, la rueda del ratón, el aspecto en el mundo (jugadores y aldeanos con complexión y estatura) y otros jugadores en multijugador.

No probado en el cliente: los modelos de las razas (animación al andar y agacharse, armadura, objetos en la mano, brazo en primera persona y otros jugadores en multijugador), recorrer las aldeas de cada raza y aparecer en la aldea inicial de una raza no humana tras crear el personaje. Para probarlo: `./gradlew --offline runClient -PquickPlay=<mundo>`.

### Razas con cultura propia

Comprobado en el cliente con `DevShots`:
- **Armadura:** con `MEDIEVALRPG_DEVWORLD`, un caballero humano y un caballero goblin con armadura de hierro completa. Las piezas se ajustan al cuerpo (el casco del goblin, a su cabeza grande), ninguna hombrera atraviesa el peto y el casco se oculta con su botón.
- **Aldeas:** con `MEDIEVALRPG_DEVVILLAGE=<raza>[,<raza>…]` y `-PquickPlay=<mundo>`, el cliente construye una aldea de cada raza, visita sus mejores vistas (`DevViews`), guarda `shot_<n>_<raza>_<vista>.png` y se cierra. `-PgameDir=<carpeta>` usa otra carpeta de juego.
  - Superficie: campamento orco con tiendas, chozas cónicas y casas de tejado plano; arboleda élfica con cúpulas de hojas y tejados de abedul; chozas de paja de los hombres bestia; salones, torre y casas de madera de los gigantes en una cumbre nevada.
  - Bajo tierra: una gran caverna abierta por aldea. Enanos con río de lava y casas de piedra y cobre; goblins con casas de seta y de paja; elfos oscuros con cristales, agua y hongos gigantes.
  - Luz: en cada vista, el registro `DevShots light` cuenta las lámparas que no iluminan el aire de al lado, en el servidor y en el cliente. Debe tender a 0 en ambos.

No probado en el cliente:
- el botón de ocultar armadura en multijugador;
- la voz de cada raza escuchada en el juego.


## Capital del mundo

- GameTests: 83 superadas, con las tres de `CapitalTests` (guardado, límites de la Torre y casas de dos plantas). `./gradlew --offline build foundationChecks` pasó.
- Cliente integrado: la capital se construyó por comando y también sola en un mundo recién empezado. La obra dura entre 15 y 40 s desde que empieza a cargar su terreno, sin avisos de servidor sobrecargado en la prueba por comando.
- Reanudación simulada: con el sitio guardado pero sin la capital registrada, el arranque la volvió a construir sobre lo que había.
- Paseo en supervivencia hacia la puerta de la Torre: el jugador no pasó de 17 bloques del centro, recibió los tres avisos, sumó notoriedad y los guardias lo atacaron.
- Pendiente: probar en partida la entrada con élitros, perlas y túneles (solo comprobada como límite geométrico) y con varios jugadores.

## El rey de la Torre

- GameTests: 95 superadas, con las diez de `RoyalTests`: salvoconducto (rango, ley, entrega, dos jugadores sin mezclarse, salir y volver a entrar), guardado del estado y del rey, estatura frente a cada raza, sala construida dos veces sin cambios y camino desde la escalera hasta el rey, duelo ganado por daño y por tiempo, duelo perdido sin muertes y por abandono, castigo por atacar al rey, misiones con confianza hasta la habilidad definitiva y las diez definitivas en uso. `./gradlew foundationChecks` pasó.
- Las GameTests de aldeas necesitan en `run/mods` los jars de ChoiceTheorem's Overhauled Village y Lithostitched; sin ellos fallan `buildingssitattheirstreetjigsaw` y `servicebuildingsarefurnished`.
- Cliente integrado: `DevKing` (código de prueba, no va en el JAR) recorre a pie y en supervivencia el camino entero, guarda capturas `king_*.png` y cierra el juego:

```sh
MEDIEVALRPG_DEVKING=1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0 -PwindowSize=1280x720
```

  - En una capital recién construida, la sala se hizo sola y apareció el rey (un gigante). Al volver a abrir el mundo seguía siendo el mismo y solo había uno.
  - Sin salvoconducto, el jugador no pasó de 18 bloques del centro. Con él subió a pie los 83 bloques de escalera en 44 s, saltando algún peldaño, y llegó andando al trono.
  - Duelo ganado por daño, una entrega cumplida, «El juramento de la corona» entregado, la habilidad definitiva usada y su recarga a la vista junto a la barra rápida. Para abreviar, el nivel, la confianza y los enemigos del juramento se dieron con comandos y código de prueba, y el jugador llevaba Resistencia en el duelo.
  - Revisadas en español la pantalla del rey, la del salvoconducto, el diálogo del maestro del gremio y la pestaña Habilidades.
- Con `MEDIEVALRPG_DEVKING=audience` se salta la subida y empieza en la sala.
- Pendiente: la dificultad real del duelo sin Resistencia y con cada clase, dos jugadores a la vez, una capital construida con una versión anterior del mod (sigue el mismo camino que una nueva, pero no se ha abierto un mundo así) y las pantallas en inglés.

## Lugar de inicio

- GameTests: 85 superadas, con las dos de `StartPlaceTests` (suelo firme para un gigante y distancia al punto de aparición del mundo).
- Cliente integrado, en mundos sin explorar: elfo y enano en la capital, gigante en un lugar al azar y humano en su pueblo. Con el inicio al azar no se creó ninguna aldea. En la capital y en el pueblo, al morir se reaparece en el lugar elegido.
- Pendiente: servidor dedicado con varios jugadores que eligen lugares distintos a la vez.

## Rendimiento en la capital

`DevBench` (código de prueba, no va en el JAR) mide desde puntos fijos los fotogramas por segundo, la CPU del hilo de dibujo, los aldeanos dibujados y el tick del servidor. Escribe `bench_{etiqueta}.txt` y un perfil JFR en la carpeta del juego y cierra el juego. Necesita `enableVsync:false` y `maxFps:260` en `options.txt`:

```sh
MEDIEVALRPG_BENCH=etiqueta ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0 -PwindowSize=1600x900
```

Con `MEDIEVALRPG_BENCH_STAY=1` el personaje se queda donde estaba guardado, y con `MEDIEVALRPG_BENCH_ARRIVE=1` además mide desde el primer instante. Para leer el perfil usa `jfr print` en flujo: volcarlo entero a JSON agota la memoria. Una GPU en ahorro de energía aparece al 100 % sin estar cargada: compara la columna `cpu`.

`MEDIEVALRPG_BENCH_JFR=0` mide sin perfil, que frena los primeros segundos. Si el juego no encuentra el contador de la GPU, el informe dice que no hay datos en vez de 0 %. `bench_{etiqueta}_ticks.csv` guarda la duración de cada tick.

Hay tres medidores más, también de prueba:

- `MEDIEVALRPG_BENCH_EDITOR=etiqueta` (cliente): arrastra colores en el editor y cuenta texturas y claves de dibujo en `editor_{etiqueta}.txt`.
- `MEDIEVALRPG_DEVSIDES=1` (cliente, en un mundo con capital): compara píxel a píxel la imagen con y sin los lados ocultos en 16 vistas y cronometra el dibujo de entidades alternando un fotograma de cada.
- `MEDIEVALRPG_BENCH_GUARDS=gnome` (`runTrialServer`): construye la aldea inicial de esa raza, sigue a sus guardias tres minutos de ronda y da diez alarmas dentro de sus casas. Las líneas `GUARDS` del registro dicen cuánto anduvieron, cuánto estuvieron quietos, si murió alguno y cuánto tardaron en llegar. En la misma aldea gnoma, antes del arreglo acudían a 2 de 10 alarmas y ahora a 10 de 10.
- `MEDIEVALRPG_BENCH_VILLAGES=etiqueta` (`runTrialServer`): construye una aldea por raza y la capital y escribe en `villages_{etiqueta}.txt` una huella de sus bloques y la duración de los ticks. El terreno natural no se decora igual dos veces: para comparar huellas, genera antes el mundo con `MEDIEVALRPG_BENCH_LAND=x,z;x,z…` y usa una copia en cada versión.

Con `MEDIEVALRPG_BENCH_STARTERS=giant,elf…`, además de la etiqueta, el servidor prepara las aldeas iniciales de esas razas por el mismo camino que un personaje nuevo. `-PtrialDir=carpeta` usa otra carpeta de servidor, para probar cada semilla en la suya. Probado con las ocho razas en las semillas 11, 22, 33 y 6504: las 32 aldeas se crean. El gigante tarda entre 20 y 90 segundos con varios servidores a la vez; casi todo es generar terreno.

### Resultados del informe del commit 7c6700a

En un Ryzen 7 5700G con una RX 580, no en el equipo del informe. Había otros programas abiertos y los fps variaron hasta el doble entre ejecuciones iguales, así que solo valen las comparaciones alternadas o hechas en la misma partida.

| Medida | Antes | Después |
|---|---|---|
| Texturas tras cinco arrastres en el editor | 3240 (810 MiB) | 20 (5 MiB) |
| CPU del dibujo de entidades (misma escena, dos partidas) | 1,057 y 1,483 ms | 0,970 y 1,399 ms |
| Tick medio en la capital (tres parejas alternadas) | 12,98 / 12,84 / 16,93 ms | 12,48 / 11,17 / 15,23 ms |
| Peor tick al buscar y construir: orcos | 841 ms | 64 ms |
| Peor tick: elfos | 821 ms | 106 ms |
| Peor tick: humanos | 1204 ms | 60 ms |
| Peor tick: enanos | 628 ms | 106 ms |
| Peor tick: gigantes | 413 ms | 265 ms |
| Peor tick en un mundo nuevo antes de la capital | 528 ms | 138 ms |

Los fps de la ruta por la capital no cambian de forma medible en este equipo. La entrada a un mundo nuevo tarda lo mismo: casi todo es generar los chunks de la capital (11–14 s).

**Aviso `Detected setBlock in a far chunk`:** sale igual (179 veces, todas de `towns_and_towers:village_swamp`, semilla 6504) en un servidor con solo Towns and Towers y Cristel Lib, sin código de este mod. Es un problema de esa estructura.

`BakedPartsChecks`, dentro de `foundationChecks`, compara vértice a vértice el dibujo optimizado con el del juego en todos los modelos y atuendos.

## Animaciones de las razas

- `./gradlew foundationChecks` (`MotionChecks`): en los 20 modelos, pies alternos, codos y rodillas que doblan hacia su lado, suelas que no se hunden, caminar y correr distintos, golpes que mueven el codo, combos, paso a la faena continua y vuelta, manos que siguen el objeto, jugadores que alternan dos golpes y puños en primera persona que van izquierda y derecha, sin saltos y de vuelta al reposo. En los tajos en primera persona, solos y encadenados: que no salten, no salgan de la vista, crucen la pantalla y peguen con el filo. `LentChecks` comprueba en todos los modelos que un movimiento de otro mod conserva adónde apunta el arma, dobla codos y rodillas hacia su lado y deja los pies en el suelo.
- `./gradlew motionPreview` dibuja las posturas sin abrir el juego en `build/motion-preview/*.png`. Con `-Ponly=gaits` (`front`, `moves`, `idles`, `other`, `close:<modelo>`) hace solo una hoja y con `-PpreviewScale=2` la agranda.
- `DevMotion` (código de prueba, no va en el JAR) crea un mundo plano, pone en fila a un jugador de cada raza y saca capturas `motion_*.png` caminando, corriendo, con espada, con hacha y con los puños, y luego los golpes en primera persona y al jugador real andando y corriendo:

```
MEDIEVALRPG_DEVSHOTS=human MEDIEVALRPG_DEVCONFIRM=1 MEDIEVALRPG_DEVANGLES=0 MEDIEVALRPG_DEVMOTION=1 ./gradlew runClient -PgameDir=run-shots -PwindowSize=1600x900
```

  Las tres primeras variables aceptan solas la pantalla de creación. En vez de `1`, `MEDIEVALRPG_DEVMOTION` admite el principio del nombre de las escenas (`walk`, `sword`, `in_`), varios separados por comas. Los mundos `motion*` que deja en `run-shots/saves` se pueden borrar.
- Para las armas: `arms` (ocho armas a la vez, de lado, de frente y corriendo), `armsgame` (lo mismo con el muñeco de Minecraft, para comparar), `each` (la misma arma en ocho razas), `bc_` (el jugador real con los ataques de Better Combat, por fuera, por dentro y zurdo) y `film_` (la primera persona como película, tres fotos por tick, con la raza o con `game`, el modelo de Minecraft). Con `-PonlyRequired` salen los golpes del mod.
- La escena `sizes` pone tres enanos (el más bajo, el medio y el más alto) con otras razas ante una pared con una franja por bloque.
- Revisado así en el cliente: marcha, carrera y golpes de las ocho razas en ambos sexos, con armadura de hierro, y los golpes en primera persona de humano, orco, duende y gigante. Sin revisar en el cliente, solo en `motionPreview`: nadar, montar, trepar, planear, arco, ballesta y escudo. Tampoco se ha probado con dos clientes conectados.
- Las tropas de los fortines y sus trolls usan el mismo sistema, y corren cuando van a por alguien (`Actors`). Revisadas quietas en el cliente con `MEDIEVALRPG_DEVSTRONGHOLDS=troops`; sus carreras y golpes, solo en `motionPreview`.

## Sin aldeas ni aldeanos de Minecraft

`./gradlew --offline build` termina bien y `./gradlew --offline runGameTestServer` pasa los 99 casos obligatorios. Los nuevos están en `src/test/java/rpg/medievalrpg/npc/NoPlainVillagersTests.java`: ninguna aldea entre las estructuras del mundo, aldeanos sin identidad rechazados y aldeanos zombis sin cura.

Además se comparó un mundo nuevo con la misma semilla (`medievalrpg-trial`) en un servidor dedicado. Antes había aldeas de Towns and Towers en (2960, 544) y (-496, -3136), con 12 y 11 aldeanos. Con el cambio no hay ninguna aldea ni aldeano en esos sitios, `/locate structure #minecraft:village` no encuentra nada y el puesto de saqueadores más cercano sigue en (2272, 1088). `/summon minecraft:villager` responde que lo ha creado, pero el aldeano no llega a entrar en el mundo.

## Fortines y fortalezas

`./gradlew runGameTestServer` pasa los 109 casos obligatorios con los mods de `run/mods` (Towns and Towers 1.13.11, CTOV 3.6.3, Lithostitched y Cristel Lib) y `foundationChecks` también pasa. Los nuevos están en `src/test/java/rpg/medievalrpg/stronghold/StrongholdTests.java`: planos, sustitución de torres y mansiones (incluidas las de otros mods), papeles y guardado, tropas que no se hieren, llamadas del caudillo y tablas de botín.

Herramientas de desarrollo:

- `./gradlew strongholdPreview` dibuja los planos en `build/stronghold-preview` sin abrir el juego. `-Pplan=orc,fortress:7` elige planos y semilla. `-Pplan=check200` revisa 200 fortalezas: todos los puestos tienen suelo y sitio, los cofres se abren y todo se alcanza a pie. Resultado: 0 fallos.
- `MEDIEVALRPG_SURVEY=9000 ./gradlew runTrialServer -PtrialDir=<carpeta>` cuenta las fortalezas de un mundo hasta esa distancia sin generar terreno. Con dos semillas: una fortaleza por cada cuadrado de unos 2.330 bloques de lado, con la vecina más cercana a unos 1.270 de media, y un fortín por cada uno de 1.720–1.820.
- `MEDIEVALRPG_DEVSTRONGHOLDS=troops,orc,fortress,fortress:1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` va a cada una y guarda capturas (`fortress:1` es la segunda más cercana).

Con esas capturas se vieron en el cliente las tropas, los cuatro fortines y varias fortalezas generadas en un mundo normal.

No probado: un combate entero contra el caudillo o un capitán jugando, ni un recorrido completo en supervivencia.

## Manual del aventurero

`src/test/java/rpg/medievalrpg/gametest/ManualTests.java`: el libro se da una sola vez y solo con personaje, no se pierde con el inventario lleno, se puede fabricar otro y los pasos se marcan y se guardan. Los pasos de encargo, gremio, compra y habilidad se comprueban en las pruebas de cada sistema. `foundationChecks` revisa que todos los textos existan en los dos idiomas. Con `MEDIEVALRPG_DEVMANUAL=1`, `runClient` guarda una captura de cada capítulo.

## Objetos inutilizables

`src/test/java/rpg/medievalrpg/gametest/UnusableTests.java`: gasta hasta el final todos los objetos con durabilidad registrados y comprueba que ninguno se pierde; pico (velocidad, botín, encantamientos y Reparación), espada, armadura, arco, escudo y gadget; yunque y fabricación; armadura de lobo y cascos de zombi y esqueleto. El velo rojo se vio en `robot_8.png` (`MEDIEVALRPG_DEVROBOT=1`).

No probado: con otros mods de equipo instalados, los dispensadores, la maza, ni el texto del objeto al pasar el ratón.

## Cofres con cerradura y guardias

`src/test/java/rpg/medievalrpg/npc/LocksAndGuardsTests.java`: un cofre de aldea no se abre, no se rompe ni lo vacía una tolva, y el de un jugador sí; ganzúas que se parten, ángulo bueno, guardado de la cerradura forzada; testigos (también los que no están en el censo y los soldados de la capital oscura, que se giran, atacan al ladrón y paran cuando paga), notoriedad, enfado y aviso a los guardias; equipo y golpe de las nueve razas; un guardia con espada y otro con arco que matan solos a un zombi; el gnomo que monta su robot, lo pierde y lo repara; y las guarniciones, también sin cuartel. `TestSettlement` crea una aldea que solo existe durante la prueba. También que ningún guardia se queda sin arma, y que sus flechas y sus disparos pasan de largo a quien defienden y dan al enemigo de detrás.

`MEDIEVALRPG_DEVGUARDS=1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` pone en fila a un guardia de cada raza, los hace pelear (`guards_0.png` a `guards_6.png`), viaja a la aldea más cercana, cuenta gólems y guardias en el registro y fuerza un cofre probando todos los ángulos (`lock_*.png`). **Deja a los guardias en el mundo:** conviene usar una copia.

Visto así: los nueve guardias, el gnomo en su robot, la pantalla de la cerradura y un cofre forzado de verdad en una aldea humana que ya existía y que recibió sus dos guardias.

No probado: que te pillen jugando en una aldea llena (solo en GameTest), el equilibrio de la sospecha y de los guardias contra un jugador, una aldea gnoma entera con sus robots por los túneles, ni varios ladrones a la vez.

## Humanos cazadores

`src/test/java/rpg/medievalrpg/hunter/HunterTests.java`: qué enseñan las muertes y a quién, el cuchillo, los niveles, el guardado, las recetas, la mesa (mejorar, injertar, sacar, descubrir mezclas y rechazos), el límite de puntos, los efectos de las esencias y las mezclas en espada, arco, bastón y armadura, el reparto en grupo, y que cada monstruo tenga sus textos, modelos y texturas.

`MEDIEVALRPG_DEVHUNTER=1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` enseña el equipo, la mesa, el bestiario, el manual y el arco, y guarda `hunter_0.png` a `hunter_14.png` (la 11 y la 12, la armadura con cada esencia; la 13 y la 14, el arco del juego en la misma postura que el de cazador en la 9 y la 10). Al final trepa un muro con la esencia de araña y apunta la altura en el registro. **Cambia el personaje del mundo por un humano y vacía su inventario:** usar una copia. Con `MEDIEVALRPG_DEVHUNTER=table` se para tras la mesa. `MEDIEVALRPG_DEVGADGETS=armor` enseña la armadura de chatarra sola, los dos bloques juntos (`bench_0.png`) y la mesa del inventor (`bench_1.png`).

No probado: una partida seguida (ritmo de los niveles y equilibrio), ni con varios jugadores a la vez.

## Gnomos y robot de vapor

`./gradlew --offline runGameTestServer` pasa los 158 casos obligatorios y `foundationChecks` también pasa. Los del robot están en `src/test/java/rpg/medievalrpg/gametest/RobotTests.java`: que un gnomo empiece sin nada, armar el robot pieza a pieza, desmontarlo, repararlo, que solo lo conduzca su gnomo, el combustible y la presión, los golpes y la avería, las armas en manos de un gnomo, el taladro, la sierra y la cosechadora, el panel con los módulos y las mejoras, el guardado, las habilidades, la luz del farol, las recetas y la herrería. `GadgetTests.java` prueba la vida inicial del gnomo, que los gadgets solo funcionen con gnomos, la mesa de trabajo, el carbón y el sobrecalentamiento del jetpack, el farol, el imán, el brazo remendón, el taladro de mano, la pistola de remaches y la bomba de vapor. `gnomeBuildingsAreNoMine` (`ProceduralBuildTests`) comprueba que las casas y los lugares de los gnomos no llevan metal ni carbón que se pueda recuperar. `everySkillIsWiredAndUsable` y `everyClassHasAnUltimate` prueban al Ingeniero con un robot. `foundationChecks` comprueba que el Ingeniero y los gnomos van siempre juntos y revisa las posturas y las proporciones del modelo.

CTOV y Lithostitched los pone Gradle en la carpeta `mods` de cada ejecución, salvo con `-PonlyRequired`.

Capturas en el cliente:

- `MEDIEVALRPG_DEVROBOT=1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` crea una plataforma con un robot de cada chasis, uno a medio montar, seis vecinos, la armadura de chatarra con gadgets y la mesa de trabajo, vuela con el jetpack hasta que se sobrecalienta (la altura y el calor salen en el registro) y guarda `robot_0.png` a `robot_10.png`. **Cambia el personaje del mundo por un gnomo**: usar una copia.
- `MEDIEVALRPG_DEVVILLAGE='gnome,gnome!'` construye y fotografía una aldea del mundo y una inicial.
- `MEDIEVALRPG_DEVTOUR=1 ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` (minuto y medio) usa las piezas exclusivas de las cuatro especialidades y apunta en el registro lo que hace cada una; enseña la ventana de especialidad, las habilidades de las once clases, la forja, el manual, las diez combinaciones de raza y clase con armadura de hierro, los atuendos del rey, las armas de los jefes y los objetos nuevos, y avisa de los modelos o nombres que falten. Con `robots`, `screens`, `worn` o `looks` (clases, armaduras, razas y ventana de apariencia) hace solo esa parte, y con `forget` olvida el personaje para que la próxima vez salga la pantalla de creación. Guarda `tour_*.png`. **Cambia el personaje del mundo**: usar una copia.
- `MEDIEVALRPG_DEVSHOTS=gnome` abre la pantalla de creación con la raza elegida.

Con ellas se vieron el gnomo, el robot averiado y en marcha, el jinete, el marcador, el panel, la aldea y la pantalla de creación, y después la armadura con gafas y jetpack, la mesa de trabajo, el robot a medio montar y el vuelo.

Los inventos posteriores (toberas de vapor, escafandra, válvula, garras, gancho, soplete, inyector, mina, torreta y estufa) y la vista desde el robot tienen también sus casos en `GadgetTests` y `RobotTests`. `MEDIEVALRPG_DEVGADGETS=1` los enseña en el cliente, igual que `MEDIEVALRPG_DEVROBOT`, y guarda `gadget_0.png` a `gadget_16.png`; en el registro salen la subida con el cable y con las garras. Con `MEDIEVALRPG_DEVGADGETS=robot` solo salen las vistas desde el robot (`gadget_9.png` a `gadget_13.png`, el chat en la 15 y el panel en la 16), con un objeto en cada mano. Con `MEDIEVALRPG_DEVGADGETS=arms` pulsa el botón derecho de nueve maneras y apunta en el registro los golpes del brazo izquierdo (`DevShots arm`): 4 en las cuatro primeras, 3 con tres clics rápidos y 0 en las demás, donde el gnomo come, echa carbón y abre un barril desde las dos vistas. Se vieron todos menos el inyector, la escafandra bajo el agua y la explosión de la válvula, que solo tienen prueba automática.

No probado: una partida seguida con el robot (ritmo de gasto del combustible, dificultad de conseguir los módulos, uso del ratón con las herramientas), cómo se ven las gafas con enemigos detrás de una pared, el equilibrio de los gadgets y las herramientas nuevas, ni con varios jugadores a la vez.

## Cierre del mundo

El bloqueo en «Guardando mundo» se reprodujo saliendo unos segundos después de cargar el mundo y teletransportarse: ocurrió en varias de las repeticiones, con y sin mesa abierta. En el bloqueo había 65 órdenes en `unloadQueue` y ninguna en `pendingUnloads`. Con `StaleUnloadMixin`, los diez cierres seguidos terminaron, y en cada uno se descartaron entre 89 y 95 órdenes viejas. `staleUnloadsAreDropped` lo comprueba sin depender del azar y falla si se quita el mixin.

## Runas, especialidades y arte propio

`./gradlew build runGameTestServer` termina con las 204 pruebas correctas. `RuneTests` cubre las runas y la forja; `RobotTests`, la elección y el cambio de especialidad, el daño del artillero y del excavador, el taladro de dos bloques, la vida y el aguante final del coracero, los inventos mejorados y el guardado; `ArtTests`, que no falte ningún icono ni modelo; y `FoundationChecks`, que cada raza tenga su rasgo y su página del manual en los dos idiomas.

También cubre las ocho piezas exclusivas y que no funcionen con otra especialidad.

Sin prueba propia: la metralla del cañón del artillero, el ritmo de la torreta y la mochila propulsora del inventor, y la reparación mejorada del coracero.

No probado: nada de esto se ha visto en el cliente (ventanas, pintura del robot, iconos en pantalla, corona del rey y armas en la mano) ni en una partida seguida.

## Apariencia y armario

`./gradlew build runGameTestServer` termina con las 211 pruebas correctas. `WardrobeTests` comprueba que ponerse una armadura desbloquea su aspecto y no cambia la ropa, que solo se pueden elegir los desbloqueados de esa parte del cuerpo, que todo sobrevive a la muerte y al guardado y que cada clase y cada armadura tienen diseño. `ArmorLookChecks` dibuja cada diseño en cada raza y sexo y comprueba que no se sale del cuerpo ni del suelo.

`MEDIEVALRPG_DEVTOUR=looks` se vio entero en el cliente: las once clases de hierro por delante y por detrás, siete armaduras en tres clases, doce combinaciones de raza y clase, los botones del menú y el jugador andando con el modelo del mod, con las animaciones de Minecraft y con su skin.

No probado: varios jugadores a la vez, armaduras de otros mods ni una partida seguida.

## La Corona y la Legión

`./gradlew build runGameTestServer` termina con las 222 pruebas correctas. `SiegeTests` recorre un asedio entero, desde el estandarte hasta las ruinas, comprueba bloque a bloque que todo se repone y que los vecinos vuelven, que la aldea resiste si los atacantes se van y que la traición pide su prueba y quita la confianza. `RoyalTests` cubre el duelo del Rey Oscuro, la pelea a muerte con el rey de la Corona y a quién atacan las tropas. `StrongholdTests` revisa con seis semillas las casas, tiendas y camas de la Capital Malvada.

`MEDIEVALRPG_DEVSTRONGHOLDS=court` y `=siege` (cliente, con un personaje de la Legión) fotografían el trono y las tiendas, y un asedio en la aldea humana más cercana. Los demás valores son los planos: `undead`, `ratman_bastion`, `fortress`...

Visto en el cliente: un no muerto que empieza en la Capital Malvada, el Rey Oscuro y sus dos ventanas, el asedio, la ruina y la recuperación de una aldea humana y otra enana, los cuatro fortines nuevos, los ocho bastiones y los ocho jefes.

No probado: ganar un asedio o al Rey Oscuro jugando de verdad, la dificultad, varios jugadores a la vez, ni la traición en el cliente.

## Clases especiales

`SpecialTests` tiene una prueba por clase: los alzados pelean y estallan, la peste salta de un enemigo a otro y no toca a una vaca, la bestia se doma, reparte el daño, crece y vuelve, el coloso agarra y lanza, las runas queman y se rompen, la danzante golpea con las dos manos, los tótems curan y atacan, y el cazador marca, unta y atrapa. `foundationChecks` comprueba que cada clase tenga diez activas, diez pasivas, su definitiva, sus razas y todos los textos.

`MEDIEVALRPG_DEVTOUR=special ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` (un minuto y medio) usa en el cliente las habilidades más vistosas de las ocho y fotografía sus páginas de habilidades. Se cierra solo.

`MEDIEVALRPG_DEVTOUR=outfits` viste cada clase especial en cada una de sus razas, por delante, por detrás y con armadura de hierro.

Al medir golpes en una prueba hay que contar con que el 5 % son críticos: `SpecialTests.blow` se queda con el menor de cinco.

`mortarBurstsAndShoulderGunShoots` (robot) fallaba de vez en cuando porque el cañón del hombro podía matar a uno de los zombis antes del mortero. Está arreglada.

No probado: la fuerza de cada clase en una partida seguida, varios jugadores a la vez ni un combate entre jugadores.

## Revisión en busca de errores

Un agente sin contexto revisó el código de los dos bandos y de las clases especiales: 11 avisos, diez arreglados. El otro (11 textos `*.female` que solo están en español) no es un error: `DialogueScreen.genderKey` usa la forma común si falta.

`./gradlew build runGameTestServer` termina con las 232 pruebas correctas. Nuevas: `aDuelDoesNotOutliveThoseWhoFight` y `defendersComeWhereverTheBannerIs` (con los estandartes de la Legión y el vecino que vuelve de otro mundo). Se ampliaron las de la bestia, la danzante, los tótems y la definitiva.

No probado: la barra del asedio al cambiar de dimensión ni la muerte del Rey Oscuro en pleno duelo de otro jugador; se siguió el código.

## Especies bestiales

`BreedTests` comprueba la ventaja de cada especie y que las demás no la tienen. `BreedVillageTests`, que los niños salen de la especie de uno de sus padres y la conservan de adultos, que las aldeas salen repartidas y que las identidades antiguas se leen. `FoundationChecks` guarda y manda las once.

`MEDIEVALRPG_DEVTOUR=breeds ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` (menos de un minuto) fotografía hombres, mujeres y niños de las once especies, y a un jugador de cada una de frente, de espaldas y con armadura de hierro. `MEDIEVALRPG_DEVBREED=<0-10>`, junto a `MEDIEVALRPG_DEVSHOTS=beastfolk`, abre la creación del personaje con esa especie.

`art/blockbench/previews/beastfolk_breeds.png` reúne todas las especies y los dibujos de las ranas.

`dancersCountTheirSteps` fallaba a veces porque contaba también las quemaduras del sol en su zombi. Ahora solo cuenta los golpes del jugador.

Las ventajas se rehicieron porque apenas se notaban. `blowsLeaveTheirMark`, `creepersLeaveCatsAlone`, `raccoonsFindMore`, `frogsCatchWithTheirTongue` y `rabbitsLeapAndKick` cubren las nuevas. `MEDIEVALRPG_DEVTOUR=tongue` fotografía la lengua en primera persona. `MEDIEVALRPG_DEVTOUR=leap` hace dar el brinco al conejo y escribe en el registro cuánto avanza (8 bloques desde parado) y a dónde va el enemigo pateado (unos 7 bloques). `./gradlew build runGameTestServer`: 243 pruebas correctas.

No probado: las ventajas en una partida seguida, la tecla G pulsada a mano ni el brinco con el jugador ya corriendo ni las especies con cada ropa de clase.

## Un mundo vivo

`./gradlew build runGameTestCommon runGameTestApart` pasa todas las pruebas en medio minuto, en dos servidores a la vez; `runGameTestServer` las pasa seguidas en uno. Nuevas: `WarTests`, `PartyTests`, `HallTests`, `FestivalTests` y `SoundTests`, y las de cada especie con la tecla G.

- `FestivalTests` comprueba el reparto de los días, que la plaza queda bloque por bloque como estaba, que cada juego paga sus fichas una sola vez, que en el torneo no muere nadie y que cada raza cocina lo suyo.
- `SoundTests` comprueba que cada sonido tiene su fichero y su subtítulo en los dos idiomas y que la música sigue a lo que ocurre.

`MEDIEVALRPG_DEVTOUR=<parte>` admite además `war`, `party`, `festival` (la plaza, el tablero, el puesto y los tres juegos), `feasts` (la plaza de cada raza desde arriba), `music` (reproduce cada sonido y cada tema y lo escribe en el registro) y `moods` (solo los cambios de música). Con `ALSOFT_DRIVERS=null` no sale nada por los altavoces.

Se vieron en el mundo las sedes de los aventureros y de los herreros, y las fiestas humana, élfica oscura, enana y goblin.

No probado: las sedes de los mercaderes y de los magos en el mundo (solo en el dibujo de los planos), las fiestas de las demás razas, varios jugadores de verdad a la vez, las teclas pulsadas a mano ni la dificultad en una partida seguida. Nadie ha escuchado todavía la música ni los efectos: se comprobó que suenan, no cómo suenan.

## La familia

`FamilyTests` comprueba la herencia (partes de los dos, rasgos de un abuelo, dones), la boda con aldeanos y entre jugadores, el hogar, las camas y el pan, el nacimiento, el crecimiento en 20 días, los nietos, la adopción, el guardado, el trabajo que llega al cofre, el equipo, las heridas y la vuelta, que no haya dos cuerpos de la misma persona, que el vecino deje libre su puesto y que once de los doce dones se noten.

`MEDIEVALRPG_DEVTOUR=mixed` enseña hijos de siete parejas de razas distintas; `family`, una boda, los hijos, el árbol y un combate de noche.

No probado: varios jugadores de verdad a la vez, los viajes largos con familiares por otras dimensiones ni la dificultad en una partida seguida.

## Poderes de las razas

`RacePowerTests` usa el poder de cada raza contra zombis del desierto: efecto, daño, segunda pulsación, espera y que no quede nada detrás. También que no vayan a por aldeanos, señores ni el rey, que salir y volver no quite la espera, y dos gigantes o dos gnomos con el mismo enemigo.

`MEDIEVALRPG_DEVTOUR=powers ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` fotografía los trece (`MEDIEVALRPG_POWERS=orc,troll` elige cuáles).

No probado: dos jugadores a la vez, ni la tecla en una partida larga.

## Monturas

`MountTests` comprueba que cada raza tenga la suya con todos sus archivos y biomas, la llamada desde lejos sin duplicarla, las heridas y la vuelta, la herencia de las crías, los niveles, el combate a pie, la habilidad de cada una, los puestos de las aldeas y el autito.

- `MEDIEVALRPG_DEVTOUR=mounts ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` fotografía cada una con jinete, armadura y habilidad, el establo y el HUD (`MEDIEVALRPG_MOUNTS=stag,goose` elige cuáles).
- `MEDIEVALRPG_DEVTOUR=stables` visita una aldea de cada raza y enseña su establo.

No probado: dos personas en la misma montura en una partida real, ni el ritmo de subida de nivel jugando.

## Historia principal

`StoryTests` comprueba que todos los textos existan en los dos idiomas y quepan en su cuadro, que la historia avance paso a paso (también con lo que ya estaba hecho), los tachones, que las figuras aparezcan y se vayan, los ecos en cualquier orden, el nombre, ocultarla, y el Margen entero: entrar, despertar al Corrector, caer sin morir, volver, vencerlo, la silla, un final y la salida. También los tres objetos.

- `./gradlew runGameTestApart -PtestOnly=story` lanza solo estas (sirve con cualquier texto del nombre o del grupo).
- `MEDIEVALRPG_DEVTOUR=story ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` fotografía a los personajes, la conversación, el marcador y el libro; `MEDIEVALRPG_DEVTOUR=margin`, el Margen y el combate.
- `/rpg story <paso> [name|burn|chair]` lleva a cualquier paso.

No probado: la historia seguida de principio a fin en una partida real, ni con varios jugadores conectados.

## El mar

`SeaTests` comprueba que la cubierta lleva a quien va encima, el timón, las andanadas, el hundimiento, la flota, la reparación y volver a bordo. `PirateTests`, que se anda por todas las cubiertas, el abordaje, la persecución y la rendición sin capitán. `HarbourTests` e `IsleTests` dibujan los puertos, los muelles y 24 islas, y miran que haya sitio para todos y que se llegue a cada tesoro nadando y andando. `TreasureTests` prueba los mapas, las botellas, los guardianes y la montaña que se despierta. Todos juntos: `./gradlew runGameTestApart -PtestOnly=sea`.

- `MEDIEVALRPG_DEVTOUR=<recorrido> ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0`, con `sea` (los barcos), `harbours`, `yard` (el astillero), `docks` (muelles de aldea), `corsair` (un abordaje entero; `corsair,cursed`, de noche y con muertos), `hoards` (despliega un mapa y abre dos tesoros), `trial` (deja un mundo listo para probar el mar) o `isles`. `MEDIEVALRPG_FAR=9000` hace que las islas se busquen lejos, donde el mundo de las fotos no esté ya creado.
- `/rpg ships give`, `/rpg ships pirates [cursed]` y `/rpg ships clear`.

No probado: varios jugadores en el mismo barco, ni una travesía larga jugada por una persona para ajustar precios y dificultad.

## Solo con los mods obligatorios

`./gradlew build runGameTestCommon runGameTestApart -PonlyRequired` pasa toda la batería sin Xaero, JEI ni CTOV, y `./gradlew runClient -PonlyRequired` abre el juego igual. Hay que repetirlo al tocar cualquier integración: así se encontró que `XaeroQuestMarkers` impedía arrancar sin Xaero.

`VillageDecorTests` comprueba que los adornos propios caben en su sitio en cualquier orientación y dan luz, y que las piezas de CTOV miden lo previsto cuando está instalado. `MEDIEVALRPG_DEVTOUR=decor` los fotografía, junto con el diario de encargos. Los dos tests de plantillas antiguas de CTOV solo miran esas plantillas si está instalado.

El 27 de diciembre de 2026 pasaron los 369 tests con y sin los opcionales. `theMountainWakes` fallaba a veces porque el techo de las pruebas paraba las piedras: ahora se ejecuta a cielo abierto. `nobodyDies` y `ratsBiteAndGo` fallaron una vez cada uno, con el cliente abierto a la vez, y pasaron al repetirlos; la causa no está confirmada.

No probado: generar desde cero una aldea humana entera sin CTOV y recorrerla.

## Caravanas a la vista

`CaravanTests.theyLeaveAndComeBackOnFoot` hace el recorrido entero en un prado con un muro en medio: la carreta espera vacía junto al almacén, se carga, sale al llegar su escolta, la espera si se queda atrás, da por hecho el encargo pasado el primer tramo, vuelve y descarga. `robbersWaitHalfway` comprueba que solo se decide un asalto por tramo y que a las escoltadas no las roban. `./gradlew runGameTestCommon runGameTestApart -PtestOnly=caravan` lanza solo estas.

- `MEDIEVALRPG_DEVTOUR=<recorrido> ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0`, con `carts` (la de cada raza), `caravans` (la carga y la salida de una aldea) o `trek` (un viaje entero con el reloj acelerado; el registro dice por dónde va).
- `/rpg caravans list` y `/rpg caravans send [now]`.

Visto el 27 de diciembre de 2026: ida de una aldea humana a otra enana subiendo una montaña de 60 bloques, y buena parte de la vuelta.

No probado: escoltarla a mano en una partida normal, con varios jugadores, ni la salida desde el almacén en aldeas que no sean humanas.

## La aldea propia

`HoldTests` funda una aldea y comprueba que se niega sin techo, sin puerta o sin paredes; que se guarda; que los edificios se reconocen y dicen qué les falta; que un forastero llega andando, se queda y trabaja; que nadie muere y los guardias acompañan; que cada edificio levantado en cada uno de los nueve estilos queda completo y que dibujarlo no deja nada en el mundo; lo que cuesta una obra; ataques de ejército, de la Corona, de piratas y de un dragón, y uno perdido, con su recuperación; y la fiesta, los encargos y el paso a aldea. `LocksAndGuardsTests.guardsAreNeverUnarmed` cubre el cierre del juego por disparar sin arco. Un guardia de cada raza acompaña a su señor y gana la pelea sin soltar el arma, y un edificio al que se le quema el tejado sigue contando una sola vez.

- `MEDIEVALRPG_DEVTOUR=hold,<estilo>[,flat][,screens]` levanta una aldea en un prado y la fotografía. Con `flat` hace antes un claro; con `screens` fotografía también las pantallas, el plano, la fiesta y un ataque.

No probado: varios jugadores en la misma aldea, ni varios días jugados por una persona para ajustar los números.

## Dragones

`DragonTests` comprueba el combate en tierra y aire, que al despertar mate a todo menos al jugador y le siga hablando, que en un ataque a una aldea mueran vecinos, el derribo, la muerte con su botín, la conversación entera, el robo, la mentira, un ataque a una aldea con su reparación, el huevo y la cría, y el equipo con escamas. También que cada fase sea más grande y fuerte que la anterior y se guarde, que la guarida recuerde la suya, y la doma de uno de fase 1. `MountTests.dragonsGrowWithWhatTheyEat` cría uno con cada clase de comida y mide 5 horas, 6 horas y 40 minutos y 10 horas, y lee dragones guardados antes de que hubiera fases. `LairTests` dibuja 384 guaridas, de las cuatro fases, y mira que haya sitio para volar, una entrada a pie y cofres que se abran.

- `MEDIEVALRPG_DEVTOUR=dragons ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` los fotografía dormidos, atacando, volando, hablando y montados (`MEDIEVALRPG_MOUNTS=fire` elige uno).
- `SoundTests.everyDragonHasItsVoice` comprueba que no haya dos voces iguales entre clases, fases y sonidos.
- `MEDIEVALRPG_DEVTOUR=stages,lairs` fotografía las cuatro fases juntas, las del dragón propio paradas y volando con jinete, y las guaridas de cada fase (`MEDIEVALRPG_MOUNTS=fire,storm`).
- `MEDIEVALRPG_DEVTOUR=flights` fotografía a uno andando, muriendo y volando, por instantes.
- `LairTests.noWorldIsExperimental` comprueba que el mod no provoca el aviso de ajustes experimentales.
- `MEDIEVALRPG_DEVSTRONGHOLDS=lair_fire,lair_ice` visita las guaridas del mundo.
- `/rpg dragons show` repite todas las animaciones; `MEDIEVALRPG_DEVTOUR=show` lo prepara y fotografía en un mundo plano.
- `/rpg dragons list` y `/rpg dragons raid [segundos]`.

Visto el 2026-12-24: `villagesSellThem`, `theyComeAndGo` y `theSquareIsDressedAndLeftAsItWas` fallaron juntas en dos pasadas y pasaron en las cinco siguientes con el mismo código. Parece que dependen de que el terreno de la prueba ya esté activo; si vuelve a pasar, se repite la pasada y conviene hacerlas esperar.

No probado: un combate completo jugado por una persona, para ajustar la dificultad, ni varios jugadores conectados.

## Armas

`ArsenalTests` comprueba que ninguna arma carezca de textos, modelo, imagen ni datos de Better Combat; que todas se puedan fabricar, las de metal solo en la mesa de armero y desde los lingotes, sin que sobre ni falte nada; que ninguna receta choque con otra; que la netherita conserve lo que tenía el arma; que cada arma con nombre se consiga de una sola manera; que las menas estén en los biomas y salgan en su piedra; que las tiendas puedan fabricar las suyas y un `trade.json` antiguo las venda; que ninguna se rompa, y lo que hacen la mayoría de los tipos y una muestra de las que tienen nombre. `TrinketTests` tira de verdad los botines. `SpecialTests` prueba al danzante lunar con y sin Better Combat.

- Las ejecuciones de desarrollo cargan Better Combat, Cloth Config y playerAnimator. Con `-PonlyRequired` arrancan sin ellos: hay que pasar la batería de las dos maneras.
- `MEDIEVALRPG_DEVTOUR=arms ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` fotografía las armas en reposo, golpeando, los arcos, las menas y el armario. Con `armstable`, solo la mesa de armero y, si está JEI, sus recetas. Con `dancer`, un danzante lunar golpea a un enemigo y el registro dice qué mano usa y la vida que le queda.

Visto el 27 de diciembre de 2026 con `DevMotion`: los ataques de Better Combat en ocho razas, quietas y corriendo, iguales a los del muñeco de Minecraft; los golpes propios sin él. Visto el 28 con las películas `film_`: puños de humano, duende, gigante y orco zurdo, y los golpes de todas las armas a su ritmo, por dentro (`film_all_<arma>`) y por fuera (`film_out_<arma>`), los tajos seguidos (`film_combo`), con un arma en cada mano (`film_dual`) y de un zurdo (`film_lefty`), con Better Combat y sin él. Sin revisar así: el danzante con un arma en cada mano, montado y varios clientes conectados.

Visto el 27 de diciembre de 2026: con Better Combat, el danzante alterna las manos y la guadaña alcanza a los tres enemigos que tiene delante; sin él, las fotos de `arms`.

No probado: la mayoría de los poderes de las armas con nombre jugando, cuánta plata y mithril se encuentra de verdad en un mundo nuevo, ni varios jugadores conectados.

## Accesorios

`TrinketTests` comprueba que cada accesorio tenga textos, icono, forma y ranura; que se consiga de una sola manera, tirando de verdad los botines hasta que salga; que haya sitio para todos; que un `trade.json` antiguo también los venda; que fabricarlos no deje sin materiales a nadie; que una hazaña se premie una vez, y una muestra de los efectos: los que dan atributos, los de los golpes, la reliquia, el farol, el sombrero de paja, los guantes de jardinero y el imán.

- `MEDIEVALRPG_DEVTOUR=trinkets ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0` los fotografía puestos en ocho razas, con y sin armadura, con la skin propia y en primera persona (`trinkets few`, solo un conjunto).
- `-PtestOnly=` admite ahora varios nombres separados por comas.

Visto el 27 de diciembre de 2026 en esas fotos: las ranuras, el capítulo del manual y los conjuntos puestos.

No probado: todos los demás efectos jugando, ni los accesorios de otro jugador vistos en un servidor.
