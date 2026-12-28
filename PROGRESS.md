# Checklist de desarrollo

**Las 14 fases tienen una implementación jugable probada con GameTests** (`./gradlew runGameTestServer`): aldea inicial, creación de personaje, progresión, pergamino, bolsa, oficios, NPC con familias y rutinas, comercio, encargos y gremios, y 231 habilidades (20 por clase y una definitiva). Lo que queda es sobre todo la revisión en el cliente, descrita en [TESTING.md](TESTING.md), el contenido que necesita arte nuevo y el balance con partidas reales.

## Fase 1 — Fundamentos · Probada

- [x] Leer completa la especificación y revisar el esqueleto existente.
- [x] Restaurar el wrapper de Gradle 8.8 para Linux, macOS y Windows con el generador de la distribución.
- [x] Mantener Minecraft 1.21.1, NeoForge 21.1.268 y Java 21. Conservar las entradas existentes del registro.
- [x] Registrar un perfil persistente de jugador con esquema versionado y una réplica local efímera.
- [x] Implementar el payload servidor → cliente y el envío al ingresar, reaparecer o cambiar de dimensión.
- [x] Generar y recargar los ajustes JSON. Implementar `/rpg player info`, `/rpg debug` y `/rpg reload` con localización en inglés y español.
- [x] Compilar fuentes productivas y de prueba con Java 21 contra NeoForge 21.1.268. Verificar configuración, datos NBT y códec del payload de forma aislada.
- [x] Verificar en un servidor de GameTest la generación de ajustes, el registro de comandos, los permisos y el perfil al serializar y clonar un jugador simulado.
- [x] Revisar la integridad, los metadatos y el contenido del JAR presente en `build/libs/`.
- [x] Recibir confirmación del usuario tras la guía de prueba. El registro local del cliente muestra arranques del servidor integrado y la recepción repetida de la misma fecha de primer ingreso.

Los comandos ejecutados, los resultados y los casos de aceptación pendientes se registran en [TESTING.md](TESTING.md). Las fuentes nuevas están en los paquetes `command`, `config`, `networking`, `player` y `registry`. La fase añade recursos de localización, el wrapper y las comprobaciones de fundamentos. Modifica el punto de entrada y la configuración de compilación. Las decisiones de compatibilidad están en [ARCHITECTURE.md](ARCHITECTURE.md).

## Fase 2 — Progresión RPG · Probada

- [x] Nivel RPG 0, XP 0 e independencia de la XP vanilla.
- [x] Curva creciente configurable, límite, puntos sin distribuir y primeras fuentes de XP desde combate y comandos.
- [x] Nueve atributos, asignación atómica por revisión y bonificaciones de vida máxima, daño, armadura y movimiento.
- [x] Menú de atributos con borrador y vista previa, HUD independiente y teclas configurables.
- [x] Compilar con Java 21. Comprobar configuración, asignación inválida o repetida, persistencia, límite de nivel y códecs.
- [x] Verificar en GameTest la aplicación de vitalidad, la separación de XP y la conservación del progreso al serializar y clonar.
- [x] Compilar y empaquetar con `./gradlew --offline build` mediante ejecución autorizada.
- [x] Arrancar cliente gráfico y servidor dedicado de desarrollo.
- [x] Usuario confirma que la fase funciona. Los registros confirman conexión y recepción del perfil en servidor dedicado.
- [x] Refinar el aspecto del menú. El usuario señaló que el diseño era demasiado simple y eligió el estilo «madera y pergamino», que ya usan todas las pantallas del mod, el HUD y las ranuras del inventario.
- [ ] Revisar en el cliente el aspecto de las pantallas nuevas con distintas escalas de interfaz y en los dos idiomas.
- [x] Los nueve atributos tienen efecto, con números fijos, rendimiento decreciente desde el punto 10 y suelo del 25 % (`DISEÑO_PROGRESION.md`, bloque 1). Críticos, flechas, protección mágica, armadura por encima de 30, regeneración, Carisma en el comercio y descripciones en el libro.
- [ ] Probar en el cliente el libro con 20 estadísticas y sus descripciones, los críticos y la protección mágica.
- [x] Bloque 5 del diseño: maná y estamina actuales, regeneración por segundo, gasto validado en el servidor y barras en el HUD. GameTest `vitalsSpendPersistAndRefill`.
- [ ] Ver en el cliente las barras de maná y estamina, y su regeneración con `/rpg player drain`.
- [x] Edificios de la aldea inicial en Xaero's World Map, solo en el mapa grande (`XaeroLandmarks`). GameTest `landmarksSurviveSaving`.
- [ ] Ver en el cliente los marcadores de una aldea nueva en el mapa grande y comprobar que no salen en pantalla ni en el minimapa.
- [x] Marcar en el mapa el destino de las misiones (bloque 6): destino de Xaero en el minimapa y el mapa grande mientras la misión de exploración esté activa (`XaeroQuestMarkers`).
- [x] Bloque 6, primera parte: 30 habilidades (dos activas y una pasiva por clase) aprendidas con misiones de clase. Instructor de clase y tablero del gremio. Habilidades en Z, X y C validadas en el servidor y casillas junto a la barra rápida. GameTests `classQuestUnlocksAndUsesSkill`, `gatherVisitAndPassives`, `damageReductionAndBoardPlacement` y `oldVillagesGetOneInstructor`.
- [x] Menú del personaje con el diseño A «Libro», elegido por el usuario: pestañas Resumen, Atributos, Estadísticas y Habilidades, con arrastre a Z, X y C y pasivas que se activan o desactivan.
- [ ] Probar en el cliente el menú del personaje: arrastrar a las teclas, vaciarlas, activar y desactivar pasivas, el Resumen con el personaje en el marco y los textos en los dos idiomas.
- [ ] Probar en el cliente las habilidades de cada clase, la pantalla de misiones, el tablero y el instructor en una aldea nueva y en una ya construida, y el destino en el mapa.
- [x] Completar el catálogo hasta 10 activas y 10 pasivas por clase: la cuarta tanda añade 100 habilidades, 10 por clase, de los niveles 31 a 49. GameTest `everySkillIsWiredAndUsable` y `FoundationChecks` (200 habilidades, 20 por clase con 10 activas).
- [x] Iconos propios para todas las habilidades.
- [ ] Probar en el cliente el texto de las pasivas nuevas de velocidad de ataque y caída segura.
- [x] Comercio solo con monedas: sin pantalla vanilla de esmeraldas, tienda del mod para aldeanos de otras aldeas y el mercader ambulante. GameTest `outsidersTradeForCoinsNeverEmeralds`.
- [x] Interfaz medieval nueva (nogal, hierro y pergamino), pestañas de marcapáginas, tienda y libro del personaje más explicativos, HUD compacto con tamaño y esquina configurables.
- [ ] Revisar en el cliente todas las pantallas con el estilo nuevo, el HUD al 50, 75 y 150 % y el botón «Configurar» de la lista de mods.
- [x] Bloque 2 del diseño: fuentes de XP según el enemigo, el mineral, los cultivos, la pesca y el comercio, y curva de niveles con término cuadrático. GameTest `generalXpFromActivities`.
- [ ] Probar en el cliente la pesca y comprobar el ritmo de subida de nivel jugando.

Los resultados y los comandos de prueba están en [TESTING.md](TESTING.md).

## Fase 3 — Razas y clases · En progreso

- [x] Catálogo JSON validado con seis razas y diez clases, traducido y consultable con `/rpg character options`.
- [x] Comprobar los tamaños de referencia y las afinidades enanas mediante `./gradlew --offline build`.

- [x] Confirmación única de nombre, raza y clase desde el servidor. Persistencia en el perfil existente.
- [x] Pantalla de creación sin comandos, vista previa y resumen del personaje en el libro.
- [x] Reconectar con un perfil existente sin pasar por una nueva creación. El servidor registró el ingreso y el cliente recibió el mismo perfil.
- [x] Aplicar multiplicadores y escala física al confirmar y restaurar el perfil.
- [x] Esperar la confirmación en la fase de configuración y aplicar el perfil antes de añadir el jugador al mundo.
- [x] Comprobar la escala y la hitbox después de crear el personaje, volver a entrar y reaparecer. GameTest con un jugador conectado mediante `PlayerList`.
- [x] Estructura JSON validada de habilidades de clase y vista previa de una habilidad por clase.
- [ ] Apariencias base y ejecución de habilidades.
- [ ] Libertad de clase e inversión, dimensiones físicas y visuales, gestión de posturas y colisiones.
- [x] El enano mide entre 1,2 y 1,5 bloques según su estatura, antes y después de reconectar. El duende cabe erguido en un túnel libre de 1 × 1; el enano y el humano de tamaño vanilla no.
- [ ] Verificar razas grandes en espacios estrechos y la escala tras un cambio de dimensión.
- [x] Razas goblin y gigante, jugables y NPC (ocho razas en el catálogo).
- [x] Raza gnomo y clase Ingeniero, exclusivas entre sí: robot de vapor con combustible, módulos, chasis, averías y panel, 20 habilidades y una definitiva, aldea propia, modelo y voz (paquete `robot`). GameTests `RobotTests`.
- [x] Más inventos del gnomo (toberas de vapor, escafandra, válvula, garras, gancho, soplete, inyector, mina, torreta y estufa) y vista desde los ojos del robot. GameTests `GadgetTests` y `RobotTests`.
- [ ] Ajustar jugando el daño, el gasto y las recetas de los inventos.
- [x] Humanos cazadores de monstruos: nivel de caza 1 a 5, bestiario, cuchillo, mesa, espada, arco, bastón, armadura, 12 esencias, 10 mezclas y equipo que cambia de aspecto (paquete `hunter`). GameTests `HunterTests`.
- [x] Cazador: esencias propias de los jefes (señores malvados, Wither y dragón).
- [ ] Ajustar jugando los puntos, la experiencia, el daño y la probabilidad de los materiales del cazador.
- [ ] Jugar una partida con el robot para ajustar el gasto de combustible, el daño y el precio de los módulos.

## Fase 4 — Reinicio de atributos · En verificación

- [x] Pergamino consumible con confirmación visual, textura propia y devolución exacta de puntos.
- [x] Verificar con Gradle la devolución, la conservación de nivel y XP y el rechazo de una revisión repetida.
- [x] Probar en el mundo la cancelación, el consumo único, la oferta caducada y el cambio del objeto en mano.
- [x] Obtención en supervivencia: el maestro del gremio fabrica el pergamino (papel y lapislázuli) y lo vende por 10 platas (`trade.json`, oficio `guild`). GameTest de la fase 11 en `ExclusiveGoodsTests`.

## Fase 5 — Monedas y bolsa · En progreso

- [x] Monedas de cobre, plata y oro con conversión 100:1 y texturas propias.
- [x] Saldo individual con Data Component, depósito y retirada básicos desde el inventario.
- [x] Ranura exclusiva de bolsa en el inventario de supervivencia, con arrastre y Mayús+clic. Sustituida después por la ranura `belt` de Curios.
- [x] Guardar la bolsa equipada y respetar keepInventory en la implementación.
- [x] Retirada visual con cantidad y denominación elegibles desde la bolsa equipada.
- [x] Compilar y comprobar validación de saldo, límites y paquetes con Gradle.
- [x] Verificar en el mundo depósito, retirada, transferencia entre ranuras, muerte con y sin `keepInventory` y persistencia al reconectar.

## Fase 6 — Maestrías y profesiones del jugador · En progreso

- [x] XP independiente y persistente para minería, tala, espadas y hachas, con aviso de progreso.
- [x] Afinidades de raza conectadas a los oficios y maestrías que existen, comprobado por `FoundationChecks`.
- [x] Maestrías de espadas, hachas, arcos y escudos, con ventajas hasta el rango 20.
- [x] Verificar la XP por minería, tala y espada con acciones reales, el rechazo de bloques colocados y la persistencia al reconectar y reaparecer.
- [x] Profesiones aprendidas con un maestro y una entrega, máximo 2, abandono gratis conservando la XP (`DISEÑO_PROGRESION.md`, bloque 4). Seis profesiones nuevas con XP propia. GameTest `professionsLearnedFromMasters`.
- [ ] Probar en el cliente la pestaña «Oficio» y las fuentes de XP de herrería, sastrería y cocina.
- [x] Ventajas de cada oficio según su rango: velocidad con pico y hacha, botín extra de minerales, troncos, cultivos y caza, durabilidad en lo fabricado por herreros y sastres, raciones de más para cocineros y mejores precios para comerciantes. La XP general de las actividades de un oficio aprendido se duplica (`profession_multiplier`). GameTest `professionPerksScaleWithRank`.
- [ ] Recetas propias y habilidades de oficio, y mostrar las ventajas en la pestaña «Oficio» (necesita revisión en el cliente).
- [ ] Ampliar el catálogo de profesiones y maestrías según la especificación.

## Fase 7 — NPC y apariencias · En progreso

- [x] Prototipo de aldeano RPG con nombre, raza, rasgo y escala mediante ficha creativa.
- [x] Generar el archivo de cuatro categorías y validar la sintaxis de las URL.
- [x] Identidad sincronizada con nombre, edad, sexo, raza, rasgo y apariencia seleccionada. Diálogo al interactuar con la mano vacía.
- [x] Modelo humanoide y dimensiones raciales de pie. Comprobada la persistencia por NBT.
- [x] GameTest de hitbox de 0,90, persistencia NBT y recorrido por un túnel 1 × 1 mediante navegación vanilla aislada.
- [ ] Repetir el recorrido con las decisiones autónomas del cerebro activas.
- [x] URL HTTPS, caché limitada, fallback local y modelo humanoide de cliente.
- [ ] Probar una descarga real y verificar el renderizado en una sesión multijugador.
- [x] Modelos low poly propios para las ocho razas, hombre y mujer, hechos para Blockbench (`art/blockbench/*.bbmodel`, generados con `tools/race_models.py`) con dos texturas pintadas por modelo. Los aldeanos y los jugadores con personaje se dibujan con el modelo de su raza, con armadura y objetos en la mano; la skin fina del jugador elige el cuerpo de mujer. Las skins por URL quedan desactivadas para los NPC.
- [x] Modelos pulidos: proporciones por raza, pelo como capa exterior, caras dibujadas píxel a píxel con dos ojos, ropa que casa entre piezas, texturas de 128×128 y vistas previas fieles a la UV de Minecraft.
- [x] Apariencia elegida al crear el personaje (cuerpo, colores de piel, pelo, ojos y ropa, peinado y barba), con vista previa 3D, guardada en el personaje y enviada a los demás jugadores; texturas compuestas en el cliente desde base y máscara; aldeanos con apariencia al azar estable.
- [x] Apariencia completa: complexión, estatura, seis colores libres (muestras y selector HSV), 19 peinados, barbas, narices, orejas, ojos, cejas, bocas, marcas y accesorios; ropa según la clase; pantalla por pestañas con miniaturas.
- [x] Voces con timbre propio por raza (`tools/villager_voice.py`, `sounds/voice/<raza>/`).
- [x] Armadura escalada a las medidas de cada raza, piezas del modelo ocultas bajo casco y peto, y botón en el inventario para ocultar cada ranura (guardado y sincronizado). Comprobado en el cliente con un caballero humano y un caballero goblin.
- [ ] Ver los modelos en el cliente: animación al andar y agacharse, armadura y objetos en la mano en cada raza, otros jugadores en multijugador y el brazo en primera persona.

## Fase 8 — Generación medieval · Flujo integrado y probado

- [x] Generación automática en mundos nuevos, con búsqueda de terreno, nivelación por parcela, acceso y plano configurable de 49 parcelas.
- [x] Calles, viviendas, servicios con puntos de interés vanilla, puesto de bolsas y 87 residentes con asignación persistente de vivienda y trabajo.
- [x] Parcelas ajustadas a la planta y orientación de la construcción, con senderos a la calle.
- [x] Las 39 viviendas, los edificios cívicos, las granjas y la plaza se construyen con plantillas NBT de CTOV.
- [x] Aparición de personajes nuevos en un punto seguro de la plaza y protección frente a aparición natural de hostiles en el distrito.
- [x] Pruebas en semillas plana y natural, persistencia al reiniciar y prueba automatizada de aparición compartida.
- [x] Arranque desacoplado de la preparación de terreno, creación de personaje durante la búsqueda y recuperación de un mundo con fallo guardado.
- [x] Parcelas en terrazas sobre el terreno natural y bordes a la altura del bioma, incluida la nieve. Primer intento en el spawn y búsqueda progresiva de cerca a lejos con muestras compartidas.
- [x] Comprobar que las seis escalas raciales caben en el punto de primera aparición de la plaza.
- [x] La red de calles crece hacia el terreno libre cuando faltan fachadas, y las laderas costeras admiten las 49 parcelas.
- [ ] Ampliar la cobertura de semillas y verificar recorridos con todas las razas en el cliente. Si se agotan los emplazamientos candidatos, la admisión se bloquea.
- [x] Conectar el puesto de bolsas con las transacciones de la fase 11: el mercado (`market`) fabrica y vende la bolsa por monedas.
- [x] Nombres de pueblo: la aldea inicial y cada aldea vanilla reciben un nombre único y permanente la primera vez que alguien llega, combinando raíces, adjetivos, nombres sueltos y coletillas (`village_names.json`, sustituible en `config/medieval_rpg/`). Cartel de bienvenida al entrar o aparecer en un pueblo, que no se repite hasta alejarse 24 bloques y se puede desactivar. GameTests `namesAreWellFormedAndPlenty` y `eachVillageKeepsItsOwnName`.
- [x] Lugar de inicio a elegir al crear el personaje: capital, pueblo de la raza o lugar al azar (`StartPlace`, `RandomStart`). GameTests `StartPlaceTests`.
- [x] Capital del mundo: fortaleza con barrios de las ocho razas, estilo propio y una torre cerrada a los jugadores (`Capital`, `CapitalLayout`, `CapitalTower`). GameTests `CapitalTests`.
- [x] Rey de la Torre: salvoconducto, sala en la cima, duelo, misiones con confianza y una habilidad definitiva por clase (`king`, `RoyalHall`, `ultimates.json`). GameTests `RoyalTests`.
- [x] Fortines de razas malvadas en lugar de las torres de saqueadores y Fortaleza Oscura en lugar de las mansiones, con tropas, capitanes, caudillo y botín propio (`stronghold`). GameTests `StrongholdTests`.
- [ ] Ajustar jugando la dificultad de las tropas, los capitanes y el caudillo, y la cantidad de botín.
- [ ] Arte del rey: corona y manto propios (lleva casco y peto de oro) e iconos de las diez habilidades definitivas (usan objetos vanilla).
- [ ] Ajustar jugando la dificultad del duelo, las recompensas del rey y la potencia de las habilidades definitivas.
- [x] Aldeas propias de cada raza (`village/cultures.json`): pueblos humanos de Towns and Towers, arboledas élficas, campamentos orcos con empalizada, chozas de los hombres bestia, salones de los gigantes en la cumbre de montañas grandes, fortalezas enanas excavadas en la ladera de una montaña, madrigueras goblin bajo prados y colinas y cavernas de los elfos oscuros con escalera en espiral. Construcción procedural según el terreno y registro de varias aldeas por mundo.
- [x] Aldea inicial según la raza elegida: una por raza, compartida por sus jugadores y buscada junto al spawn mientras el jugador espera.
- [x] Aldeas medianas repartidas por el mundo (una cada 500–800 bloques, raza según el bioma, sobre todo humanos y elfos). Caravanas entre aldeas del mod y comandos `/rpg settlements list|build <raza>`. Probadas las ocho culturas en un servidor dedicado.
- [x] Aldeas iniciales de enanos, elfos, orcos, goblins y gigantes construidas en el servidor de prueba con `/rpg settlements starter <raza>`. GameTests del constructor procedural (`ProceduralBuildTests`).
- [x] Casas a la medida de cada raza (alturas y puertas según la estatura) con cuatro diseños por cultura en superficie, interiores decorados y aldeas al azar: calles, plaza, monumento y adornos en superficie; sala, galerías que giran y bajan, salas de varios tamaños y lugares especiales bajo tierra. Comprobado en el cliente con aldeas del mundo de orcos, elfos, enanos, goblins y elfos oscuros.
- [x] Aldeas rehechas: las subterráneas son cavernas abiertas con calles, casas, río y lugares especiales; las de superficie tienen calles sinuosas adaptadas al terreno. Tres paletas por cultura, plazas y lugares al azar y botín propio por cultura y tipo de cofre.
- [ ] Recorrer en el cliente una aldea de cada raza y aparecer en la aldea inicial de una raza no humana tras crear el personaje.
- [ ] Ver en el cliente el cartel de bienvenida (aspecto, fundido y escalas de GUI) al aparecer en la aldea inicial tras crear el personaje y al entrar caminando en una aldea vanilla, y la opción para desactivarlo.

## Fase 9 — Vida de los NPC · Implementación inicial probada

- [x] Hogares fundadores, parejas, familias monoparentales y hermanos con apellidos y antepasados persistentes. Registro gradual de residentes de partidas existentes al cargar sus entidades.
- [x] Nacimientos con cama libre, alimento, población máxima y cooldown. Crecimiento, cambio de apariencia y fallecimiento que conserva vínculos.
- [x] Pantalla paginada de genealogía y relaciones acotadas. Las conversaciones, los regalos y las agresiones modifican la afinidad.
- [x] Rutinas básicas de vivienda, plaza, trabajo, gremio y taberna. Navegación espaciada con prioridad para las amenazas vanilla.
- [x] Actualización cercana y lejana con presupuesto fijo. Envejecimiento de registros descargados mediante el reloj del mundo.
- [x] GameTest de familia, nacimiento, crecimiento, fallecimiento, afinidad y persistencia. Migración y reinicio de un mundo anterior en una copia de servidor dedicado.
- [x] Verificar la apertura de la ficha familiar con Mayús y clic derecho y el recorrido autónomo de un niño hasta su cama asignada en el cliente.
- [x] Horario infantil con visita al gremio, juego vanilla, visita a familiares y descanso temprano. Una comida consume pan del inventario para recuperar salud.
- [x] Escuela: por la mañana los niños reciben una lección al día si están cerca del instructor o del maestro del gremio, y un adulto con 5 lecciones tiene preferencia para un puesto vacante. Comida: a mediodía la posada sirve una ración de lo que ha cocinado a cada adulto que no ha comido ni lleva pan, guarda dos raciones para viajeros y recupera los cuencos. Fiesta: cada séptimo atardecer los vecinos y los niños se reúnen en la plaza (`NpcDaily`). GameTest `schoolLunchAndFeast`.
- [ ] Escuela en un edificio propio (necesita arte), más necesidades y eventos sociales, y medir rendimiento con varios jugadores.
- [ ] Reconciliar producción y consumo abstractos cuando estén disponibles las cadenas de la fase 10.

## Fase 10 — Profesiones de NPC · En progreso

- [x] El herrero usa una mesa de herrería y fabrica con hierro, carbón y pedernal. Antes guardaba picos de hierro; ahora sigue las recetas del catálogo.
- [x] El granjero cosecha, almacena trigo y replanta en las posiciones de su plantilla. Comprueba `mobGriefing` y el permiso de NeoForge.
- [x] El guardia del cuartel patrulla alrededor de la plaza por turnos y combate monstruos en el distrito con un límite de persecución.
- [x] El sastre del mercado cose una bolsa de monedas con un cuero y dos hilos en su barril de trabajo.
- [x] Recetas de producción configurables por oficio en `trade.json`. Herrero, granjero, sastre, tabernero y maestro del gremio fabrican su mercancía en el puesto con materiales de su inventario.
- [x] Los trabajadores de los edificios de servicio permanecen en la parcela de su edificio todo el día. Se cancelan los paseos, las reuniones y las visitas vanilla que saldrían de ella.
- [x] Cartel con el nombre del oficio y estandarte propio en la entrada de cada edificio de servicio de las aldeas nuevas.
- [x] Casas señoriales en aldeas nuevas, sustitución vanilla de bloques de mods ausentes y cama propia para los trabajadores con sitio en su edificio.
- [x] Trazado orgánico con calles curvas, edificios públicos alrededor de la plaza, granjas en las afueras, jardines y decoración (farolas, pozo o fuente, parterres, bancos, hogueras).
- [x] Altura de cada edificio según el conector de su plantilla, sin peldaños hundidos.
- [x] Caminos que bordean las laderas, laterales en rampa, medios escalones con losas y pavimento de empedrado a tierra.
- [x] Edificios tudor y suizos de Towns and Towers para todo el pueblo, con dependencia obligatoria.
- [x] Sin búsqueda de trabajo vanilla en las aldeas del mod: ningún residente toma un bloque de trabajo, cambia de profesión por uno ni la pierde por no tenerlo. El ayuntamiento y el almacén tienen rol fijo y profesión vanilla propia.
- [x] Herencia de oficio: un trabajador puede casarse con un vecino y sus hijos nacen en la casa del vecino como aprendices de su oficio. Cuando un puesto queda sin titular, lo ocupa un aprendiz adulto del oficio o, si no lo hay, un vecino adulto sin oficio.
- [x] Rutina hogareña: los vecinos pasan el día en su casa y alrededor de ella, y cada día algunos hacen un recado al mercado, la herrería o la posada. Sin reuniones vanilla en la campana, y cotilleos casi solo en familia.
- [ ] Revisar en el cliente una aldea durante un día completo: vecinos en casa, recados a los comercios y sucesión tras la muerte de un trabajador.
- [ ] Revisar en el cliente una aldea nueva con los edificios tudor y suizos, el trazado orgánico, la decoración y los caminos en una zona montañosa.
- [x] Camas para el granjero y el sastre: duermen en una cama libre de la posada. Las aldeas nuevas ponen una cama de más en la posada por cada trabajador sin sitio, y en las existentes se les asigna una libre si la hay. GameTest `workersLodgeAtTheInnAndTheStorekeeperWalks`.
- [x] Conectar inventarios de trabajo, transportistas y almacén (reparto abstracto de `NpcLogistics`, fase 11).
- [x] Alertas coordinadas: un guardia que ve una amenaza, un vecino herido por un monstruo o un delito avisan a todos los guardias en 48 bloques, y los demás vecinos corren a casa mientras dure la alerta. Delitos (`NpcLaw`): agredir (6), matar (50) o romper puertas, camas, cofres, barriles, campanas, estandartes o puestos de trabajo de la aldea (4) suben la notoriedad, que baja un punto por minuto. Con 10 o más los guardias atacan al jugador y nadie le vende; entregarse a un guardia y pagar 10 cobres por punto lo borra. Lo que coloca el jugador es suyo. GameTest `crimesAlertGuardsAndFinesClearThem`.
- [ ] Probar en el cliente la persecución de los guardias y el refugio de los vecinos durante un ataque real.

## Fase 11 — Comercio y economía · Implementación jugable probada

- [x] Tiendas de herrero, granjero y sastre del mercado con inventario real, capital persistente, reservas iniciales y catálogo `trade.json` validado.
- [x] Pagos atómicos en el servidor: primero la bolsa equipada, después monedas físicas, con cambio automático y rechazo sin pérdidas cuando no cabe.
- [x] La bolsa de monedas se compra al sastre por una plata. El jugador puede ganar sus primeras monedas vendiendo hierro, carbón, cuero o hilo.
- [x] Pantalla de comercio con pestañas de compra y venta, cantidad, existencias, fondos y motivos de rechazo.
- [x] GameTests de pago, cambio, límites, tokens repetidos, distancia, objetos renombrados y persistencia del capital.
- [x] Mercancías exclusivas sin receta: piedra de afilar, kit de reparación, semillas de trigo mejoradas, ración de campaña, capa de viajero, estofado y hidromiel, con texturas propias. El gremio vende el pergamino de renacimiento por 10 platas.
- [x] Curios API pasa a ser obligatorio: la bolsa va en la ranura `belt` y la capa en `back`, ambas se ponen con clic derecho, y el mod ya no añade ranuras propias. Lo guardado en las ranuras antiguas se mueve solo.
- [ ] Revisar en el cliente la pantalla de comercio, las ranuras de Curios (cinturón y espalda) y las texturas nuevas.
- [x] Servicios: reparación (herrero), curación (guardias) y alojamiento con punto de reaparición (tabernero), en una pestaña propia. Tiendas del cuartel, el ayuntamiento y el almacén.
- [x] Precios según carisma, amistad, oferta y demanda, y reposición controlada de capital una vez al día.
- [x] Recompensas de los encargos en monedas, monedas recogidas directas a la bolsa y reparto del almacén entre talleres, pagado y sin crear mercancía (`NpcLogistics`).
- [x] GameTests `servicesRepairHealAndLodge`, `pricesFollowSupplyAndDemand` y `storehouseCarriesSurplusToWorkshops`.
- [ ] Probar en el cliente la pestaña «Servicios», la recogida a la bolsa y el reparto del almacén durante un día.
- [x] Porteador: de día el guarda del almacén recorre a pie los talleres que tienen algo que recoger o recibir y hace el intercambio al llegar. Si no llega en un minuto, o de noche, se liquida sin caminar.
- [x] Caravanas a la aldea vanilla más cercana (64 chunks, a más de 160 bloques): cada 3 días el almacén manda lo que tiene por encima de 16 de cada cosa, lo vende al precio de compra del almacén y vuelve con lo que más falta a los talleres (un 25 % más caro) y el dinero sobrante. El viaje no se camina: 1 minuto por cada 120 bloques, de 2 a 20 por tramo. Sin escolta hay un 20 % de asalto en cada tramo; el guarda del almacén pide escolta para el primer tramo del camino y, si se completa, el viaje es seguro. Comando `/rpg caravans list`. GameTest `caravanTradesWithAnotherVillage`.
- [x] Caravana visible: carreta, animal de la raza, carretero y escolta que esperan junto al almacén, salen y entran caminando y se encuentran por el camino (paquete `caravan` y `CaravanRoads`). GameTests `CaravanTests`; un viaje entero visto en el cliente entre dos aldeas de una semilla real.
- [ ] Escoltar una caravana en una partida normal, y ver las de las aldeas que no son humanas saliendo de su almacén.

## Fase 12 — Misiones dinámicas · Implementación inicial probada

- [x] Reloj persistente de tiempo de servidor activo, independiente de la hora del día, y una ronda cada 15 minutos por aldea con un jugador cerca (alcance por aldea o global). Sin ráfagas tras una pausa.
- [x] Las ofertas sin aceptar caducan a los 30 minutos. Estados `AVAILABLE`, `ACCEPTED`, `IN_PROGRESS`, `READY_TO_TURN_IN`, `COMPLETED`, `FAILED` y `EXPIRED`; los terminados no vuelven.
- [x] Encargos de entrega y de caza según el oficio, con preferencia por lo que le falta al taller. Catálogo configurable en `errands.json`.
- [x] Aceptación por un solo jugador, entrega validada en el servidor que consume los objetos una vez, recompensa en la bolsa o en monedas, XP y amistad. Recompensa apartada del capital del tendero y devuelta si caduca o fracasa.
- [x] Diario (tecla J), botón «Encargo» en la conversación e indicadores «!» y «?» sobre los aldeanos, solo con los encargos propios.
- [x] Fallo al morir el aldeano, por plazo (si la definición lo pone) o al abandonar. Comandos `/rpg errands list` y `/rpg errands round`.
- [x] GameTests `errandOfferedAcceptedAndDelivered`, `unacceptedOfferExpiresAndRefunds` y `huntErrandCountsKillsAndGiverDeathFails`.
- [ ] Probar en el cliente el diario, los botones, los indicadores sobre los aldeanos y la tecla J, en los dos idiomas.
- [x] Más tipos: exploración (`explore`), búsqueda de personas y ayuda familiar (`visit`) y fabricación (`craft`).
- [x] Encargos según la situación familiar y la personalidad, y marcadores de los encargos propios en Xaero's Minimap (`XaeroErrandTargets`).
- [x] GameTests `visitErrandLeadsToARelative` y `exploreErrandAndDeadPersonFails`.
- [x] Transporte de paquetes a otro taller o a la familia (`transport`), escolta de un vecino hasta un lugar (`escort`) y recuperación de un recuerdo perdido que aparece en el suelo al acercarse (`recover`). `errands.json` pasa a la versión 3 y uno de versión 2 recibe los encargos nuevos sin perder los propios. GameTests `transportParcelDeliveredAndPaid`, `escortAndLostKeepsake` y `errandCatalogVersionTwoGainsNewErrands`.
- [ ] Texturas propias para el paquete y el recuerdo perdido (ahora usan las vanilla del saco y el corazón del mar), y probar en el cliente que el vecino escoltado sigue bien al jugador por terreno real.
- [ ] Probar en el cliente los waypoints de Xaero y los títulos nuevos del diario.

## Fase 13 — Gremios y tablero · Implementación jugable probada

- [x] Un gremio por aldea con su maestro (y sucesor), inscripción libre en varios gremios, reputación y rangos E–SS (`NpcGuilds`, `guilds.json`).
- [x] Tablero interactivo con contratos persistentes del motor de encargos: rango mínimo, reputación, tesorería del gremio, publicación cada 20 minutos y caducidad de 2 horas propias, filtro y acceso a las misiones de clase.
- [x] «!» azul sobre el maestro con contratos publicados. Comandos `/rpg guilds list|post|reputation`.
- [x] GameTests `contractsNeedMembershipAndRankAndGiveReputation` y `contractPassesToSuccessorAndExpiresIntoTreasury`.
- [ ] Probar en el cliente la pantalla del tablero y el «!» azul.
- [x] Gremios temáticos en edificios existentes: mercaderes en el mercado, herreros en la herrería y magos con el instructor de clase. Cada uno tiene inscripción, reputación, rangos, tesorería y 4 contratos propios, y ventajas por rango (mejor precio en la aldea, mejor precio en la herrería y recarga de habilidades más corta). GameTest `themedGuildsPostTheirOwnContractsAndGivePerks`.
- [x] Contratos cooperativos: cacerías compartidas por hasta tres miembros, con progreso común, entrega por cualquiera y recompensa repartida (`coop` en `guilds.json`). GameTest `sharedHuntsSplitTheWork`. Migración de `guilds.json` v1 a v2 con copia `guilds.v1.json` (GameTest `guildCatalogVersionOneGainsThemedContracts`).
- [x] Sede propia de cada gremio, con su mazmorra y su fundador (`GuildHalls`).
- [ ] Probar en el cliente el nombre del gremio temático en el diario y el contador de grupo de las cacerías compartidas.

## Robos y guardias · Implementación jugable probada

- [x] Cofres de aldea con cerradura, ganzúas y minijuego; testigos, sospecha, delito, enfado y aviso a los guardias.
- [x] Guardias propios de cada raza en lugar de gólems, con gnomos en robot, y relevo de los caídos.
- [ ] Ajustar jugando la sospecha, la dificultad de las cerraduras y la fuerza de los guardias.

## Logros, runas y especialidades · Implementación jugable probada en servidor

- [x] Cacerías de encargo contra las tropas de los fortines y maestrías de espada, hacha, arco y escudo con efecto propio.
- [x] Pestaña de logros sin premios y recetas en el libro.
- [x] Forja de runas de los enanos, también como servicio en sus aldeas.
- [x] Especialidades del ingeniero: artillero, excavador, coracero e inventor, sin desventajas y con dos piezas exclusivas cada una.
- [x] Icono propio para las 231 habilidades, ropa del rey y aspecto de las armas de los jefes.
- [x] Rasgos de cada raza en la creación de personaje y capítulos que faltaban en el manual.
- [ ] Ver en el cliente la forja de runas, la pantalla y la pintura de las especialidades, los iconos, la corona sobre cada raza y las armas en la mano.
- [ ] Ajustar jugando los números de las runas y de las especialidades.
- [ ] Decidir una mecánica propia para elfos, elfos oscuros, orcos, goblins y gigantes (los bestiales ya la tienen).

## Apariencia y armario · Implementación jugable probada en cliente

- [x] Cada jugador elige modelo de su raza o su skin, y animaciones del mod o de Minecraft, solo para su personaje.
- [x] Armario con los aspectos que desbloquea cada armadura al ponérsela y un diseño propio por clase.
- [x] Menú de apariencia (K) con las opciones de pantalla.
- [ ] Probarlo con varios jugadores a la vez y con armaduras de otros mods.

## La Corona y la Legión · Implementación jugable, vista en cliente en parte

- [x] Grupos de pueblos, bando del personaje y cuatro razas malvadas nuevas.
- [x] Ocho jefes propios en sus bastiones y ocho tipos de fortín.
- [x] Capital Malvada con vecinos y Rey Oscuro que regresa. GameTests `StrongholdTests`, `RoyalTests`.
- [x] Asedio, conquista que se recupera, liberación y traición. GameTests `SiegeTests`.
- [ ] Ajustar jugando la dificultad de los asedios, de los jefes y del Rey Oscuro.
- [ ] Probar los dos bandos con varios jugadores a la vez.

### Un mundo vivo

- [x] Ejércitos de los dos bandos que marchan solos, batalla por la plaza y mapa de la guerra. GameTests `WarTests`.
- [x] Grupos de jugadores. GameTests `PartyTests`.
- [x] Sedes de los gremios con mazmorra, sellos, cámara del tesoro y cuatro jefes. GameTests `HallTests`.
- [x] Fiestas de las aldeas con tres juegos, puestos y un plato por raza. GameTests `FestivalTests`.
- [x] Música propia en los momentos clave y sonidos de habilidades, jefes y guerra. GameTests `SoundTests`.
- [x] Tecla G para todas las especies y esencias de los jefes para el cazador.
- [x] Un poder propio para cada raza en la tecla G, con su hueco e icono.
- [ ] Escuchar la música y los efectos y ajustar volúmenes.
- [ ] Ajustar jugando la frecuencia de la guerra, los premios de las fiestas y la fuerza de los fundadores.

### Familia y genética

- [x] Genética heredable con partes del cuerpo de varias razas, rasgos de los abuelos y doce dones. GameTests `FamilyTests`.
- [x] Bodas con aldeanos y entre jugadores, hogar propio, hijos, adopción, nietos, trabajo, combate y árbol genealógico.
- [ ] Ajustar jugando la fuerza de los familiares y lo que consiguen en casa.
- [ ] Probarla con varios jugadores a la vez.

### Monturas

- [x] Una por raza con su habilidad, más el ganso: domar, comprar, llamar, criar, niveles, armadura y heridas. GameTests `MountTests`.
- [x] Autito de vapor de los gnomos, fabricado o comprado.
- [ ] Ajustar jugando velocidades, precios y el ritmo de los niveles.
- [ ] Probarlas con varios jugadores a la vez.

### Dragones

- [x] Cuatro clases con guarida, combate en tierra y aire, conversación, memoria y tributos. GameTests `DragonTests` y `LairTests`.
- [x] Modelo salvaje propio, mucho mayor, con patas y alas articuladas, embestida, púas y rugidos.
- [x] Ataques a aldeas que se reparan solas.
- [x] Huevo, cría y dragón propio que vuela; equipo con escamas.
- [ ] Ajustar jugando la fuerza, el botín y cada cuánto atacan.
- [ ] Probarlos con varios jugadores a la vez.

### El mar

- [x] Tres barcos que se manejan y se caminan, con cañones, bodega y mejoras. GameTests `SeaTests`.
- [x] Puertos con astillero y muelles en las aldeas de la costa. GameTests `HarbourTests`.
- [x] Piratas que persiguen, abordan y se rinden sin su capitán. GameTests `PirateTests`.
- [x] Cuatro islas del tesoro, mapas y botellas. GameTests `IsleTests` y `TreasureTests`.
- [ ] Ajustar jugando precios, fuerza de los piratas y cada cuánto salen.
- [ ] Probarlo con varios jugadores en el mismo barco.

### La aldea propia

- [x] Fundar con una mesa dentro de un edificio propio; nombre, estandarte, ayudantes y rangos. GameTests `HoldTests`.
- [x] Reconocer edificios, forasteros, comida, ánimo, oficios, impuestos y tiendas.
- [x] Pantalla de la mesa, obras en los nueve estilos, guardias que acompañan, ataques, fiestas, títulos y encargos.
- [ ] Ajustar jugando lo que se gana, lo que cuesta y cada cuánto atacan.
- [ ] Probarla con varios jugadores: ayudantes y dos aldeas en el mismo mundo.

### Historia principal

- [x] Seis capítulos con tutorial, cronista que guía, libro y marcador que se pueden ocultar, versión para la Legión. GameTests `StoryTests`.
- [x] El Margen, el Corrector y tres finales con su objeto.
- [ ] Jugarla entera y ajustar el ritmo, los premios y la fuerza del Corrector.
- [ ] Probarla con varios jugadores a la vez.

### Clases especiales

- [x] Ocho clases limitadas a algunas razas, con mecánica propia, 20 habilidades y una definitiva cada una. GameTests `SpecialTests`.
- [x] Icono para las 168 habilidades nuevas, ropa y aspecto de armaduras de cada clase.
- [ ] Ajustar jugando la fuerza de cada clase especial.
- [ ] Probarlas con varios jugadores a la vez.

### Accesorios

- [x] 62 accesorios en todas las ranuras de Curios, cada uno con su efecto, su forma de conseguirlo, su icono y su aspecto puesto. GameTests `TrinketTests`.
- [ ] Ajustar jugando la fuerza, los precios y lo raro que es cada uno.
- [ ] Verlos con varios jugadores a la vez.

### Armas

- [x] 143 armas de 16 tipos y 11 materiales, metales y menas nuevos, y 44 armas con nombre, efecto y origen propios. GameTests `ArsenalTests`.
- [x] Golpes propios en área para cada arma, sin Better Combat, con el danzante lunar alternando las manos y sin el crítico de saltar. GameTests `eachWeaponReachesInItsWay`, `jumpingIsNoCriticalBlow` y `dancersCountTheirSteps`.
- [x] El mismo golpe por dentro y por fuera: en primera persona el arma sale de la vista por su peso, y los puños alternan izquierda y derecha. `MotionChecks`.
- [x] Mesa de armero: las armas se hacen por piezas y las fuertes cuestan más. GameTests `weaponsAreMadeFromParts` y `netheriteKeepsWhatWasOnTheWeapon`.
- [x] Recetas de la mesa de armero en JEI, que sigue siendo opcional.
- [ ] Ajustar jugando la fuerza, los precios y lo raras que son las menas y las armas con nombre.
- [ ] Verlas con varios jugadores a la vez.

## Fase 14 — Integraciones y lanzamiento · En progreso

- [x] Minimapas donde existe API compatible: Xaero's Minimap (encargos) y Xaero's World Map (edificios), aislados para que un fallo de su API no rompa el juego. JourneyMap queda sin adaptador: su API no está disponible sin conexión.
- [x] Segunda tanda de habilidades: 30 nuevas, 6 por clase, con misiones a los niveles 11, 14 y 17.
- [x] Tercera tanda de habilidades: 40 nuevas, 10 por clase (5 activas y 5 pasivas), con misiones a los niveles 20, 23, 26 y 29. GameTest `everySkillIsWiredAndUsable`.
- [x] Accesibilidad: tamaño y distancia de las marcas de encargo configurables en el cliente.
- [x] Pruebas finales en servidor: build y GameTests repetidos.
- [x] Completar las habilidades hasta 10 activas y 10 pasivas por clase: la cuarta tanda añade 100, de los niveles 31 a 49 (ver la fase 2).
- [ ] Ampliación de modelos, culturas y edificios (necesita arte nuevo).
- [ ] Balance con partidas reales, medición de rendimiento con varios jugadores y pruebas finales en el cliente de todas las pantallas.
- [ ] Decidir si Xaero's Minimap y World Map dejan de ser obligatorios en el cliente (ahora `required` en `neoforge.mods.toml`, aunque el código ya funciona sin ellos).
