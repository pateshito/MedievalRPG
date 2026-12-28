# Arquitectura

## Identificadores y arranque

El punto de entrada `rpg.medievalrpg.Medievalrpg` registra contenido y payloads en el bus del mod y conecta comandos y eventos de jugador en el bus de juego. Se conservó el namespace existente `medievalrpg` para mantener los IDs registrados por la plantilla. La ruta de ajustes es `config/medieval_rpg/`, según la especificación. `registry.ExampleContent` conserva solo los identificadores `example_block` y `example_item` de la plantilla, con modelos de Minecraft, para que se abra sin pérdidas un mundo que los tenga; ninguna pestaña creativa los muestra. Un mixin de cliente aplaza los avisos vanilla durante la creación y dos mixins comunes conectan el flujo de incorporación con el almacenamiento de jugadores y el punto previo a la sincronización inicial de Minecraft.

## Perfil de jugador

El servidor posee el attachment persistente `medievalrpg:player_profile`. En la primera lectura del perfil crea una marca de primer ingreso, con esquema 1. Un jugador que ya existía en el mundo obtiene la fecha en la que entra con el mod instalado. Esta marca es independiente de la creación del personaje y de la aparición inicial de la fase 8.

NeoForge serializa el attachment con los datos del jugador y lo copia al morir mediante `copyOnDeath()`. La implementación preserva el NBT original si llega de un esquema desconocido o su formato es inválido. En ese caso el diagnóstico muestra el perfil como no disponible. Las escrituras siguen el ciclo normal de guardado de Minecraft.

## Sincronización

`medievalrpg:profile_snapshot` usa el protocolo de NeoForge, actualizado a la versión 2 en fase 2, de servidor a cliente en fase PLAY. Su contenido es un `long` de 8 bytes. `PlayerProfiles` envía la marca únicamente al jugador dueño del perfil. El handler usa el `Player` local indicado por la conexión y guarda una réplica efímera en `medievalrpg:client_first_login`. Las clases del mod usan tipos comunes de Minecraft incluso al aplicar la réplica. El protocolo requiere el mod en ambos extremos.

## Configuración y permisos

`ServerSettings` carga ajustes en el arranque del servidor lógico y aplica cambios en el hilo de servidor. Una recarga sustituye el valor vigente solo después de validar todo el archivo. Los permisos de Brigadier limitan la recarga y la depuración al nivel 2. La consulta del perfil obtiene el jugador de la fuente del comando.

Se consultaron las API de [Data Attachments de NeoForge 1.21.1](https://docs.neoforged.net/docs/1.21.1/datastorage/attachments/) y [registro de payloads](https://docs.neoforged.net/docs/1.21.1/networking/payload/) y se contrastaron con las fuentes mapeadas de NeoForge 21.1.268.

## Progresión RPG

El perfil conserva su esquema 1 y contiene un objeto NBT opcional `progression` con esquema 1 propio. Contiene nivel, XP hacia el siguiente nivel, total legítimamente concedido, inversiones y revisión de asignación. Los perfiles anteriores empiezan en nivel y XP 0. Un bloque de datos incompatible se conserva y queda fuera de las operaciones normales. Los puntos disponibles se calculan por diferencia.

`ProgressionService` procesa las recompensas y las asignaciones en el hilo del servidor. Una asignación contiene la revisión leída y nueve cantidades en orden fijo. El servidor rechaza cantidades negativas y el saldo insuficiente. Una asignación exitosa incrementa la revisión para impedir reintentos duplicados. La recompensa de XP cambia el nivel y el saldo disponible según la curva. La confirmación manual aplica los modificadores, con IDs persistentes de Minecraft, para que la salud guardada se lea con su máximo real. Al restaurar, los modificadores se recalculan a partir de las inversiones.

El servidor sincroniza el progreso con el dueño del perfil al ingresar, reaparecer, cambiar de dimensión, ganar XP o asignar puntos. El cliente usa esa copia para el libro y el HUD. Ambos extremos necesitan el protocolo 2. Las clases con interfaz gráfica se cargan solo en la distribución cliente.

El estilo de las pantallas vive en `client/gui`: `MedievalGui` dibuja ventana, cinta del título, pestañas, medidores con relleno por sprite (`meter`), iconos de 9×9, marcos de objeto, pistas y reglas doradas. `MedievalButton.tab` convierte un botón en pestaña. Los sprites se generan con `tools/gui_art2.py sprites <carpeta>`, que también puede dibujar maquetas con la fuente de Minecraft (`mockups <jar de recursos> <carpeta>`). `StatusBars` sustituye las capas vanilla `player_health` y `armor_level` por barras con número y respeta `Gui.leftHeight`, así que lo que se apila encima sigue en su sitio. Con la esquina `AUTO`, `XaeroMinimapPlacement` lee el `ModuleTransform` del minimapa (`fromRight`, `fromBottom`, `centered`) y el HUD elige la esquina superior que el mapa no ocupa; si la API falla, se desactiva y el HUD queda arriba a la izquierda. El HUD se dibuja a tamaño completo y se escala con `HudSettings` (configuración de cliente registrada por `MedievalrpgClient`, la entrada `@Mod` solo de cliente que también activa el botón «Configurar» de la lista de mods).

`NpcTrade` atiende a cualquier aldeano a través de un «mostrador»: los residentes del pueblo guardan su caja en `NpcPopulation`, y los forasteros (aldeanos de otras aldeas y el mercader ambulante) la guardan en los datos persistentes de su entidad (`medievalrpg_shop_capital`). El rol de tienda de un forastero sale de su profesión vanilla (`NpcTrade.outsiderRole`). Los forasteros reponen existencias y caja una vez al día (`medievalrpg_shop_restocked`) y no enseñan profesiones. Los mixins `VanillaTradingMixin` (cancela `Villager.startTrading`) y `WanderingTraderTradingMixin` impiden que se abra la pantalla vanilla de esmeraldas.

Al terminar de construir la aldea inicial, `StarterSettlement` guarda en `StarterVillageData` un `VillageLandmark` por edificio: su rol y la puerta (el centro, en la plaza). Las aldeas construidas antes de este cambio no tienen esos datos y no muestran marcadores. El servidor envía la lista (`medievalrpg:village_landmarks`) al entrar, reaparecer, cambiar de dimensión y al acabar la construcción. En el cliente, `XaeroLandmarks` la añade a Xaero's Minimap como waypoints de terceros (origen `medievalrpg:village`) del contenedor del Overworld, con la visibilidad `WORLD_MAP_LOCAL`. Xaero no dibuja esa visibilidad en pantalla ni en el minimapa, solo en Xaero's World Map. Si la API de Xaero falla, los marcadores se desactivan y se registra el error, sin cerrar el juego. Las dos dependencias son obligatorias solo en el cliente (`side = "CLIENT"`): el servidor dedicado no carga ninguna clase de Xaero. El protocolo de red pasa a la versión 12.

El maná y la estamina actuales se guardan en el attachment `medievalrpg:vitals`, que no se copia al morir: un valor negativo significa «lleno», así que un jugador nuevo o que reaparece empieza con todo. `VitalsService` los regenera una vez por segundo (maná con `manaRegen`, estamina con `staminaRegen`), los recorta si baja el máximo y ofrece `spend` para las habilidades, que comprueba el saldo en el servidor. El dueño recibe `medievalrpg:vitals` al entrar, reaparecer, cambiar de dimensión y cuando cambian los números enteros que muestra el HUD. El HUD dibuja una barra azul de maná y una verde de estamina bajo la de XP.

Las profesiones aprendidas se guardan en el attachment `medievalrpg:learned_professions`, que se copia al morir. Su XP sigue en `training_xp`, así que abandonar una profesión no borra su progreso. `TrainingService` solo concede XP de una profesión aprendida; la primera vez en la sesión avisa de qué maestro la enseña. Las maestrías de armas no necesitan aprenderse. Las fuentes de XP de oficio son: minería y tala con el bloque natural y la herramienta adecuada; agricultura con cultivos maduros; herrería con herramientas, armas y armaduras de metal fabricadas; sastrería con armaduras de cuero, alfombras, camas y estandartes; cocina con comida fabricada (`ItemCraftedEvent`) o sacada del horno (`ItemSmeltedEvent`); comercio con compras y ventas dentro del límite diario; y caza con animales salvajes adultos. `ProfessionCatalog`, leído de `professions.json`, dice qué rol enseña cada profesión y qué entrega pide. La pestaña «Oficio» de la pantalla de la tienda usa el mismo token de un solo uso que el comercio (`TradePackets.Learn`). Los maestros sin tienda, como el guarda del almacén, abren la pantalla solo con esa pestaña. El protocolo de red pasa a la versión 11.

La curva de niveles de `ProgressionRules` suma un término cuadrático opcional, 1 por defecto. `XpRewards` concede la XP general a partir de `XpSources`, leído de `xp_sources.json`: monstruos según su vida máxima (cuerpo a cuerpo o flechas, con una marca persistente para no repetir), minerales con la etiqueta `c:ores` según su rareza, cultivos maduros, pesca (`ItemFishedEvent`) y compras o ventas con residentes. Las compras y ventas tienen un límite diario guardado en los datos persistentes del jugador. El mixin de cosecha consulta primero `TrainingService`, que descarta los minerales y troncos colocados por jugadores, y solo entonces da la XP general.

Las estadísticas derivadas se calculan en `DerivedAttributes` a partir del valor efectivo de cada atributo menos la base 10, con los multiplicadores de raza y clase ya aplicados. Cada punto vale el 100 % hasta el 10.º y después rinde menos, con un suelo del 25 %. Los valores negativos, por penalización de raza o clase, son lineales. Todas las bonificaciones son números fijos. Carisma es la excepción, porque es un porcentaje de precio. `ProgressionService` aplica como modificadores aditivos con IDs persistentes la vida máxima, el daño y el empuje cuerpo a cuerpo, la armadura, la resistencia al empuje, la velocidad de movimiento y de ataque, la distancia de caída segura y la suerte. `AttributeEffects` aplica lo que no tiene atributo vanilla: crítico RPG en golpes y flechas, daño extra de flechas, protección mágica de Sabiduría, reducción fija por la armadura por encima de 30 y regeneración natural acelerada. `CharismaPricing` ajusta los precios de `NpcTrade` sin permitir que vender a un residente pague más que comprarle el mismo objeto. Maná, estamina y daño mágico se muestran en el libro, pero no tienen efecto hasta que existan las habilidades. El diseño completo está en `DISEÑO_PROGRESION.md`.

## Habilidades y misiones de clase

`SkillCatalog` lee `data/medievalrpg/skills/skills.json` del propio jar, así que servidor y cliente usan el mismo catálogo; no es configurable. Cada habilidad lleva su clase, tipo, icono (un objeto), coste, recarga, efecto (`type`, `stat`, `target`, `values`) y la misión que la desbloquea. El códec valida el catálogo al cargarlo. `FoundationChecks.checkSkillCatalog` comprueba que cada clase tiene su cadena de tres, que coincide con `catalog.json` y que hay textos en los dos idiomas.

El estado del jugador va en el attachment `medievalrpg:skills` (`SkillState`, se copia al morir): habilidades aprendidas, las tres teclas, pasivas desactivadas y misiones en curso con su progreso y destino. Las recargas van en `medievalrpg:skill_cooldowns`, donde solo se guardan las de las habilidades definitivas. `SkillService` usa, equipa y activa habilidades. Comprueba la clase, la recarga y el saldo con `VitalsService` y solo gasta si la habilidad hace algo. Aplica las pasivas de atributo como modificadores persistentes `medievalrpg:skill/<id>` y las de bonificación en `LivingIncomingDamageEvent` y en el cálculo de cada habilidad. `ClassQuests` recuerda desde qué instructor o tablero abrió cada jugador la pantalla. Cuenta las muertes con `LivingDeathEvent` y las llegadas una vez por segundo, y al entregar paga con `Wallet.exchange` y `ProgressionService.awardXp`.

Paquetes (`SkillPackets`): `skills` (servidor → dueño, tras cada cambio), `open_quests` (abre la pantalla), `use_skill`, `equip_skill`, `toggle_passive` y `quest_action` (cliente → servidor). En el cliente, `SkillClient` registra Z, X, C y V con un contexto de conflicto propio, que solo choca con otras teclas de habilidad, y dibuja las tres casillas a la derecha de la barra rápida. `ProgressionScreen` es el menú del personaje: lleva las pestañas Atributos y Estadísticas y delega Resumen en `SummaryPage` y Habilidades en `SkillsPage` (diseño «Libro», maqueta `docs/mockups/skills_a_libro.png`). `SkillsPage` arrastra con los eventos de ratón de la pantalla y manda `equip_skill` o `toggle_passive`. Se redibuja cuando llega una instantánea nueva de habilidades. `QuestScreen` es la pantalla de misiones, `SkillText` calcula los textos con los atributos de la copia del cliente y `XaeroQuestMarkers` añade los destinos como waypoints `DESTINATION` (origen `medievalrpg:quest`). El protocolo de red pasa a la versión 13.

El instructor es el rol `instructor` de `NpcRoles`: trabaja confinado en el gremio, como el maestro, con profesión vanilla de clérigo. `StarterSettlement.populate` lo crea con el maestro y coloca el tablero junto a la puerta (`placeGuildBoard`). `GuildBoardBlock` es un bloque múltiple de 3×2 (ancho por alto): cada pieza guarda su columna y su fila (`column`, `row`) y la textura de 48×48 (el dibujo ocupa 48×32) se reparte en 6 modelos, generados con `tools/guild_board_art.py`. Al romper una pieza, `onRemove` quita las demás sin que suelten nada. La pieza inferior izquierda tiene ticks aleatorios para que un tablero suelto de una versión anterior crezca (`grow`). `NpcLife` da instructor a las aldeas antiguas: cada 200 ticks busca con `NpcRoles.missingInstructors` las aldeas que nunca tuvieron uno. `MedievalVillagers.onTalk` abre las misiones al hablar con él.

## Catálogo de personajes

`CharacterCatalog` lee `data/medievalrpg/character/catalog.json` del JAR al inicializar el mod. Las definiciones tienen IDs con namespace y mapas de multiplicadores. Un atributo sin entrada usa 1,0. Para las razas, un factor describe las dimensiones objetivo de pie respecto a 0,60 × 1,80 bloques. La validación impone el tamaño humano vanilla y comprueba que el ancho y el alto objetivo del enano sean menores que un bloque. En este incremento el catálogo se consulta mediante un comando. La creación de personaje y la aplicación efectiva de multiplicadores y dimensiones quedan para los siguientes incrementos de la fase.

La identidad de personaje se guarda en el campo opcional `character` del attachment existente. El servidor valida los IDs contra el catálogo y confirma una sola vez. El personaje no tiene un nombre propio: al aparecer toma el nombre de la cuenta del jugador (letras, números y guiones bajos), y los personajes guardados antes conservan el que se les escribió. El perfil distingue la ausencia del campo de un valor ilegible para evitar sobrescribir datos. La progresión y el registro anterior de primer ingreso se conservan.


La tarea de configuración de NeoForge bloquea la transición a PLAY hasta que el servidor valida la elección. Durante la tarea se consulta el NBT del perfil sin construir ni incorporar un jugador. La selección se vincula a la conexión y, al completar la incorporación de Minecraft, se guarda en el attachment y se aplican escala y atributos antes de la sincronización inicial. La escala usa un modificador nativo de `Attributes.SCALE` y ajusta la posición inicial si una raza de mayor tamaño necesita espacio. Los perfiles existentes omiten la tarea interactiva. El cliente y servidor usan el protocolo 4.

## Pergamino de Renacimiento

Cada apertura queda ligada al jugador, la mano, el objeto y la revisión de asignación mediante un token de un solo uso. El servidor invalida la oferta al responder y comprueba la caducidad y que el mismo objeto siga en la mano. La confirmación válida devuelve las inversiones, descuenta una unidad y recalcula los atributos sin curar al jugador. El protocolo de red pasa a la versión 5.

## Monedas y bolsa

Cada bolsa guarda su saldo normalizado en unidades de cobre en el Data Component persistente `medievalrpg:pouch_balance`, con límite de mil millones. El servidor ejecuta depósitos y retiradas a través de las interacciones normales del inventario y sincroniza el ItemStack. Un depósito acepta solo lo que cabe. Una retirada coloca primero las monedas en el cursor y descuenta el valor solo si la operación se acepta. El protocolo de red actual es 6.

La bolsa se lleva en la ranura `belt` de Curios (ver «Accesorios»). Curios la guarda, la sincroniza, la suelta al morir y la conserva con `keepInventory`. `Accessories.pouch` devuelve el ItemStack puesto, y el saldo se cambia sobre él directamente.

La retirada visual usa un token de un solo uso vinculado al ItemStack equipado. El servidor vuelve a comprobar el saldo y deposita todas las monedas en una pila compatible o una ranura libre antes de descontar su valor. Cliente y servidor usan el protocolo 8.

## Profesiones, maestrías y aldeanos RPG

La XP de formación vive en un attachment separado del perfil RPG. La cosecha se registra en la invocación vanilla que sigue a la extracción válida. Los chunks guardan las posiciones de recursos colocados mediante entidades para excluirlos del premio. La protección todavía requiere pruebas de desplazamiento por pistones y mecanismos de colocación externa. La maestría premia remates directos de monstruos naturales con espada o hacha.

Los aldeanos RPG de prueba reutilizan la entidad vanilla y añaden un bloque NBT con identidad y un modificador de escala. Se generan con una ficha creativa. La configuración de skins se crea en el arranque y valida cuatro categorías de URL HTTPS. La gestión de descargas se reserva para la implementación de apariencias.

### Identidad y apariencia de aldeanos

Los NPC RPG conservan la entidad vanilla y añaden un attachment persistente que sincroniza la identidad con sus observadores. Los aldeanos originales carecen del attachment y conservan su modelo. Para el NPC RPG, la hitbox de pie se deriva de 0,60 × 1,80 bloques y del atributo de escala. Los niños usan una etapa fija con escala 0,55 de la adulta. El envejecimiento dinámico pertenece a la fase 9.

El cliente elige el modelo de brazos delgados (Slim) para mujeres y niñas y el clásico para hombres y niños, tanto con skins remotas como locales. Cuando hay una URL elegida y las descargas están habilitadas, los workers fijan la conexión a una IPv4 pública validada tras resolver DNS y hacen TLS con comprobación del nombre del host. Se rechazan redirecciones, destinos privados, respuestas grandes y PNG de dimensiones incompatibles. La caché usa dos workers, cola de 16, hasta 48 texturas en memoria y 128 archivos. El protocolo de red es 9.

## Sondeo inicial de asentamientos

`StarterSiteSurvey` evalúa hasta 25 centros con una huella de 112 × 112 bloques, muestreo cada ocho bloques y límite de desnivel de seis bloques. Prefiere menor desnivel y luego cercanía. Solo consulta chunks cargados. El resultado es un candidato para la validación posterior de la planta, los accesos y las construcciones existentes.

El generador experimental de plaza valida toda su zona de pavimentación antes de escribir, con una lista explícita de suelos admisibles y tres bloques de aire encima. Solo pavimenta las primeras conexiones de la cuadrícula. Persiste el centro mediante `SavedData` y rechaza crear una segunda plaza. Todavía no modifica el punto de aparición.

### Integración de la aldea inicial

La versión inicial del plano está en `data/medievalrpg/village/starter_plan.json`. El arranque marca la aldea como pendiente en mundos nuevos y retoma una preparación pendiente o fallida. La preparación prueba primero el punto de aparición del mundo, sin comparar otros emplazamientos. Si el sitio no admite la aldea, evalúa centros cercanos y amplía la búsqueda por etapas. Entre los candidatos alternativos compara una cuadrícula de 25 muestras de altura y penaliza las zonas sumergidas antes de solicitar chunks completos. Reutiliza las muestras entre centros vecinos y carga un sitio a la vez. El registro separa el tiempo de localización y carga del de construcción. La rasante mínima de cada columna es su superficie natural, incluida la cobertura de nieve. El perímetro también toma la altura de la columna exterior adyacente. Cada parcela comparte una cota horizontal y las vías unen cotas con diferencias de hasta un bloque. Los huecos locales se rellenan hasta el suelo sólido. Se descartan emplazamientos con lava, agua extensa o relleno excesivo. La entrada requiere tres columnas con salida seca. El cliente puede crear el personaje mientras se prepara la aldea. La confirmación espera a que el servidor registre la plaza antes de permitir la aparición. Se construyen caminos de tres bloques de ancho de pizarra profunda, viviendas y edificios cívicos sobre el terreno ajustado. Las construcciones se cargan a través de `StructureTemplate` con IDs de la variante de taiga de CTOV que proporciona CTOV. El origen vertical se calcula alineando la entrada de cada plantilla con el suelo de su parcela. En viviendas, el cimiento se coloca un bloque más alto y el sendero de pizarra profunda salva la diferencia con un descansillo de ladrillos y una losa de ladrillos de pizarra profunda. Los accesos cívicos conservan su cota. La frecuencia del conjunto vanilla de aldeas es cero y ninguna aldea natural se genera (ver `NaturalVillages`). Cada referencia incluye la entrada, los puntos de trabajo o las camas y la orientación. Se sustituyen los conectores de jigsaw y se ignoran las entidades del molde para que Medieval RPG gestione la población. El registro persistente identifica la versión del plano, el radio del distrito, la plaza, el acceso y el recuento inicial. Los residentes guardan referencias al asentamiento y a su puesto o vivienda en su NBT. La aparición inicial usa un punto de plaza con espacio para la raza mayor durante la incorporación de un personaje nuevo. La aparición natural de hostiles se bloquea cerca de la superficie del distrito, mientras que el resto del mundo conserva sus reglas.

## Vida de los NPC

`NpcPopulation` guarda los residentes por UUID en `data/medievalrpg_npc_population.dat` de la dimensión. Persiste la cama, el trabajo, la pareja, los padres, la edad y hasta 32 relaciones por habitante. Los adultos fundadores tienen antepasados históricos y los fallecidos conservan sus registros. El parentesco usa IDs estables. La búsqueda de pareja descarta ancestros compartidos hasta tres generaciones.

Cada 20 ticks se procesan hasta ocho residentes del registro. Cerca del jugador se actualizan rutinas e interacciones; lejos se espacian las actualizaciones de navegación. El envejecimiento usa el reloj de ticks del mundo y funciona con los chunks descargados. Al volver una entidad, se aplica la edad del registro o se descarta si ya falleció. Los nacimientos requieren entidades cargadas, una cama sin reservar y el pan presente en sus inventarios. El registro y las entidades usan guardados separados de Minecraft.


### Producción y seguridad del asentamiento

Los primeros oficios usan el inventario persistente de la entidad. La herrería comprueba distancia, mesa, insumos y capacidad antes de fabricar. La granja obtiene las posiciones autorizadas de la plantilla CTOV original y comprueba que conserven tierra de cultivo. Aplica el evento de NeoForge que decide si una entidad puede modificar bloques. El trabajo agrícola vanilla se desactiva para los residentes del asentamiento para que usen esa misma autorización. Las actividades de trabajo requieren chunks cargados y respetan el descanso y el peligro.

El guardia consulta amenazas a distancia limitada, patrulla cruces de las vías y descansa en el cuartel. Tiene un equipo asignado una sola vez, según su raza (ver «Guardias de cada raza»). La búsqueda de objetivos se limita a monstruos hostiles visibles dentro del distrito y de su radio de persecución.

## Comercio

`NpcTrade` abre la tienda de un residente adulto cuando el jugador hace clic derecho con la mano vacía y el oficio figura en el catálogo. Las mercancías salen y entran del inventario real del aldeano. El capital es un `long` en cobres guardado en `NpcPopulation` junto al resto del registro. Cada oferta enviada al cliente lleva un token de un solo uso. El servidor revisa en cada solicitud el token, la distancia de 6 bloques, que el residente siga vivo, el índice, la cantidad (1–64), las existencias, el límite de compra, el capital y el espacio. El cliente solo envía el índice y la cantidad, nunca precios ni importes.

`Wallet` planifica cada pago sobre una copia del inventario principal y lo aplica solo si todo cabe. Paga primero con la bolsa equipada y después con monedas físicas, de menor a mayor denominación. El cambio y los ingresos van a la bolsa equipada, o al inventario como monedas si no hay bolsa o está llena. Los NPC solo compran unidades sin componentes adicionales, para que no se vendan por error objetos renombrados o encantados. El protocolo de red pasa a la versión 10.

Cada tienda puede declarar recetas `production`. `NpcWork.produce` usa la primera receta con materiales suficientes y con espacio en el inventario, siempre bajo el límite `max_stock`. Simula el resultado sobre una copia antes de consumir y respeta la espera de la receta. Las mercancías exclusivas no tienen receta de fabricación ni botín, así que solo entran al mundo por este camino. La piedra de afilar guarda en el arma el componente `sharpened_until`, y `WeaponEffects` suma el daño en `LivingIncomingDamageEvent` solo para ataques cuerpo a cuerpo directos.

### Servicios, oferta y demanda y almacén

Cada `Shop` puede declarar `services`. `NpcServices` calcula el precio base (para `repair`, por décimas de durabilidad perdida), comprueba que haya algo que hacer y lo cobra con `Wallet.pay` antes de aplicar el efecto; el cliente envía solo el token y el índice (`TradePackets.Hire`). El dinero va al capital del comerciante.

`NpcTrade.sellBase` y `buyBase` aplican oferta y demanda sobre el precio base antes del Carisma y la amistad. La regla anti-reventa se mantiene: lo que paga un residente nunca supera lo que él cobraría por el mismo objeto en ese momento. `prepare` repone una décima parte del capital inicial una vez al día cuando el capital cae por debajo de la cuarta parte, con la marca de día guardada en los datos persistentes del aldeano.

`NpcLogistics` corre cada 1200 ticks sobre el registro de residentes. Por aldea, si el guarda del almacén está cargado, recorre los talleres cargados con recetas: primero `collect` (lo que sobra por encima de `Shop.inputNeed`, si el taller no lo vende ni lo compra a los jugadores, pasa al almacén, que lo paga) y después `deliver` (los materiales por debajo de la mitad de lo necesario llegan del almacén y el taller los paga). `NpcTrade.start` da capital y existencias iniciales a un taller que ningún jugador ha abierto todavía. El dinero solo cambia de manos, así que la suma de capitales se conserva.

`Wallet.onPickup` (`ItemEntityPickupEvent.Pre`) mete en la bolsa equipada el valor de las monedas recogidas del suelo cuando cabe, y descarta la entidad.

## Roles de los aldeanos

Cada residente tiene un rol desde que nace: el oficio de su edificio o `home` (vecino), y un oficio destinado (`trade` en `NpcPopulation`; vacío para un vecino sin oficio). Los trabajadores tienen `trade` igual a su rol. Los registros guardados sin `trade` lo toman del rol si es de un oficio. `NpcRoles` asocia cada oficio a una profesión vanilla, solo para el aspecto: herrero, granjero, pastor (sastre), bibliotecario (gremio), pescador (posada), armero (guardia), cartógrafo (ayuntamiento) y peletero (almacén).

No hay búsqueda de trabajo vanilla. `VillagerJobMixin` marca con `ManagedBrains` la construcción del cerebro de un residente del asentamiento. Mientras dura, `VillagerGoalPackagesMixin` sustituye en el paquete central las conductas que reclaman un bloque de trabajo (`AcquirePoi` con dos memorias), asignan la profesión del bloque (`AssignProfessionFromJobSite`) y la quitan a quien no tiene bloque (`ResetProfession`) por una conducta que nunca arranca. Los aldeanos cargados de disco ya tienen sus datos del asentamiento al construir el cerebro. Para uno recién creado, `NpcLife.onJoin` lo reconstruye con `refreshBrain` al registrarlo. Al entrar en el mundo, también se liberan las memorias `JOB_SITE` y `POTENTIAL_JOB_SITE` que quedaran de versiones anteriores. `NpcRoles.sync` alinea las etiquetas, la cama y la profesión de la entidad con su registro, así que un vecino que hubiera cogido un oficio vuelve a `NONE`.

El hijo de un trabajador y un vecino nace en la casa del vecino como aprendiz del oficio del trabajador (`medievalrpg:trade` en su NBT). Si los dos padres son vecinos, hereda el aprendizaje de uno de ellos. Pueden casarse dos vecinos o un vecino y un trabajador que vivan a menos de 64 bloques, pero no dos trabajadores, porque ninguno tiene casa. Los nacimientos los gestiona el vecino de la pareja. Un trabajador no sale de su edificio, así que solo el vecino tiene que estar en casa con pan.

`NpcWork.confine` mantiene a los trabajadores dentro de su edificio. El interior es el relleno de `TemplateFurnishing.interior` desde el puesto: celdas techadas de la parcela sin cruzar puertas, las mismas que usan las camas. Se guarda en el residente sin persistir y se recalcula cada 5 minutos. `NpcWork.allowed` acepta esas celdas y las contiguas (puesto, cama, cofres, el umbral) y, para el granjero, el entorno de sus cultivos. Se cancelan los paseos a otros sitios, y un trabajador que está fuera vuelve a su puesto. Si el interior tiene menos de 6 celdas, el límite es la parcela, como antes.

La misma regla (`NpcLife.strays`) se aplica en `MoveToTargetSinkMixin` antes de calcular el camino, para no pagar uno que se va a cancelar. Solo vale si `onVillagerTick` dejó al residente sin otra tarea que le permita salir (`Resident.leashed`). `VillagerThoughtMixin` hace pensar en ticks alternos a los residentes a más de 48 bloques de cualquier jugador; quedan fuera los guardias y quien huye, se esconde, sufre una incursión o ve un enemigo. `ManagedBrains.paced` dobla el descanso tras cada búsqueda fallida de cama o campana, de 200 a 1600 ticks.

Cada 200 ticks, `NpcRoles.fillVacancies` busca puestos vacantes: los de residentes fallecidos con un oficio cuyo lugar de trabajo no tiene ningún titular vivo. Así también se cubren las muertes anteriores a este cambio. El sucesor es el aprendiz adulto de ese oficio de más edad o, si no lo hay, el vecino adulto sin oficio de más edad del mismo pueblo. Recibe el rol, el lugar de trabajo, la parcela y la cama del titular, y deja su hogar. Es el único cambio de rol. Cuando su entidad está cargada, `NpcRoles.sync` actualiza las etiquetas, la memoria `HOME` y la profesión.

## Rutina de los vecinos

`NpcRoutine` cambia el horario vanilla de los adultos, con trabajo y reunión, por uno de reposo de día y descanso de noche. Por eso nadie se reúne en la campana. De día, la rutina manda al vecino a su casa si está a más de 6 bloques. Cada 5 ticks, `NpcRoutine.keepNearHome` cancela los paseos que lo alejarían más de 12 bloques y devuelve a casa al que esté fuera. El recado es la excepción. `NpcRoutine.errand` decide, a partir del UUID y del día, si un vecino sale una vez entre los ticks 2000 y 11000 durante 1500 ticks al mercado, la herrería o la posada. Sale con probabilidad 3/4 si es curioso, 1/2 si es paciente y 1/4 si es reservado, de modo que en cada momento hay fuera alrededor de uno de cada diez.

Las conversaciones las abre `MedievalVillagers.talk` con `DialoguePackets.Open`, que lleva un `State`: grupo de saludos, carácter, ánimo de -2 a 2 y amistad con el jugador. `DialogueScreen` (cliente) escribe letra a letra con la voz de `NpcVoice`: muestras de vocales propias de la raza del aldeano (`voice.<raza>.<vocal><n>`, generadas por `tools/villager_voice.py` con un timbre por raza: tono, formantes, aspereza, nasalidad, vibrato y eco) a una velocidad propia (`NpcVoice.raceSpeed`) y, desde «Socializar», cada forma de hablar ofrece cuatro frases al azar de las ocho que tiene en `SocialTopics.ALL`, y el cliente manda `DialoguePackets.Interact` con el índice de la frase elegida. `NpcSocial.interact` decide el resultado en el servidor:
- La probabilidad base de la forma de hablar se ajusta con la afinidad del carácter (tabla `AFFINITY`, de -2 a 2), el ánimo, la amistad y si se repite una frase reciente.
- `topicChance` suma el riesgo de la frase (`bonus`; `stake` aumenta lo que se gana o se pierde) y los temas que le encantan o detesta al aldeano. Esos gustos son dos y dos de `SocialTopics.TAGS`, barajados con su UUID.
- Cambia la amistad y responde con `Reply`, que lleva el prefijo de las frases con que contesta: las del tema si le encanta o lo detesta, y si no las generales de esa forma de hablar.
- La amistad de los residentes vive en `NpcPopulation.Resident.relationships` y se cambia con `NpcLife.adjustRelation`, que no toca la hora del último regalo. La de los aldeanos vanilla vive en sus datos persistentes (`medievalrpg:friendship`).
- El ánimo sale de una tirada por aldeano y día, el carácter, la lluvia, la noche y lo bien o mal que ha ido la charla reciente.
- Durante la conversación, `NpcSocial.TALKING` guarda aldeano → jugador. `MedievalVillagers.talk` la abre y la acción `DialoguePackets.END`, que manda `DialogueScreen.removed` al cerrarse, la termina; también caduca a los 5 minutos o si el jugador se aleja más de 10 bloques. `NpcSocial.onConversationTick` (después del tick de la entidad) pone `LOOK_TARGET` al jugador y le da `WALK_TARGET` hacia él si está a más de `APPROACH` bloques; si no, borra el camino. Mientras tanto, `NpcLife.onVillagerTick` no aplica la rutina ni el confinamiento.
- La amistad de partida con un jugador es `NpcSocial.disposition`. Sale de mezclar los UUID del aldeano y del jugador, desplazada según el carácter y la edad, y se usa cuando aún no hay relación guardada (en `NpcLife.relationScore`, `changeRelation`, `adjustRelation` y los datos de los aldeanos vanilla). Por debajo de `GRUDGE`, las ganancias se reducen a la mitad.
- Los escalones `ENEMY`, `HOSTILE` y `CLOSE` deciden `purchaseFactor` y `saleFactor`, que aplica `NpcTrade`; `refusedShare`, la parte más cara del catálogo que no vende (`TradePackets.Entry.REFUSED`); y `refusesToTeach`, que quita las lecciones del comercio y el botón de misiones del instructor. Las respuestas a un jugador hostil salen de `social.medievalrpg.insult` y `grudging`, y los saludos de `hostile` y `enemy`.
- Esa memoria reciente (última interacción, horas y puntos de ánimo) está solo en memoria: se pierde al reiniciar, a propósito, y limita a `PATIENCE` charlas por `WINDOW` ticks.

Los cotilleos vanilla (`Villager.gossip`) entre residentes solo se producen en la familia (pareja, padres, hijos, hermanos o miembros del mismo hogar) o entre una de cada ocho parejas de no familiares cada día. `NpcLife.socialize` sigue el mismo criterio: la familia gana afinidad y un conocido ocasional, la mitad.

## Trabajadores y tiendas

Al poblar la aldea, cada residente de un edificio de servicio guarda la parcela de su edificio (`work_area`: mínimos y máximos de X y Z) en sus datos y en `NpcPopulation`. `NpcLife.onVillagerTick` llama cada 5 ticks a `NpcWork.confine` para los oficios de `CONFINED_ROLES`. Si el destino de un paseo cae fuera de la parcela, borra `WALK_TARGET` y `PATH`. Si el trabajador está fuera, lo devuelve a su puesto. La rutina diaria sustituye cualquier destino exterior (plaza, taberna, noche) por el puesto. Los guardias no están confinados. Los residentes registrados antes de este cambio usan un cuadrado de 7 bloques alrededor de su puesto.

`ShopSigns` coloca, al construir la aldea, un cartel de abeto encerado con texto luminoso y un estandarte a ambos lados del camino de entrada, solo si esas celdas están libres. El texto del cartel es una clave traducible, así que cada cliente lo ve en su idioma. Las aldeas ya construidas no reciben carteles.

## Trazado de la aldea

`OrganicVillagePlan` crea la plaza y, desde ella, 3 o 4 calles principales hacia ángulos aleatorios. Cada calle pasa por dos puntos intermedios desplazados a un lado, y `routeTo` traza cada tramo desde toda la red con un Dijkstra en ocho direcciones que penaliza las pendientes. Después añade de 4 a 7 callejones que parten de puntos de las calles principales a más de 18 bloques del centro. Cada fachada guarda su distancia a la plaza y un ruido. `preferred` ordena las fachadas según el oficio: los edificios públicos lo más cerca posible, la herrería y el cuartel hacia los 32 bloques, las granjas lo más lejos y las casas cerca del centro con dispersión. Tres de cada cinco casas reservan un jardín de 5 bloques a un lado.

`decorate` coloca después piezas vanilla de CTOV (`deco/`): un pozo o una fuente a entre 10 y 26 bloques del centro, una farola junto a la calzada como máximo cada 13 bloques, y un parterre, banco u hoguera en cada jardín. Cada pieza necesita suelo seco, libre y con un desnivel máximo de un bloque. El pozo se hunde tres capas, que forman su pozo. `StarterSettlement.placeDecoration` nivela la huella y coloca la plantilla conservando el aire.

Cada bloque de subida cuesta 30 en el trazado (`CLIMB_COST`), frente a 10 o 14 por avanzar, así que las calles prefieren seguir las curvas de nivel. La altura de una celda de calle es la media redondeada de la superficie en su entorno de 3×3, con un desnivel máximo de 4. Al construir, `StarterSettlement.roadsides` calcula para cada columna natural a menos de 4 bloques de una calle una altura entre `y - d` e `y + d`, siendo `d` la distancia. `reshape` la rellena o la recorta con césped encima. Los edificios y la decoración quedan fuera. `OrganicVillagePlan.floor` asienta cada parcela en la media redondeada de la superficie, con un desnivel máximo de 6. `blends` la rechaza si alguna calle o parcela a menos de 6 bloques está más alta o más baja que su suelo en más bloques de los que las separan. `StarterSettlement.retainingWalls` reviste de piedra la cara de las columnas de calles, parcelas y taludes que quedan dos bloques o más por encima de una vecina. `StarterSettlement.slopes` aplica la misma regla alrededor de las parcelas, hasta 8 bloques desde su borde y respecto a la altura de su suelo, junto con la de las calles: cada columna queda entre el mayor de los mínimos y el menor de los máximos. Al recortar se quitan también los troncos que quedan encima. `halfStep` coloca una losa del pavimento en las celdas junto a otra un bloque más alta. En los senderos de tierra, que no tienen losa, no se coloca ninguna. `roadMaterial` mezcla empedrado y tierra según la distancia a la plaza, con una semilla fija por columna.

`StarterSettlement.entranceRise` eleva un bloque las plantillas cuyo conector de calle está en la capa inferior (casas, herrería, biblioteca, cartógrafo y pastor). Esa capa es un zócalo con peldaños de piedra ante la puerta. Las que tienen el conector una capa más arriba (granja, taberna, cuartel y almacén) tienen la capa inferior enterrada como cimiento. `./gradlew villagePreview` dibuja trazados de ejemplo en `build/village-preview`.

## Plantillas de edificios

`VillageTemplate.organic` elige las plantillas de las aldeas nuevas entre las de Towns and Towers (espacio de nombres `kaisyn`). `organicOptions` da a cada oficio una versión tudor y otra suiza, y a las viviendas doce casas. La plaza es el punto de encuentro tudor. Si la elegida no cabe en ninguna fachada, `OrganicVillagePlan` prueba la más pequeña del oficio (`compact`) antes de abrir calles nuevas. Las entradas de Towns and Towers están en la capa 1, sobre un cimiento enterrado, así que `entranceRise` vale 0 para ellas. Al colocarlas se aplica la lista de procesadores que usa el propio mod (`processors`): las casas suizas convierten sus marcadores de hormigón cian en grava, piedra y tierra. El mercado cambia un cofre por un barril y el cuartel cambia el alto horno por una piedra de afilar, porque son las estaciones que necesitan sus oficios. A las casas con una sola cama se les añade una segunda con `TemplateFurnishing.workerBed`. Las puertas de abeto solo se invierten en las plantillas de CTOV. `StarterVillagePlan` sigue usando `choose`, de modo que las aldeas del formato anterior se reconstruyen con los mismos edificios.

Tras colocar una plantilla, `TemplateFurnishing.replaceMissingBlocks` lee la paleta NBT original y rellena con un equivalente vanilla las celdas cuyo bloque pertenece a un mod ausente: barril, mesa de herrería, mesa de trabajo, estantería o farol, según el nombre. Al poblar la aldea, `TemplateFurnishing.workerBed` reutiliza una cama libre de la plantilla o coloca una nueva en el suelo de la entrada (o un bloque más arriba). Exige techo, paredes en al menos tres lados, una pared detrás de la cabecera y distancia a la puerta y al puesto. La cama se guarda en el aldeano (`worker_bed`) y pasa a `resident.home`. Las familias se crían en la casa de un vecino (`home`). Un trabajador puede casarse con un vecino (ver «Roles de los aldeanos»).

## Accesorios

Curios API es una dependencia obligatoria y el mod no añade ranuras propias al inventario. Los datos `curios/entities/player.json` dan al jugador todas las ranuras de Curios, con dos anillos (`curios/slots/ring.json`), y las etiquetas `curios/tags/item/<ranura>.json` dicen qué cabe en cada una; `curio` admite cualquiera. `Accessories.onCommonSetup` registra ambos objetos con un `ICurioItem` que permite ponérselos con clic derecho. `Accessories` lee las ranuras recorriendo `getCurios()` en lugar de usar `findCurios`/`isEquipped`, porque Curios guarda esas búsquedas en caché y no ven un cambio hecho en el mismo tick. La capa da su velocidad con un modificador transitorio que se revisa en cada tick del jugador. Los attachments `equipped_pouch` y `equipped_back` de versiones anteriores solo se leen: `Accessories.migrate` mueve su contenido a la ranura de Curios correspondiente, o al inventario si está ocupada, y los borra. La API se compila como `compileOnly`, el JAR completo se carga en las ejecuciones de desarrollo (`runtimeOnly`) y nada se incluye en el mod.

Los 62 accesorios con efecto están en el mismo paquete:

- `Trinket` es la lista: ranura, rareza y pueblo. `Trinkets` registra los objetos y dice qué lleva cada jugador. `TrinketPowers` tiene todos los efectos, y lo que otras partes del mod le preguntan (precio, enfriamiento, paga de encargos y experiencia). Lo que hiere un accesorio no activa los demás (`striking`).
- `TrinketSources` tiene lo que se vende, lo que premia una hazaña (el logro que lo dice, una sola vez por jugador), el del festival y el del mercader ambulante. `TradeCatalog.withWares` añade los que se venden a las tiendas, también a las de un `trade.json` anterior (`goods_version`). Lo que pide fabricar uno nunca supera lo que ya pedía el taller, porque `NpcLogistics` guarda en cada taller cuatro veces su receta mayor. `VillagerRoomMixin` da a los vecinos 12 huecos.
- `tools/accessory_data.py` escribe las ranuras, las etiquetas, las recetas y los modificadores de botín (`TrinketLoot`, tipo `medievalrpg:found`) de los que se encuentran. No se tocan las tablas de Minecraft.
- `tools/accessory_shapes.py` define con cajas cómo se ve cada uno puesto, y `tools/accessory_art.py` pinta sus texturas y sus iconos y escribe `accessories/shapes.json`. `TrinketShapes` lo lee al cargar los recursos y `TrinketLayer` lo dibuja: lleva cada esquina de la superficie de una persona a la del modelo que lo viste, sin deformar los adornos. Las capas se doblan por pliegues.
- `TrinketClient` mueve al jugador (segundo salto y planeo), muestra lo que oye el amuleto y aparta la tecla de Curios si coincide con la del poder.

## Armas

Están en `arsenal`:

- `Kind` son los tipos, `Make` los materiales y `Relic` las que tienen nombre. `Arsenal` registra las combinaciones que admite `Kind.comesIn`: las armas sencillas (`simple`), de todo; las demás, desde `Kind.LEAST`. Las que dejaron de existir tienen un alias a la de ese material. Un objeto que implementa `Armed` dice de qué tipo y material es, y así lo reconocen el resto del mod, los movimientos de las razas y el armario.
- `Fighting` tiene lo que hace cada tipo. Solo lo activa el golpe que da un jugador con la mano (`AttackEntityEvent` en el mismo tick); lo que se deriva de él no activa nada más (`nested`). `RelicPowers` tiene los poderes de las que tienen nombre, y `RelicSources` y `ArsenalLoot`, de dónde salen.
- `tools/arsenal_art.py` pinta las imágenes y escribe los modelos; los de la mano, mucho mayores en las armas largas, salen de `HELD`. `tools/arsenal_data.py` escribe recetas, etiquetas, menas y botín, y `tools/arsenal_words.py`, los textos. Leen los nombres de los `enum` de Java.

`Forging` tiene todo lo que se hace en la mesa de armero: `works(tipo, metal)` da los pasos de un arma, con lo que pide cada uno, y el último es el arma. No son recetas de Minecraft, así que no salen en el libro de recetas. En JEI las enseña `client/jei` con lo que da `Forging.all()`; JEI es opcional (`compileOnly`) y es él quien busca y carga `JeiRecipes`, así que nada más del mod puede nombrar esas clases. `WeaponTableMenu` no guarda nada: cada botón lleva el arma y el paso, y el servidor los vuelve a calcular antes de gastar lo que lleva el jugador. El coste en metal de cada tipo está en `Forging.metal`, y la parte que es acero en las de diamante y mithril, en `Forging.core`. Al cambiar un precio de `RelicSources.WARES`, el anterior va a `BEFORE` y sube `GOODS_VERSION`, para que lo reciban los `trade.json` ya escritos. Las piezas se dibujan solas con los trazos de cada arma (`head`, en `tools/arsenal_art.py`).

Los golpes son del mod:

- `Style` dice cómo pega cada arma: sus golpes en orden (`ACROSS`, `BACK`, `DOWN`, `POINT`), el ancho del arco, la parte que reciben los que no son el objetivo y cuánto tarda en caer (`lands`, según la velocidad del arma). También cubre las espadas, las hachas, la maza y el tridente de Minecraft y los de otros mods.
- `StrikeClient` sustituye al clic cuando se lleva un arma, salvo que haya un bloque delante y ningún enemigo en la zona. Pide el golpe (`Strikes.Ask`) y lo dibuja. `Strikes.begin` comprueba en el servidor que toca, avisa a quienes lo ven (`Strikes.Shown`) y, cuando cae, busca a quién alcanza desde donde esté mirando entonces.
- Cada alcanzado recibe un `Player.attack` normal, así que los encantamientos y los poderes de cada tipo siguen igual; `Fighting` baja el daño de los demás con `Strikes.share`, y los poderes de las armas con nombre solo saltan en el primero. `PlayerBlowMixin` hace que el golpe valga lo que valía al empezar.
- Con un arma de una mano en cada mano se turnan. Mientras cae el golpe de la segunda, las dos se intercambian, para que todo lo que mira la mano principal vea la que pega.
- `Fighting` quita el barrido y el crítico de saltar de Minecraft.
- Better Combat está declarado incompatible: golpearía dos veces.

## Interfaz gráfica

Todas las pantallas del cliente heredan de `client/gui/MedievalScreen`. La clase oscurece el mundo, centra la ventana con `layout(ancho, alto)`, dibuja el panel y pone el título en una cinta que se puede cambiar con `heading()`. Los elementos comunes están en `client/gui`:

- `MedievalGui`: sprites, colores (tinta, carmesí, dorado, crema) y utilidades para dibujar el panel, el hueco hundido, la cinta, el separador, la barra, las filas alternas, los párrafos y los importes con iconos de monedas.
- `MedievalButton`: botón de madera tallada con estados normal, resaltado e inactivo. Con `selected(true)`, una pestaña activa conserva el ribete dorado.
- `MedievalEditBox`: casilla de texto escrita a tinta sobre un hueco de pergamino.
- `MedievalTooltips`: tiñe los tooltips mediante `RenderTooltipEvent.Color`, solo dentro de las pantallas del mod. En 1.21.1 el fondo del tooltip no admite sprites.

Los sprites están en `assets/medievalrpg/textures/gui/sprites` y usan el escalado de GUI de 1.21 (`nine_slice` o `tile` en el `.png.mcmeta`). Son pixel art original y se generan con `python3 tools/gui_art.py sprites madera <carpeta>`. El mismo script genera las maquetas de comparación con `mockup <estilo> <archivo.png>`, y conserva las paletas de los estilos descartados («piedra» y «codice»). El HUD de nivel usa el sprite `hud`. `FoundationChecks` comprueba que existe cada sprite de `MedievalGui.SPRITES` y que el tamaño declarado en su `.mcmeta` coincide con el de la imagen.

## Gremios y contratos

`npc/NpcGuilds` guarda en `medievalrpg_guilds` (Overworld) un gremio por centro de aldea: tesorería, último día de reposición, próxima publicación y miembros con su reputación. El rango se calcula al vuelo con `GuildCatalog.rank`. `NpcGuilds.tick` corre con el reloj de los encargos: cuando le toca a un gremio con maestro vivo, `post` sortea un contrato que no esté ya publicado y `publish` lo crea como `NpcErrands.Errand` con `contract = true`, el rango y la reputación, y aparta la recompensa de la tesorería.

En `NpcErrands`, los contratos no cuentan para los límites de los encargos personales y su dador es el maestro del gremio; si muere, `update` pasa el contrato al nuevo maestro de la aldea. Al caducar o fracasar, el dinero vuelve a la tesorería (`NpcGuilds.refund`). `accept` exige inscripción y rango (`contractProblem`), y aceptar o entregar requiere estar junto al maestro o al tablero desde el que se abrió el diario (`Source`). `turnIn` suma la reputación del contrato, o 2 por un encargo personal de la aldea. El tablero (`GuildBoardBlock`) llama a `NpcErrands.openBoard`, que busca la aldea más cercana en 128 bloques. Si no hay ninguna, abre las misiones de clase como antes. El diario recibe un `ErrandPackets.Guild` con el rango y la reputación, y las acciones `JOIN`, `LEAVE` y `CLASS_QUESTS`. Un contrato publicado pone `MARK_GUILD` («!» azul) sobre el maestro.

## Encargos de los aldeanos

Tipos: `gather` y `craft` (se entregan objetos), `hunt` (cuentan las muertes en `onKill`), `explore` (el destino `x,z` se sortea al ofrecer) y `visit` (el destino es el UUID de otro residente; `people` elige familiares o vecinos). Los de viaje pasan a `READY_TO_TURN_IN` en `update` cuando `arrived` ve al jugador junto al lugar o la persona, y fracasan si la persona muere. `choose` triplica el peso según el carácter (`traits`) y los hijos pequeños (`with_children`).

`sendTargets` envía al dueño, solo cuando cambian, los puntos de sus encargos (`ErrandPackets.Targets`): el lugar, la persona (redondeada a 4 bloques) o el que lo encargó cuando ya se puede entregar. Solo se sitúan aldeanos cargados. En el cliente, `XaeroErrandTargets` es el proveedor de mapas de Xaero's Minimap: convierte la lista en waypoints de terceros (origen `medievalrpg:errands`) y no toca clases de Xaero si el mod no está cargado o si su API falla; las marcas y el diario siguen funcionando sin él. JourneyMap no tiene adaptador.

`npc/NpcErrands` es el motor de la fase 12. Sus datos se guardan en `medievalrpg_errands`, dentro del almacenamiento del Overworld: el reloj, la próxima ronda, los encargos abiertos y el último aldeano que ofreció uno en cada aldea.

- **Reloj.** `onServerTick` suma uno por tick de servidor. No avanza con el servidor apagado ni con la partida pausada en un jugador, y la hora del día no le afecta. Cada ronda programa la siguiente a partir del reloj actual, así que una pausa larga nunca genera varias rondas seguidas.
- **Ronda.** Las aldeas son los centros (`Resident.village`) de los residentes adultos vivos. En una aldea activa se eligen candidatos: adultos sin encargos abiertos, con alguna definición para su rol, quitando al último que ofreció si hay más. `choose` sortea la definición por peso, y triplica el peso de los materiales de una receta del taller (`trade.json`) que el aldeano tenga cargado y con menos del doble de lo que pide la receta. Si no hay candidato, la ronda se salta y se registra el motivo en el nivel debug.
- **Dinero.** Si el capital del aldeano cubre la recompensa, se aparta de ese capital (`funded`) y se devuelve si el encargo caduca o fracasa. Si no, la recompensa es dinero nuevo de la aldea. Es la única fuente de dinero de los encargos, y está acotada por el intervalo y los límites.
- **Estados.** `AVAILABLE` → `ACCEPTED` al aceptarlo. Un encargo de entrega pasa a `IN_PROGRESS` o `READY_TO_TURN_IN` según lo que el jugador lleva encima, revisado cada segundo. Uno de caza avanza con `LivingDeathEvent` cuando el jugador es el atacante. Al final queda en `COMPLETED`, `FAILED` o `EXPIRED`, y en ese momento se borra: un ID nunca vuelve a estar disponible. La autoridad es siempre el servidor, que acepta, entrega y abandona en su propio hilo; por eso dos jugadores no pueden aceptar la misma oferta.
- **Entrega.** Se comprueba que el aldeano está cargado y a menos de 8 bloques. `Wallet.exchange` quita los objetos y paga de forma atómica. Después se dan la XP y la amistad, y lo entregado se guarda en el inventario del aldeano si cabe.
- **Red.** `ErrandPackets` tiene cuatro paquetes: `Journal` (el diario y las ofertas del aldeano), `Action` (aceptar, entregar o abandonar), `OpenJournal` (tecla J) y `Marks` (las marcas sobre los aldeanos a menos de 64 bloques). `Marks` solo se envía cuando la lista cambia, y solo incluye las ofertas públicas y los encargos del propio jugador.
- **Cliente.** `ErrandClient` dibuja las marcas en `RenderLivingEvent.Post` con `Font.drawInBatch`, orientadas a la cámara. `ErrandScreen` muestra el diario y descuenta los tiempos localmente.

## Aldeas de cada raza

`data/medievalrpg/village/cultures.json` da a cada raza un hábitat (`Culture.Habitat`), un peso para las aldeas del mundo y los biomas (etiquetas) donde vive. `Settlements` (datos guardados `medievalrpg_settlements` del Overworld) registra todas las aldeas del mod por su centro: raza, hábitat, si es la inicial de su raza, caja de distrito (`radius`, `below`, `above`), aparición, entrada, residentes, marcadores del mapa, puntos de patrulla y granjas. La aldea inicial del formato anterior (`StarterVillageData`) se importa como inicial humana (`legacy`). Los residentes siguen apuntando a su aldea por el centro (`Resident.village`), y `Settlements.raceOf` da la raza con la que nacen sus vecinos.

`StarterSettlement` prepara una aldea inicial por raza, la primera vez que un jugador la elige (`requestStarter`; los mundos nuevos preparan la humana al arrancar), con estado `PREPARING` o `FAILED` por raza. Los humanos usan la búsqueda y el trazado de Towns and Towers de siempre. Las demás razas usan `ProceduralSettlement.Search`: recorre anillos de candidatos cada 64 bloques alrededor del spawn en otros hilos, juzga cada candidato solo con el ruido del generador (`getBaseHeight`, bioma sin cargar) y prueba los mejores tras cargar la zona con tickets de región. La creación de personaje espera a que la aldea de su raza exista. `/rpg settlements build <raza>` pide una aldea mediana cerca y `/rpg settlements starter <raza>` prepara la inicial de esa raza.

`ProceduralSettlement.Search` juzga cada anillo en el ejecutor de fondo, porque solo lee el ruido del generador; el hilo del servidor reparte los sitios y recoge el resultado. Mira antes el bioma, que cuesta mucho menos que una altura. Para los gigantes sube desde cada sitio hasta la cima por pasos de 16 bloques y puntúa lo ancha que es. Con `insist` (aldea inicial y comando) guarda también los 12 mejores sitios no ideales y los prueba si el radio se agota. Las aldeas de exploración no insisten.

`ProceduralSettlement.Size` fija los edificios: la inicial tiene ayuntamiento, mercado, herrería, posada, cuartel, gremio, almacén, dos granjas y 28 casas (8 los gigantes); la del mundo, mercado, herrería, posada, gremio, cuartel, granja y 9 casas (4). `VillageStyle` da los bloques y la escala de cada hábitat, y su `Stature` la altura de las salas y las puertas según el tamaño de sus habitantes: `SMALL` (enanos y goblins: techo de 3, puerta de 2), `NORMAL`, `TALL` (orcos y hombres bestia: techo de 5, puerta de 3) y `GIANT` (techo de 8, puerta de 4 de alto y 3 de ancho, sin hoja de puerta). `RaceHouses` levanta las casas de superficie con uno de los cuatro diseños de cada cultura (`Design`: muros, zócalo, franja, esquinas, tejado `GABLE`, `HIP`, `CONE`, `FLAT` o `TENT` y detalles como tronco, chimenea, calaveras, enredaderas, flores, antorchas y estandartes), decora los interiores (`decorate`: alfombra y muebles del oficio, lejos de la puerta, el puesto y las camas) y da acabados distintos a las salas excavadas (`dressCarved`). `ProceduralRooms` levanta casas y salas excavadas, puertas, camas, puestos de trabajo (`stationBlock`) y campos de trigo.

- `SurfaceLayout` (arboleda, campamento, chozas y cumbre): plaza redonda, de 2 a 5 calles que buscan el camino más llano hasta el borde (Dijkstra) y casas a lo largo de ellas, mirándolas. Usa el mismo mapa de alturas que las cavernas (`CavernPlan`): plaza, calles y parcelas fijan su altura y el terreno de alrededor se nivela para no subir más de un bloque por bloque. Nada se toca hasta que cabe la aldea entera. `SurfacePlaces` pone el centro de la plaza, los lugares con botín, árboles, farolas y arcos.
- `CavernLayout` (fortaleza, madriguera, caverna y ciudad gnoma): planifica en un `CavernPlan` (columnas abiertas, suelo, techo, fluidos, caminos y zonas ocupadas) el contorno, la entrada (túnel con puerta o escalera de caracol), río, caminos, parcelas y lugares especiales (`CavernPlaces`); si no cabe, crece hasta un 34 % y vuelve a probar, y después excava. La roca de alrededor se recubre para que el agua y las cuevas vecinas no entren. `CavernLook` elige entre tres paletas por cultura.
- Las casas salen de `RaceHouses` (`Design`: forma del tejado y bloques). Los bloques se ponen sin avisar a los vecinos y `ProceduralRooms.settle` une al final escaleras, vallas y muros. El botín lo asigna `ProceduralRooms.loot`; las tablas las genera `tools/village_loot.py`.

`WorldVillages` reparte aldeas medianas al explorar: el Overworld se divide en celdas de 640 bloques y cada una tiene un punto fijo según la semilla (`spot`), con un margen de 1/5. Cuando un jugador se acerca a 320 bloques del punto de una celda sin visitar, se busca sitio en 192 bloques alrededor para la cultura sorteada por peso entre las que viven en ese bioma (humanos si no encaja ninguna; nada en océanos, ríos y playas), a 360 bloques como mínimo de otra aldea. Las caravanas viajan a la aldea del mod más cercana entre 160 bloques y su alcance.

`NaturalVillages` reconoce las aldeas ajenas por la etiqueta `medievalrpg:natural_village` (`#minecraft:village` y `#towns_and_towers:town`). `VillageSetsMixin` quita del mundo los conjuntos formados solo por aldeas, así que `/locate` tampoco las busca, y `VillageGenerationMixin` impide que se genere una aldea que comparta conjunto con otras estructuras. `MedievalVillagers.onJoin` rechaza todo `Villager` nuevo sin `NPC_IDENTITY`; los cargados de disco se conservan. El código que cree un aldeano debe ponerle la identidad antes de añadirlo al mundo. En los tests, `TestVillagers.spawn` añade aldeanos sin identidad como si vinieran de un mundo guardado.

## Modelos de las razas

`tools/race_models.py` describe cada raza y sexo como cajas sobre los huesos humanoides (cabeza, cuerpo, brazos y piernas, más orejas, barbas, colmillos, hocicos, colas, faldas, cinturones, hombreras o capas colgadas de ellos). El pelo va en el hueso `hat` como una capa medio píxel más grande que la cabeza, igual que la capa de sombrero de una skin, con huecos donde se ve la cara. Los brazos siguen la disposición vanilla (pivote un píxel fuera del hombro), para que los objetos y el brazo en primera persona caigan donde Minecraft los espera. Cada caja se pinta con plantillas de píxeles: una cara dibujada píxel a píxel por raza y sexo, y bandas o rejillas para la ropa, de modo que cinturones, puños y botas casan entre cuerpo, brazos y piernas. Los tokens de color tienen textura propia (mechones en pelo y pelaje, trama en tela, moteado en cuero, brillo en metal) y luz desde arriba. De esa descripción saca los proyectos de Blockbench (`art/blockbench/<raza>_<sexo>.bbmodel`, formato Modded Entity con UV de caja), una textura base y una máscara de 128×128 por modelo (`textures/entity/race/`), tres peinados por modelo y las barbas de humanos, enanos y gigantes, vistas previas de frente, tres cuartos, perfil y espalda (`art/blockbench/previews/`, dibujadas con un pequeño renderizador con búfer de profundidad que aplica la UV de caja igual que Minecraft) y `RaceModelLayers`, con las mismas cajas como `LayerDefinition`, los pivotes de cada hueso y la longitud de los brazos. Si se retoca un modelo en Blockbench, hay que llevar el cambio al script (o exportar desde Blockbench) para que el juego lo use.

El generador crea un codo dentro de cada brazo y una rodilla dentro de cada pierna. El antebrazo lleva puño, palma, dedos y pulgar. La parte inferior de la pierna lleva la bota y la puntera. Las túnicas de clase conservan la cintura en el torso y reparten la tela entre los muslos y las rodillas. En reposo se solapa una fila de textura a cada lado del corte y las superficies tienen distinto grosor para evitar parpadeos.

`RaceModel` extiende `HumanoidModel`, pero no usa sus animaciones. `RaceMotion` calcula la postura completa y `RaceModel.pose` la pasa a los huesos. `translateToHand` sigue el codo, compensa la longitud del brazo y el centro de la palma y aplica el giro de la muñeca. La mano en primera persona conserva el eje de la cámara. El creador usa la pose fija de `standStill`.

Una postura es un `float[30]` (`Joints`: brazos con codo, giro del antebrazo y muñeca; piernas con rodilla; tronco, cadera, cabeza y desplazamiento). `RaceMotion` la compone por capas: marcha, gesto de reposo, situación (aire, escalada, agua, nado, montura, planeo, sueño), lo que lleva en las manos, uso del objeto, golpe y daño. Después la mezcla con la última postura mostrada, para que ningún cambio salte, y coloca la cadera según la suela más baja.

- `MotionStyle` tiene un estilo por raza y sexo (20, con los trolls de los fortines): peso, respiración, tres filas de marcha (quieto, caminar, correr), ritmo de los golpes, golpes con hoja, con arma pesada y con los puños, y gestos. Los valores de las filas se explican en el propio archivo. Entre caminar y correr se decide por la velocidad real y no por la intensidad del juego, que apenas cambia (0,86 y 1).
- `Move` define los golpes y las faenas como posturas clave de una persona diestra; `Joints.mirror` da las de una zurda. El daño se aplica al pulsar, así que ningún golpe tarda más de 3,8 ticks en llegar, tampoco los de las razas pesadas.
- `MotionState` guarda, por entidad y con claves débiles, lo que una postura no puede deducir de un instante: el combo, el golpe en curso, el tiempo en el aire y la última postura. Si la mano se mueve sin pausa (picar, talar, cavar) pasa a un movimiento continuo.
- `Actor` es la entrada del cálculo y no depende del mundo; `Actors` la rellena desde la entidad. Las pruebas usan `Actor` directamente.

Las armas a dos manos se sujetan con las dos: `Helper` busca el punto del asta más cercano a la otra mano y dobla el brazo hasta él con `Reach`, que resuelve hombro, codo y puño. `Grip` dice dónde va esa mano en cada tipo. El juego sujeta el arma con la cara plana hacia los lados, lo que solo vale para un golpe desde arriba: cada postura de un tajo dice cuánto gira el arma sobre su propio eje (`Move.edge`, `Joints.RIGHT_EDGE`) para que el filo vaya por delante, y `MotionChecks.edges` lo mide en todas las razas y con las dos manos. Los golpes con arma de `Move` pasan por sus posturas con una curva continua (`Curve`); los de puños y las faenas conservan sus pausas. Para pasar un giro a los ángulos de un hueso se usa `Reach.angles`: la función de JOML 1.10.5 da ángulos equivocados cuando hay giro en varios ejes.

En primera persona, `FirstPersonArmsMixin` cambia las manos vacías y los golpes con arma. `FirstPersonFists` dibuja los brazos de la raza rectos, desde fuera de la vista hasta el puño, y cada mano lleva su propio tiempo. El arma la dibuja el juego donde siempre y `FirstPersonCut` la mueve cogida por la empuñadura: cuatro golpes (ida, vuelta, desde arriba y de punta), cada uno un arco en un plano, con el filo siempre hacia donde avanza la hoja, la hoja un poco por detrás de la mano y empezando desde donde quedó el anterior. Por lento que sea coger impulso, el corte dura poco. Mientras dura, `NpcClient.renderGrip` dibuja el brazo de la raza en la empuñadura, y el otro más abajo si el arma es a dos manos. Al acabar, el arma sale de la vista por su peso y se levanta desde abajo, más despacio cuanto más pesa (`MotionState.heft`). Picar bloques y las herramientas siguen con el balanceo del juego. El golpe con arma lo dice `RaceModel.strikes`, el mismo que usa el servidor para saber a quién alcanza (`Move.of`), y cae cuando llega el daño. Los puños y los demás personajes los elige `MotionState.next`: un jugador alterna el izquierdo y el derecho, y los demás recorren todos los de su estilo.

`MotionChecks` prueba las combinaciones de cuerpo y clase sobre las mismas piezas que se usan al dibujar.

`NpcRenderer` dibuja a los aldeanos del mod con el modelo de su raza y sexo (`RaceModels.key`; las razas sin modelo usan el humano), con capa de armadura y objeto en la mano. Las skins por URL siguen en el código pero los NPC ya no las usan. Para los jugadores, `RaceLooks` manda la raza de cada jugador (`medievalrpg:race_look`) a él mismo y a quien lo ve, al entrar, reaparecer, cambiar de dimensión y al empezar a seguirlo. En el cliente, `NpcClient` cancela `RenderPlayerEvent.Pre` y `RenderArmEvent` de los jugadores con raza conocida y los dibuja con `RacePlayerRenderer`. El protocolo de red pasa a la versión 17.

### Armadura

`tools/race_models.py` exporta en `RaceModelLayers.BONE_SIZES` el tamaño de la cabeza, el cuerpo, los brazos y las piernas de cada modelo. `RaceArmorModel` conserva las piezas de cabeza y torso, divide los brazos y las piernas de la armadura estándar en dos tramos y mantiene las coordenadas de textura de las suelas y los guantes. Al construir el modelo se ajustan los tramos a las medidas de cada raza. `RaceModel.copyPropertiesTo` copia la postura y `fit` aplica las escalas de cabeza y cuerpo y los ángulos de codos y rodillas. Para modelos humanoides externos sin esas articulaciones, `fit` conserva el ajuste por escala de las extremidades. `RaceModel.wearing(casco, peto)` oculta las piezas que atravesarían la armadura: lo que cuelga de la cabeza en los atuendos, cintas, plumas, diademas y cuernos, crestas y moños, y hombreras, púas, cuellos y capuchas bajo el peto. `RaceArmorLayer` extiende `HumanoidArmorLayer` y no dibuja las ranuras ocultas. El jugador guarda las ranuras ocultas como bits en el adjunto `HIDDEN_ARMOR`, que viaja en `RaceLooks.Look`. `ArmorToggles` añade al inventario un botón de ojo por ranura, que manda `RaceLooks.HideArmor` y cambia la vista al momento. El servidor cambia el bit y lo reenvía a quien ve al jugador. El protocolo de red pasa a la versión 20.

### Apariencia del personaje

La apariencia se elige al crear el personaje y queda fija. `CharacterAppearance` guarda el cuerpo (hombre o mujer), la complexión y la estatura (0–4), las proporciones de hombros, cintura, caderas y busto (`shape`, 0–4), seis colores RGB (piel, pelo, ojos, ropa, ropa 2 y color de las marcas) y nueve elecciones (peinado, barba, nariz, orejas, accesorio, ojos, cejas, boca y marcas, 0–63). El valor −1 en un color o una elección significa «lo de la raza», así que una apariencia vale para cualquier raza. Se guarda dentro de `CharacterIdentity` (campo `appearance`, con `colours` y `looks`; de los personajes guardados antes solo se conserva el sexo). Viaja en `CharacterPackets.Create`, que el servidor rechaza si algo se sale de rango, y en `RaceLooks.Look`, que ahora lleva también la clase para dibujar su ropa. El protocolo 21 añade cuatro bytes para las proporciones. Los perfiles anteriores sin `shape` usan el nivel central de su raza para cada medida.

`tools/race_models.py` genera para cada modelo grupos de huesos opcionales con prefijo: peinados `s<n>_`, barbas `b<n>_`, narices `n<n>_`, orejas `e<n>_`, accesorios `a<n>_` y atuendos `o<n>_` (0 es la ropa de diario y después las clases, con los nombres de `RaceModelLayers.NAMES`, con piezas de ropa adaptadas a la raza y al cuerpo). Las barbas son cajas apiladas sin texels transparentes. La cara se pinta sin rasgos en la textura base. Una hoja de sellos (`<modelo>_face.png` y su máscara) tiene una fila por tipo (marcas, cejas, ojos, boca) y una columna por variante, cada celda del tamaño del frente de la cabeza. `RaceModelLayers` publica cuántas opciones tiene cada grupo (`GROUPS`), dónde está la cara y cuántos sellos hay (`FACES`), sus nombres (`NAMES`), la apariencia por defecto de cada modelo (`DEFAULTS`) y las rutas de los huesos opcionales (`OPTIONAL_PARTS`).

Cada combinación de raza y clase tiene un patrón de pecho de siete columnas por seis filas en `CHEST_PANELS`. La función `outfit_library` adapta el patrón, las mangas, las botas y los adornos en relieve al cuerpo de cada modelo. Al cambiar de atuendo, `RaceModel.setLook` oculta el pelo y los accesorios que atraviesan la capucha o el sombrero sin alterar la selección del jugador. En `race_appearance.json`, `races.<raza>.classes.<clase>` define los dos tintes iniciales de cada conjunto. Si se omite la entrada, se usa el par de `classes.<clase>`.

En Cuerpo, la complexión y la estatura se combinan con el ancho de hombros, cintura y caderas. El ajuste de busto aparece al elegir el cuerpo femenino. El nivel 0 deja el frente plano. El nivel 2 de cada control corresponde al corte de la raza. «Restablecer proporciones» recupera los seis valores centrales sin cambiar la cara o los colores. Los ajustes son visuales y no alteran las dimensiones de colisión. El servidor y los clientes deben compartir el protocolo 21.

Los diez atuendos de clase tienen tres partes de torso para ajustar por separado los hombros, la cintura y la cadera. El panel frontal inclinado de la variante femenina hereda el diseño de la prenda y se oculta cuando se muestra la pechera. El atuendo cotidiano de los aldeanos conserva sus proporciones originales. Los modelos se reutilizan entre entidades, por lo que `RaceModel.setLook` vuelve a aplicar el corte al cambiar de aspecto. Como las proporciones solo afectan a la geometría, no se crean texturas por cada combinación de medidas.

`Looks` traduce una apariencia a un modelo: resuelve −1 con los valores por defecto y recorta cada número a las opciones del modelo. `RaceModel.setLook(look, atuendo)` muestra los huesos elegidos y escala el cuerpo, los brazos y las piernas según la complexión (con `ModelPart.xScale`, separando los brazos lo que se ensancha el cuerpo). Los renderizadores escalan según la estatura (±3 % por paso). Las razas con `height_step` en `catalog.json` (solo los enanos, 0,075 bloques por paso) son la excepción: `Race.scale(estatura)` cambia el tamaño real en el servidor, para jugadores y aldeanos, y `Looks.height(modelo, apariencia)` no añade nada al dibujo. La estatura de un aldeano sale de su UUID con `CharacterAppearance.villager`, igual en el servidor y en los clientes, y su escala se revisa cada vez que entra en el mundo. `RaceTextures` compone en el cliente: copia los sellos elegidos sobre la cara y pinta cada texel de la máscara (rojo = canal: piel, rubor, labios, pelo, ojos, ropa, ropa 2, pelaje claro o marcas; verde = brillo × 128) con el color elegido. Rubor, labios y pelaje claro se derivan de la piel con la misma aritmética que el generador. La caché conserva las 160 texturas más recientes y protege todas las usadas en los últimos 10 segundos. Cada tick del cliente libera hasta 16 texturas sobrantes, empezando por las que llevan más tiempo sin usarse. Al salir del mundo se vacía la caché. Los colores de muestra y los colores de cada clase están en `assets/medievalrpg/race_appearance.json`. Los aldeanos sacan su apariencia del UUID (`RaceTextures.villager`), con colores de las muestras de su raza, y visten el atuendo 0.

La pantalla de creación (`CharacterCreationScreen`) muestra la raza, clase, cuerpo y atributos a la izquierda, el personaje en el centro y cinco pestañas de apariencia a la derecha (Cuerpo, Cara, Pelo, Ropa, Marcas). El personaje empieza de frente y conserva el ángulo elegido. Al arrastrar en horizontal se gira. La rueda sobre el personaje amplía la zona señalada entre 1× y 5×. Con la vista ampliada, arrastrar en vertical desplaza el encuadre. El clic derecho restablece la vista. Cada elección es una cuadrícula de cabezas en 3D recortadas con scissor, con su nombre al pasar el ratón. Cada color es una fila de muestras cuya última casilla abre un selector HSV (cuadro de saturación y brillo hecho con columnas `fillGradient` y barra de tono). La columna se desplaza con la rueda. Los tintes de la ropa se actualizan al cambiar de raza o clase hasta que el jugador elige sus propios colores. `DevShots` (variables `MEDIEVALRPG_DEVSHOTS`, `_DEVLOOK`, `_DEVTAB`, `_DEVCLASS`, `_DEVPICKER` y `_DEVANGLES`) abre la pantalla con una apariencia dada y guarda capturas para revisarla sin mirar la ventana.

### Modelo o skin, y armario

Cada jugador decide cómo se dibuja **su** personaje y todos lo ven así. Las dos opciones (`raceModel` y `modMotion` de `HudSettings`) viven en la configuración del cliente, para que valgan en cualquier mundo; `RaceLooks.DrawAs` las manda al entrar y al cambiarlas, el servidor las guarda en `DRAWN_AS` y `RaceLooks.Look` las reparte. Con su skin, `NpcClient.modelKey` devuelve null y el juego dibuja al jugador, su mano y su armadura real; `HiddenArmorMixin` respeta las piezas ocultas y `ArmorDetailLayer` y `GadgetLayer` se añaden también al dibujo normal. Con las animaciones de Minecraft, `RaceModel.moveAsPerson` usa las del juego sobre los huesos de la raza y `motionKey` apaga los golpes en primera persona.

Con el modelo de la raza **no se dibuja la armadura real de los jugadores** (los aldeanos sí la llevan). `Wardrobe` guarda los aspectos desbloqueados y el elegido por parte del cuerpo: se desbloquean en `LivingEquipmentChangeEvent`, el servidor comprueba cada elección y la clave es el objeto, con `#presa` si es equipo de cazador con esencia, o `boss:nombre` para las armas de los jefes. `Outfit` es lo que se luce (aspecto y tinte por `Part`), y es también lo que se guarda con nombre y lo que se manda a los demás. `WeaponLookMixin` cambia el arma dibujada en la mano por otra de su mismo tipo. `ArmorLookLayer` los dibuja sobre la ropa de la clase.

`tools/armor_looks.py` es la fuente de los diseños: cajas por clase y parte escritas para un cuerpo humano, adornos y superficie por tipo de armadura y paletas. `ArmorLooks` las ajusta a cada raza (dentro del cuerpo se estiran con él, fuera conservan el grosor) y pinta la textura con la paleta y el tinte de la ropa del jugador. Una armadura desconocida usa el tipo `plain` con los colores de su icono; para darle uno propio se añade su material a `KINDS`.

## Capital

`Capital` busca el sitio en el ruido del generador (sin cargar chunks), por anillos desde el punto de aparición y con un tope de 5 ms por tick. Los anillos son cuadrados y los sitios se ajustan a una rejilla, así que `inRange` comprueba la distancia real de cada uno (1000–3200; sin mínimo si la pide un comando). Los chunks donde podría empezar una aldea vanilla se piden sin esperar por ellos. Descarta sitios con mucha agua o desnivel, cerca de otra aldea, con una aldea vanilla o con chunks habitados más de 60 s. Guarda el sitio en `Settlements` (`capital_site`) antes de poner el primer bloque: si el servidor se detiene a medias, al arrancar vuelve a construir la misma ciudad desde el principio. `WorldVillages` no usa sitios a menos de 360 bloques.

`CapitalLayout` divide la obra en trabajos pequeños (terreno por trozos de 8×8, torreones, puertas, rebanadas de la torre, casas) que `Capital` ejecuta 14 ms por tick. Los tickets de los chunks se sueltan cuando termina su luz (`ProceduralSettlement.whenLit`); si se soltaban antes, algunos se guardaban a oscuras. Lo mismo se aplica ahora a las aldeas del mundo.

Las aldeas también se construyen por trabajos (`Works`), 12 ms por tick. Primero se planea la aldea entera sin tocar nada, y luego los trabajos se hacen siempre en el mismo orden, con lo que el resultado no depende del reparto. Cada obra lleva su propia lista de bloques por unir (`ProceduralRooms.joining`), para no mezclarse con otra simultánea. `Search.release` termina una obra a medias, porque tras un reinicio no se podría retomar. El plan de un pueblo humano solo necesita las alturas del terreno, así que se calcula en otro hilo (`StarterSettlement.surveyAside`).

El `Settlement` de la capital lleva `capital` y `sentries`. Un guardia cuyo puesto de trabajo está en `sentries` no patrulla ni descansa (`NpcGuards.keepPost`), y su sustituto hereda el puesto. `CapitalTower` expulsa a los jugadores del cilindro de la torre y aplica `NpcLaw.crime(..., "trespass")`. Deja pasar a quien cumple `RoyalQuests.mayEnter`. El estilo de las casas está en `VillageStyle.capital` y `RaceHouses.capital`; no depende de la raza salvo en la altura de techos y puertas.

## El rey

El paquete `king` reúne el camino hasta la habilidad definitiva. `RoyalState` (attachment `medievalrpg:royal`, se copia al morir) guarda por jugador el salvoconducto, la aprobación, el día del último duelo, la confianza, la misión en curso y el día en que se cumplió cada una. `KingCatalog` lee `data/medievalrpg/king/quests.json` del jar, igual en servidor y cliente. `RoyalQuests` valida cada paso y habla con el cliente mediante `RoyalPackets` (`royal`, `royal_open` y `royal_action`).

`King` corre en el servidor. Cada 40 ticks, si la capital existe y los chunks de la cima están cargados, hace la sala una sola vez (`RoyalHall.build`) y crea al rey si falta. `KingData` (`medievalrpg_king.dat`) recuerda su identidad, su entidad y si la sala está hecha, así que las capitales nuevas y las antiguas siguen el mismo camino, y si el rey desaparece vuelve el mismo. Es un `Villager` sin etiqueta de aldea: no está en `NpcPopulation`, no envejece y su cerebro no tiene comportamientos. La estatura extra es el factor `King.STATURE` sobre la escala de su raza.

La inmortalidad son dos eventos: `LivingIncomingDamageEvent` cancela todo golpe que no sea del rival del duelo, y `LivingDamageEvent.Pre` impide que el duelo mate a ninguno de los dos. El vacío y `/kill` funcionan. Los duelos están solo en memoria: si el servidor se para, el duelo se pierde y el día queda gastado.

Las habilidades definitivas están en `skills/ultimates.json`. `SkillCatalog.of` no las devuelve; se piden con `SkillCatalog.ultimate(clase)`. Un efecto principal y varios `extra` se aplican en orden. No se equipan: `SkillState.ULTIMATE` es la posición de su tecla. Su recarga es la única que se guarda, también al morir.

## Fortines y fortalezas

El paquete `stronghold` cambia las torres de saqueadores y las mansiones por estructuras propias. `StrongholdStructure` (`medievalrpg:stronghold`) es un tipo de estructura normal: biomas, frecuencia y aparición de tropas están en `worldgen/structure` y `worldgen/structure_set`, y `/locate` las encuentra. `plan` dice qué se construye, `from_origin` la distancia mínima al origen y `steepest` el desnivel admitido. La puerta mira al lado con mejor acceso.

`StrongholdPlans` dibuja cada plano en memoria (`Blueprint`) a partir de su clave (plan y semilla) y guarda los seis últimos. `FortPlans` tiene los ocho fortines, `BastionPlan` los bastiones de los jefes, `FortressPlan` las murallas y el torreón de la capital malvada, `DarkCity` los barrios y su estilo, y `Buildings` las piezas comunes. `DarkCity` da a cada barrio un oficio (`Trade`), coloca primero su edificio principal y luego casas, torres y adornos en rectángulos libres, con calles de al menos dos bloques entre ellos; por eso todo se alcanza a pie. Un edificio nuevo se añade ahí, con `place` y los pinceles `stone`, `roof`, `trim` y `glass`. `StrongholdPiece` copia en cada chunk la parte que le toca, con sus cofres y sus tropas. Una estructura no puede pasar de 8 chunks desde su inicio: la fortaleza ocupa justo ese límite (135 bloques).

`Faction` define razas, papeles y atuendos. `Renegade` es la entidad común y `Lord` la de los jefes: `LordKind` da a cada uno sus datos y `Fights` sus ataques. El papel y el puesto se guardan en el NBT; quien aparece después de la guarnición nunca es capitán. `RenegadeRenderer` usa los modelos de raza de `tools/race_models.py`.

La etiqueta `medievalrpg:replaced_by_strongholds` lista lo sustituido. `ReplacedSetsMixin` quita los conjuntos que solo contienen eso y `ReplacedGenerationMixin` lo impide en los mezclados. Hace falta porque Cristel Lib y Lithostitched cambian los conjuntos al arrancar. `StrongholdStructure.near` calcula desde la semilla si habrá una fortaleza cerca, sin generar terreno; lo consultan `Capital`, `ProceduralSettlement` y `WorldVillages`.

Cristel Lib copia `spacing` y `separation` a `config/cristellib/medievalrpg/structure_placement_config.json5` la primera vez y desde entonces manda esa copia: si se cambian en el JSON, hay que borrar ese archivo.

Las tablas de botín las genera `python3 tools/stronghold_loot.py`.

`Foes` es la gente de los fortines como objetivo de una cacería, para misiones de clase, del rey y contratos. Se pide por tipo, por una etiqueta (`#medievalrpg:raiders`, `stronghold_warriors`, `war_beasts`) o por lo que hace, `medievalrpg:captain` y `medievalrpg:shaman`, que no son tipos sino papeles. Al aceptar una, `StrongholdStructure.nearest` busca el fortín más cercano a partir de la semilla, sin cargar chunks y fuera del hilo del servidor. `StrongholdTests.huntsAskForWhoCanBeFound` impide que vuelva a haber un objetivo que no se pueda encontrar.

## Los dos bandos

`Allegiance` dice de qué grupo es una raza y `Side` por quién lucha un personaje (`CharacterIdentity.side`). `Sides` responde quién es de quién; no guarda nada propio.

`DarkCapital` convierte en `Settlement` (`dark`) la fortaleza generada cuando un jugador se acerca o alguien va a empezar allí: `StrongholdPiece.houses` dice qué casa es de quién y `ProceduralSettlement.inhabit` la puebla. `DarkThrone` (`medievalrpg_dark_throne`) cuida de que haya un solo Rey Oscuro y lo hace volver. `King` y `RoyalQuests` sirven para los dos reyes; las misiones salen de `quests.json` o `dark_quests.json` según el bando.

`NpcLaw.war` dice si una aldea y un jugador son enemigos. Entre enemigos no hay delitos: `wanted` es siempre cierto, y eso basta para que los guardias ataquen y las tiendas se nieguen.

`Siege` lleva los asedios en curso, solo en memoria: al cerrar el servidor se olvidan y los defensores guardados no vuelven a cargarse. No están en `NpcPopulation`. `Conquest` (`medievalrpg_conquests`) guarda las aldeas caídas: el NBT de sus vecinos y, por cada bloque cambiado, el que había y el que se puso. Al recuperarse solo se repone lo que sigue como lo dejó la ruina, así que no se pisa lo que haya construido un jugador. Los vecinos vuelven cuando su chunk está activo.

`Betrayal` guarda el juramento en los datos persistentes del jugador. `Foes.facing` traduce un objetivo de caza al bando de quien lo pide; lo usan las misiones de clase, los contratos, el rey y el cliente. Una misión nueva contra los fortines necesita además su título `.evil` si está en `ClassQuests.OF_WAR`.

Los iconos salen de `python3 tools/side_art.py`.

## Manual del aventurero

`manual/Manual` da el libro en `PlayerLoggedInEvent` a quien tenga personaje y no lo haya recibido, y guarda en el attachment `medievalrpg:manual` si se entregó y qué pasos están hechos. El attachment se copia al morir y solo se envía a su dueño. `Manual.done(jugador, paso)` marca un paso; lo llaman la conversación, la tienda, los encargos, el gremio, el reparto de atributos, las habilidades, el kit, el herrero, el yunque y el robot.

`ManualChapter` es el índice: cuántos párrafos tiene cada capítulo y qué teclas nombra cada uno. El texto está en los archivos de idioma (`manual.medievalrpg.<capítulo>.<n>`) y las teclas se insertan con `Component.keybind`. Para añadir un párrafo hay que declararlo ahí y escribirlo en los dos idiomas; `foundationChecks` falla si falta o si no nombra las mismas teclas. Una raza o clase nueva necesita su texto (`manual.medievalrpg.race.*`, `manual.medievalrpg.class.*`). `client/ManualScreen` dibuja el libro y calcula los atributos fuertes y débiles desde el catálogo de personajes. El icono sale de `tools/manual_art.py`.

## Logros

`tools/advancements.py` escribe toda la carpeta `data/medievalrpg/advancement`: un logro oculto por receta, que la pone en el libro, y la pestaña visible. Borra lo que no haya escrito él, así que se edita el generador y no los JSON. Los que ningún disparador de Minecraft puede reconocer los concede `Milestones`, que también da al entrar los que el estado guardado demuestra. Ninguno visible da recompensa (`AdvancementTests`).

## Runas de los enanos

Paquete `rune`. Las runas grabadas son el componente `medievalrpg:runes` (una lista de `Rune`) y sus efectos están en `RunePowers`; no miran la raza de quien lleva la pieza. `RuneSmith` tiene lo que solo hacen los enanos (encontrar piedras, aprender) y el grabado de los herreros, que es el servicio `engrave` de la tienda `dwarf_smithy`. El nivel de forja es el adjunto `forge` (`ForgeState`). La mesa usa `BenchMenu`, como las otras razas. El temple no cambia la durabilidad máxima, que se conservaría al mejorar la pieza a netherita: quita parte del desgaste en `ItemStackWearMixin`. Iconos y recetas: `tools/rune_art.py`; mesa y ventana: `tools/bench_art.py`.

## Especialidades del ingeniero

`robot/Specialty` reúne las cuatro, sus números y la elección (adjunto `specialty`; los tres rangos salen del nivel general, sin guardarse). El robot copia especialidad y rango de su dueño una vez por segundo y los guarda, para que no cambie de vida máxima con el dueño desconectado. `SteamRobot.cost`, `interval` y `craftedFor` aplican lo que cambia en los brazos; los inventos, en `Gnomes.craft`, `RivetTurret` y `Jetpack`. Los módulos exclusivos dicen su especialidad y su rango en `RobotModule`; `SteamRobot.opens` decide si funcionan, y uno que no toca se queda en su hueco sin efecto. Los módulos nuevos van al final de la lista, porque el robot manda su número al cliente. La mina andante es una `SteamMine` con patas. La pintura es una capa sobre cualquier chasis, que dibuja `tools/robot_art.py`.

## Iconos de habilidades y armas de los jefes

`SkillIcons` dibuja `textures/gui/skill/<clase>/<habilidad>.png` y, si falta, el objeto de `skills.json`. Los hace `tools/skill_icons.py` con los dibujos de `skill_pictures.py`. `BossWeaponLooks` envuelve el modelo ya cocinado de cada objeto base y solo cambia el de las pilas que reconoce `BossWeapon.of`, sin pisar los modelos de Minecraft. El atuendo del rey está en `king/RegaliaItems` y lo dibuja `tools/royal_art.py`.

## Objetos inutilizables

`item/Unusable` define el estado: el componente `medievalrpg:unusable` más el daño al máximo. `ItemStackWearMixin` lo pone en `ItemStack.hurtAndBreak`, en lugar de quitar el objeto, y lo borra en `setDamageValue` al reparar. Por eso cubre cualquier mod que gaste sus objetos con `hurtAndBreak`. Solo cuenta la marca, no el daño al máximo: así una batería vacía de otro mod sigue funcionando a su manera.

El mismo mixin anula usar, picar, golpear y las `ItemAbility`. Los atributos y los encantamientos se quitan con los eventos `ItemAttributeModifierEvent` y `GetEnchantmentLevelEvent` (quedan Reparación y las maldiciones). El resto son casos que el juego trata aparte: `SunHelmetMixin`, `WolfArmorMixin`, `UnusableWeaponMixin` (maza), `UnusableToolDropsMixin` (botín del bloque) y `UnusableDispenserMixin`. `client/UnusableOverlay` dibuja el velo rojo. El código propio que mire un objeto equipado sin pasar por esos métodos debe preguntar a `Unusable.is`.

## Cerraduras y robos

`npc/VillageLocks` decide qué cofres están cerrados: `owner` pide un cofre o barril del Overworld dentro de un `Settlement` y que no esté en `PLAYER_BUILT`, la lista de bloques puestos por jugadores. Un cofre doble es de la aldea si lo es una de sus mitades. `sealed` corta la rotura, las explosiones y las tolvas (`LockedChestHopperMixin`); `locked` añade a quién se lo abre. El modo creativo no tiene cerraduras.

Testigo es cualquiera del lugar que esté despierto y a la vista (`awake`/`belongs`): los del censo que siguen en la aldea, los aldeanos sin ficha que están dentro (rey, centinelas) y, en la capital oscura, sus `Renegade`. Estos cuentan como guardias: `Renegade.eye` los gira, `hear` los lleva al ruido y `arrest` los lanza contra quien ya es buscado; dejan de atacar en cuanto vuelve a ser aliado.

`Attempt` es un intento en curso y vive solo en memoria. El ángulo bueno (`sweet`) no sale del servidor: `LockPackets.Turn` manda el ángulo elegido y `Turned` responde cuánto ha girado, así que un cliente modificado no puede leerlo. El servidor limita además el ritmo de giros. La dificultad (`Tier`) sale de la tabla de botín del cofre.

`watch` corre cada 10 ticks mientras se fuerza o se vacía un cofre y suma lo que nota cada vecino despierto (`notices`: distancia, hacia dónde mira, línea de visión y luz). Al llegar a 100, `caught` baja la amistad, registra el delito `theft` en `NpcLaw` y tira si el testigo llama a los guardias (`calls`). Las cerraduras forzadas se guardan por jugador en `medievalrpg_locks`, con el día en que caducan y un mínimo de 2 minutos.

`LockpickScreen` dibuja las piezas que pinta `tools/lock_art.py`.

## Guardias de cada raza

`GuardKit` tiene una entrada por raza con tamaño de la guarnición, vida, daño, velocidad, ritmo, alcance, empuje y equipo. `NpcGuards.defend` pelea con esos valores. `NpcGuards.recruit`, cada 200 ticks, completa la guarnición de cada cuartel cargado: de golpe la primera vez y después un guardia por día. Una aldea habitada sin guardias ni cuartel los apuesta en la puerta del cuartel o en la plaza. Los centinelas de la capital quedan fuera.

`GuardRobots` lleva el robot de los guardias gnomos: construirlo, ir a buscarlo, montarlo y repararlo. Es un `SteamRobot` con la marca `GUARDED`, sincronizada y guardada: no gasta combustible, solo lo monta su guardia y desaparece con él. El daño al jinete pasa al robot (`Gnomes`).

`VillageGolemMixin` impide que los vecinos del mod invoquen gólems, y `NpcGuards.onJoin` quita los que ya estaban en una aldea salvo los de jugadores. `FearlessGuardMixin` evita que un guardia huya presa del pánico.

## Gnomos y robot de vapor

`catalog.json` marca la clase Ingeniero con `only_races` y `sole`: solo es de los gnomos y ellos no tienen otra. `CharacterCatalog.allows(raza, clase)` lo comprueban el servidor al confirmar el personaje y la pantalla de creación, que solo ofrece `classesFor(raza)`.

El paquete `robot` contiene todo lo demás:

- `SteamRobot` es un `Mob` sin IA que lleva a su dueño y que mueve el cliente de quien lo conduce. Sincroniza dueño, avería, chasis, módulos, presión, fuego, combustible y brazos en marcha. Los módulos de `FITTED` van empaquetados, cinco bits por hueco (`RobotSlot`). `refit` calcula los atributos a partir del chasis (`RobotChassis`) y los módulos (`RobotModule`). Si se mueve al robot desde el servidor con alguien dentro, hay que mandar `ClientboundMoveVehiclePacket` a su cliente.
- `breakDown` sustituye a la muerte: expulsa al conductor y deja el robot averiado e invulnerable, sin tocar su contenido. `RobotLedger` (datos guardados) recuerda dónde está el robot de cada jugador, y `RobotCalls` lo trae al silbar cargando su chunk un momento.
- `RobotPart` son las piezas que se cuelgan del armazón. `SteamRobot` guarda un bit por pieza (`Parts`); los robots guardados sin ese dato están enteros. Mientras falte una no hay panel, ni habilidades, ni sale de la avería.
- `RobotArms` hace el trabajo de cada herramienta en el servidor. El cliente solo manda qué brazos mantiene pulsados (`RobotPackets.Arm`); la presión se comprueba y se gasta en el servidor. Romper y plantar respetan la protección de las aldeas porque pasan por los eventos de bloque del jugador.
- `RobotMenu` es el panel: módulos, 9 huecos de combustible, los 27 del baúl si está puesto, y los botones de reparar y mejorar. El baúl no se puede quitar con cosas dentro.
- `RobotSkills` aplica los efectos `robot_*` de `skills.json`. Las pasivas son bonificaciones que el robot lee de su dueño.
- `Gnomes` reduce el daño de las armas, desvía al robot los golpes que recibe quien lo conduce y reparte la chatarra de los enemigos.
- `HeadlampLightBlock` es la luz de los faroles: un bloque invisible y sin cuerpo que acompaña al robot (`SteamRobot.shine`) o al gnomo con farol en el casco (`HelmetLamps`), sin avisar a los bloques vecinos. Cada segundo comprueba que su portador sigue ahí y, si no, se apaga solo.

En el cliente, `SteamRobotModel` se dibuja a partir de `SteamRobotLayer`. Esa clase, `art/blockbench/steam_robot.bbmodel`, las texturas y los iconos los genera `tools/robot_art.py`; no se editan a mano. `RobotClient` reparte los botones del ratón entre los brazos (con la tecla `HANDS`, el derecho usa lo que hay en la mano). Quien decide es el propio botón en cada tick, porque Minecraft no avisa del clic mientras cree que se usa un objeto; el servidor guarda cada pulsación unos ticks (`SteamRobot.pressed`) para no perder las cortas. `SteamRobot.isPickable` saca al robot propio de la mira de su jinete, que tiene los ojos dentro de él. También aleja la cámara exterior y dibuja el marcador, y `RobotScreen` es el panel.

La vista desde el robot es un dato sincronizado de `SteamRobot` (`lookThrough`). `RobotEyesMixin` cambia `getEyePosition` del jinete en los dos lados, así que la mira, el alcance y los disparos coinciden con la cámara, que coloca `RobotCameraMixin`. `RobotClient.within` oculta el tronco solo en esa vista, menos en el dibujo del panel (`pictured`), y `RobotClient.hands` oculta las manos del jinete.

El paquete `hunter` contiene lo propio de los humanos:

- `HunterState` (attachment `HUNTER`, que solo se envía a su dueño) guarda las muertes por especie, la experiencia de caza y las mezclas descubiertas. El nivel y los límites se calculan de ahí. Para añadir niveles basta con alargar sus tres tablas.
- `Prey` enumera los monstruos aprovechables y `Mix` las parejas de esencias. Los nuevos van al final, y necesitan textos, un color y un dibujo en `tools/hunter_art.py` (`everyPreyIsComplete` lo comprueba). Lo que hace cada uno está en `HunterPowers`.
- `GearState` es un componente de la pieza: las especies que la mejoraron y sus esencias.
- `Hunter.loadout` decide qué esencias funcionan. Es la única fuente: la usan el combate, la trepada en el cliente y las pantallas.
- `HunterPowers.harder` da el daño de más de un golpe, antes de que llegue; `strike`, lo que pasa después, y `answer`, lo que hace la armadura a quien pega de cerca.
- La armadura tiene cuatro capas: el cuero, la del monstruo de la primera esencia (`HunterGear.Armor.getArmorTexture`) y dos grises que `HunterClient` tiñe con el color de las otras dos. Las armas y los iconos usan tres capas teñidas (`*_part_1` a `3`).
- `HunterPowers.striking` está activo mientras daña una esencia o un bastón, para que ese daño no active otras esencias y para que `XpRewards` cuente la muerte.
- `HunterTableMenu` es su mesa (ver `BenchMenu`). `plan` dice qué pasaría al poner algo en un hueco o por qué no; `mayPlace` usa la misma cuenta en los dos lados. Sacar una esencia siempre pasa por `Grafted.take`, que cobra los materiales.
- `tools/hunter_art.py` escribe las texturas, los modelos, las recetas y las etiquetas. Los iconos de la armadura los saca `brush.worn_icon` de la textura puesta, uno por monstruo; el modelo elige con la propiedad `medievalrpg:prey`.

El paquete `bench` tiene la mesa común de las razas:

- `BenchMenu` pone las piezas que llevas y el inventario, y cada raza añade huecos `Work` junto a cada pieza. Esos huecos no guardan nada: leen y cambian la pieza. No se puede arrastrar ni recoger en ellos con doble clic.
- `BenchScreen` dibuja la ventana entera. Una raza solo dice qué pone en sus filas, en su barra y en sus textos (`bench.medievalrpg.<raza>.*`).
- `tools/bench_art.py` dibuja los adornos (`gui/sprites/bench/<raza>_*`) y los bloques. Todos comparten el modelo `race_bench.json` y solo cambian las texturas. Para dar mesa a otra raza hay que añadirla ahí y en `MedievalGui.BENCHES`.
- `ArmorDetailLayer` dibuja lo que sobresale de las armaduras de raza. Sus cajas y las de `tools/armor_details.py` tienen que coincidir.

El paquete `gadget` contiene lo que los gnomos usan sin el robot:

- `Gadgets` registra la armadura, los gadgets, la mesa y las herramientas, y cada tick aplica lo que hace cada gadget con modificadores que no se guardan. El gadget montado es un componente (`FITTED`) de la propia pieza de armadura. `Gadgets.works` exige que la lleve un gnomo.
- `GadgetMenu` es la mesa del inventor (ver `BenchMenu`): los huecos de gadget no guardan nada, leen y escriben ese componente.
- `Jetpack` lleva el calor y el carbón en el servidor y dice al cliente si puede empujar (`JetpackPackets`). El empuje lo hace `GadgetClient`, porque el movimiento de un jugador es de su cliente. `FlyingTicksAccess` evita que un servidor sin vuelo expulse a quien lo usa.
- `GogglesMixin` marca a los enemigos solo en la pantalla de quien lleva las gafas.
- `OldStorage` devuelve lo que guardaban la mochila y los bolsillos, que ya no existen, y sus materiales. `Gadget` conserva los dos nombres marcados como antiguos para poder leer las piezas de mundos anteriores.
- `SteamThrusters` lleva el carbón y el enfriamiento de las toberas en el servidor; el impulso lo da el cliente.
- `GnomeTool` es la base de las herramientas nuevas. `Steam` hace las explosiones de vapor de la bomba, la mina y la válvula, y decide a quién atacan solas las máquinas.
- `CableHook` y las garras siguen el reparto del jetpack: el cliente mueve al jugador y el servidor olvida la caída.
- `RivetTurret` es una entidad sin IA que busca, apunta y dispara en su propio tick. `ModAttachments.TURRET` apunta cuál es la única que funciona de cada jugador. `CampStoveBlock` y `CampStoveEntity` son la estufa.
- `MachineRenderers` dibuja el gancho, la mina y la torreta.
- `GadgetLayer` dibuja los gadgets sobre la armadura. Sus cajas y las de `tools/gadget_art.py`, que pinta la armadura, los gadgets y los iconos, tienen que coincidir.

`starting_health` en `catalog.json` fija la vida de un personaje nuevo de esa raza, sea cual sea su clase; los puntos de vitalidad suman a partir de ahí.

El modelo del gnomo solo tiene dos atuendos, el de diario y el del Ingeniero. `RaceModelLayers.OUTFITS` lista todos los del juego y `Looks.wardrobe` los traduce por nombre a los de cada modelo; el que falta se cambia por la ropa de diario. Las tiendas de `TradeCatalog` admiten una versión por raza con el nombre `<raza>_<oficio>` (`gnome_smithy`).

El hábitat `WORKSHOP` es subterráneo: usa `CavernLayout`, siempre con canal de lava, y se busca en desiertos y tierras baldías (`cultures.json`). `rockAt` pone las vetas de carbón y cobre con ruido, `mineHead` construye la entrada y `chimneys` las chimeneas de la superficie. El túnel mide 5 de ancho para que quepa el robot. Sus casas están en `RaceHouses` y sus lugares en `CavernPlaces.workshop`. No deben llevar bloques que devuelvan lingotes, carbón o piezas; lo vigila `gnomeBuildingsAreNoMine`.

## Clases especiales

`only_races` en `catalog.json` dice qué razas pueden tomar una clase; sin ese campo es de todas. `classesFor(raza)` pone primero las especiales.

Sus habilidades usan los mismos `skills.json` y `ultimates.json`, con tipos de efecto que solo tienen ellas (`SpecialSkills.TYPES`). `SkillService` las comprueba y cobra como las demás y pasa el efecto a `SpecialSkills.perform`. Los campos nuevos de un efecto son `kind` (qué se lanza, se planta o se activa) y las pasivas `extra` (uno más de algo a la vez). El paquete `special` contiene:

- `Minion`: la criatura que pelea por un jugador (alzado, bestia o espíritu). No se guarda nunca. Lleva en `FORM` el NBT de lo que parece, y `SpecialRenderers.Puppet` crea en el cliente una criatura de ese tipo que copia sus movimientos. Golpea con `Blows.strike`, que da la muerte a su dueño.
- `Graves` recuerda a los caídos cerca de un nigromante y sus alzados. `Beasts` y `Bond` llevan la bestia: `Bond` se guarda en `ModAttachments.BOND`, con experiencia y nombre por especie (`Species`).
- `Fixture` y `FixtureKind`: runas, tótems, trampas y nubes. Trabajan solas mientras su dueño siga en ese mundo. Al pasar del límite se va la más vieja; las de las definitivas (`free`) no cuentan.
- `Missile`: frascos, bombas y rocas. No rompen bloques.
- `Plague` (contagio), `Dance` (pasos y segunda arma) y `Hunt` (presa y aceites) guardan su estado en memoria y lo aplican en los eventos de daño de `Specials`.
- `Later`: tareas de unos pocos ticks (olas, enemigos por el aire, cortes seguidos).
- `Gauge`: los números que `SpecialHud` enseña encima de las habilidades. Se mandan solo cuando cambian.

La ropa de estas clases está en `SPECIALS` y `special_outfits` de `tools/race_models.py`, solo en los modelos de sus razas; sus armaduras, en `tools/armor_looks.py`, y sus posturas, en `RaceMotion.Stance`. Los colores van a mano en `race_appearance.json`. A las texturas de armadura (256×160) les quedan 4 filas libres: otra clase más pide agrandarlas también en `ArmorLooks`.

`Blows.threatens` decide a quién atacan solas las criaturas y los tótems: nunca a los tranquilos ni a los aliados. `tools/special_art.py` pinta runas, tótems y trampas con las mismas cajas que `SpecialRenderers`.

## Especies bestiales

`Breed` (`player.character`) enumera las once especies en el orden de `BREEDS` de `tools/race_models.py`; las nuevas van al final. Se guarda en `CharacterAppearance` por su nombre (`breed`, si falta es zorro) y viaja como un byte más. Solo cuenta para la raza bestial.

**Modelo.** Todas comparten el cuerpo, la cabeza y la ropa. `breed_library` añade una séptima categoría de huesos, `breed` (letra `k`), con la cola y las piezas de la cabeza de cada una, y sus hocicos y orejas al final de las listas de siempre. `RaceModelLayers.BREED_NOSES` y `BREED_EARS` dicen cuáles puede elegir cada especie: la elección guardada es la posición dentro de esa lista y `Looks` la traduce. Los huesos `tail` y `brush` están vacíos y solo dan movimiento a la cola que cuelga de ellos.

**Pelaje.** `coat_mask` escribe por especie una máscara (`<modelo>_coat_<especie>.png`) solo con los texels del pelo que cambian de canal o de brillo. `RaceTextures` la pone sobre la máscara base antes de los sellos de la cara. Los canales 10 a 12 son colores fijos: tinta, hueso y carne. Los colores ofrecidos están en `races.beastfolk.breeds` de `race_appearance.json`.

**Ranas** (`Breed.bare`). No tienen pelo ni sellos de ojos y cejas. Los números del peinado y de la barba les sirven para el rasgo de la cabeza (`FROG_HEADS`) y el dibujo de la piel (`FROG_PATTERNS`, una máscara por dibujo), y el color del pelo es el del dibujo.

**Vecinos.** `NpcIdentity.breed(uuid)` da la especie: la guardada o, si no hay, una sacada del UUID. `spawnChild` guarda la de uno de los padres.

**Ventajas.** `BreedGifts` da los atributos en `ProgressionService.restore` y aplica el resto en los eventos de daño, visibilidad, objetivo, botín y tick. Cada modificador lleva la especie en su nombre, porque dos especies pueden mejorar lo mismo. Toda ventaja debe verse o sentirse (partículas, sonido, empujón) y ninguna especie debe perder nada frente a otra. El mapache no repite lo que el enemigo llevaba en las manos ni lo que no se apila, para que no sirva para duplicar.

`FrogTongue` es la lengua de las ranas. El cliente solo pide usarla (`BreedPackets.Use`); el servidor busca qué hay delante, lo hiere y tira de ello, y manda `BreedPackets.Tongue` a quien esté cerca. `TongueClient` tiene la tecla y la dibuja. No alcanza a los vecinos tranquilos.

`RabbitLeap` es el brinco de los conejos, con la misma tecla y el mismo paquete. El servidor empuja al jugador y, mientras está en el aire, mira en cada tick si toca a un enemigo para darle la patada (una por brinco).

`BreedPowers` es lo que hacen las otras nueve especies con la misma tecla. Cada una tiene su espera, que se lleva en memoria.

## Poderes de las razas

`BreedPowers.use` es la entrada de la tecla G para todos: primero lo que ya está en marcha (`RacePowers.again`), luego la espera y por último el poder de la especie o el de la raza. `RacePower` enumera las trece razas con su espera y `RacePowers` hace el trabajo; las razas de un paquete de datos no tienen poder.

- Lo que dura es una tarea de `special/Later`, que se vacía al parar el servidor. Cada tarea comprueba en cada tick que el jugador siga vivo y en el mismo mundo, y recoge lo suyo.
- `AGAIN` guarda qué hace la segunda pulsación (volver a la sombra, estallar, lanzar, caer, romper la piedra). `SOFT` perdona la siguiente caída y `STONE` son los troles convertidos en piedra.
- `Props` pone bloques y objetos de adorno (`Display`); los que deje un cierre brusco no se cargan.
- `Rats` usa `Minion` con la clase `RAT`, que `SpecialRenderers` dibuja con su modelo.
- El servidor manda `BreedPackets.Rest` con la espera y `PowerHud` la pinta. Los iconos salen de `tools/power_icons.py`.
- `BreedPowers.firm` dice a quién no se puede agarrar, encoger, empujar ni despistar: los reyes, los señores (`Lord`) y lo que lleve la etiqueta de jefe.
- La espera guarda su duración y sigue al salir y volver a entrar o al cambiar de raza. Un gigante no puede coger a quien ya tiene otro (`HELD`) y solo el último rayo devuelve el tamaño (`SHRUNK`).

## Monturas

El paquete `mount` tiene un solo tipo de entidad, `Mount` (extiende `AbstractHorse`), registrado una vez por cada `MountKind`, que reúne tamaño, asientos, fuerza, comida, sonidos y precio.

- `Stable` (datos `medievalrpg_mounts`) es el dueño de la verdad: guarda las monturas de cada jugador y qué cuerpo es el bueno (`body`). Llamar a una lejana crea otro cuerpo; el viejo se cancela al cargar su chunk.
- `MountGifts` hace la habilidad de cada una y lo que da ir montado. Los efectos que duran son tareas de `special/Later`.
- El salto de una habilidad se manda como paquete de movimiento a quien monta: el servidor no conoce la velocidad de un vehículo montado.
- `StableYards` (datos `medievalrpg_stables`) levanta los puestos en las aldeas cercanas a un jugador: primero en suelo natural, luego en lo pavimentado, luego solo un poste y al final fuera de la aldea. Repone lo vendido al día siguiente.
- `MountKind.made()` separa las máquinas de los animales. El autito no tiene IA de animal, ni silla, ni crías; `SteamCarItem` lo pone en el suelo ya con dueño.
- En el cliente, `MountModel` lee los cuerpos de `assets/medievalrpg/mounts/<tipo>.json` y anima las partes por su nombre. Una parte que empieza por `saddle` o `armor` solo se dibuja en su capa.
- Modelos, texturas e iconos salen de `tools/mount_art.py`; biomas, botín, huevos y recetas, de `tools/mount_data.py`. Los asientos de `MountKind` son los del JSON, en píxeles.

## Dragones

El paquete `dragon`:

- `Dragon` es el salvaje: una entidad por cada `DragonKind`, con cuatro `DragonPart` para golpearle la cabeza, el cuello y la cola. `State` es la postura y `Move` el golpe; ambos se sincronizan y `client/DragonPose` los anima. En el aire y en picado no choca con nada. Al dejar de dormir, `unleash()` lanza un anillo (`raze()`) que mata todo lo que acepta `prey()`; los jugadores quedan fuera. En su guarida `hates()` incluye a cualquier criatura, pero solo persigue a las que ve cerca (`notices()`), y si solo quedan animales vuelve a dormirse en un minuto. No hay límite propio para los aldeanos: a la familia, los reyes y la aldea del jugador los salvan sus propios `onDeath`.
- `Lairs` (datos `medievalrpg_dragons`) es el dueño de la verdad: qué dragón vive en cada guarida, su nombre, su salud y lo que recuerda de cada jugador. La guarida se registra cuando el dragón aparece por primera vez, porque al generar el mundo no se pueden tocar esos datos. Un cuerpo que `Lairs` no reconoce se descarta.
- `DragonTalk` lleva la conversación en el servidor. El cliente solo recibe textos y manda el número de la respuesta (`networking/DragonPackets`).
- `Raids` planea los ataques y mueve al dragón que los hace, que no se guarda con el mundo. Si sale de la zona que se mueve, vuelve a casa. `Scorch` (datos `medievalrpg_scorch`) recuerda cada bloque quemado y lo repara; lo que alguien haya cambiado después se respeta.
- `DragonEggBlock` cuenta los segundos en los que el huevo está a gusto. Lo que nace es una montura (`Mount.hatch`): `MountKind.dragon()` separa lo propio de los dragones, como volar, crecer con la comida y no criar.
- `DragonStage` reúne lo que cambia con la fase: tamaño, vida, daño, probabilidad y dimensiones con sus asientos. La 0 es la cría y solo la tienen los propios; los salvajes van de la 1 a la 4 (`Dragon.stage`, guardada como `Stage`; sin ella son de la 4). Todas las distancias de los ataques pasan por `reach()` o `range()`.
- El dragón propio guarda lo crecido en ticks de la mejor comida (`Growth`, umbrales en `DragonFood.GROWTH`). `digest()` convierte lo que hay en la tripa en crecimiento según el reloj del mundo, así que también cuenta el tiempo guardado. `DragonFood.quality` va de 0,5 a 1, y la etiqueta `medievalrpg:dragon_feast` dice qué vale 1.
- `DragonVoice` dice qué suena según la clase y la fase. `ROAR`, `GROWL`, `HURT` y `DEATH` tienen un sonido por fase (`dragon.fire.roar_4`); los demás tienen uno por clase, que se toca más agudo en los jóvenes. `ModSounds` los registra todos a partir de `DragonVoice.keys()`. Cada voz son varias capas a la vez: rugidos del propio juego a otro tono, que `sounds.json` solo nombra, y el elemento del dragón, que es del mod. La primera capa tiene el nombre del sonido y las demás el mismo con `.1`, `.2`…; las toca `client/DragonLayers`. Las tablas están en `tools/sounds.py` (`STAGED`, `CALLS_OF_CUBS`, `ALIKE`).
- `Lairs.Lair.stage` recuerda la fase de cada guarida: quien la ocupe después es de la misma. Domar a su dueño (`Dragon.feed`) la deja vacía, como si hubiera muerto.
- `DragonGear` guarda el elemento de un arma o peto en el componente `dragon_element`.
- Las guaridas son una clase más de `StrongholdStructure` (`Kind.LAIR`), dibujadas por `LairPlans`. El plano `lair_<clase>` es el de la fase 4 y no debe cambiar, porque ya está en mundos guardados; `lair_<clase>_1` a `_3` son los demás, con las mismas medidas reducidas por `at()`. Su suelo no usa bloques donde crezcan árboles, para que el cráter no se cierre.
- El salvaje y el montado comparten `DragonPose` y modelo: uno por clase y fase (`<clase>_dragon_<1-4>`), con la silla y la armadura escondidas en los salvajes. La cría usa el de la fase 1 con la cabeza más grande. Sus patas se calculan al revés, del suelo a la cadera (`legs()`): cada garra tiene su sitio y las articulaciones se doblan para llegar. `Dragon.paces` cuenta los pasos según lo que avanza o gira. Las alas (`wings()`) tienen tres tramos y una vela detrás de cada uno. Los ángulos del ala plegada salen de `folded()` en `tools/dragon_art.py` y se copian a mano en las constantes `FOLD_*`, `MID_*` y `END_*`.
- `DragonShow` es la exhibición de `/rpg dragons show`: un guion de actos que usa los mismos golpes que el combate. Ese dragón no odia a nadie, no se le puede herir y `Lairs` no lo conoce.
- `client/DragonSpikes` dibuja las púas solo en el cliente; el daño lo decide `Dragon` en el servidor.
- `mixin/SteadyRegistryMixin` marca como estables los registros de este mod, para que Minecraft no avise de ajustes experimentales. Los de otros mods no se tocan.
- Modelos y texturas salen de `tools/dragon_art.py`; las voces, de `tools/sounds.py dragon/`; botín, biomas y estructuras, de `tools/dragon_data.py`.

## El mar

El paquete `sea`:

- `Fleet` (datos `medievalrpg_ships`) es el dueño de la verdad: cada `Hull` tiene mejoras, salud, nombre y bodega. `Ship` es solo el cuerpo en el mundo; uno que `Fleet` no reconoce, o de una vez anterior, se descarta.
- `ShipShape` es la forma sólida de un barco en sus propias medidas (proa hacia +z), sacada de los planos de `stronghold/ShipPlans`. `Ships` la usa para choques, para llevar a quien va a bordo y para las flechas. Los mixins `DeckCollisionMixin`, `DeckEdgeMixin`, `RiggingMixin` y `DeckLegsMixin` hacen que la cubierta se note firme.
- `Footing` es el mapa de por dónde se anda en cada cubierta: el buscador de caminos de Minecraft no ve los bloques de un barco.
- `Pirates` decide cuándo salen; `Pirates.Crew` lleva el barco (perseguir, ponerse al costado, engancharse, irse) y `Pirate` es cada tripulante. Mientras son de un barco no se guardan con el mundo. En tierra (`Pirate.settle`) sí, y recuerdan qué sitio guardan.
- `Shipyard` y `networking/SeaPackets` son el astillero. `SeaFolk` es la gente del puerto.
- `Isles` (datos `medievalrpg_isles`) recuerda a qué islas lleva ya un mapa y cuáles están saqueadas, dibuja los mapas, suelta las botellas y despierta a quien guarda cada tesoro.
- Puertos e islas son clases de `StrongholdStructure` (`Kind.HARBOUR`, `Kind.ISLE`), dibujadas por `HarbourPlans` e `IslePlans`. Un puerto busca costa cerca de su sitio (`coast`); una isla pide mar hondo alrededor (`deep`) y solo se coloca lo dibujado, hasta el fondo. Los muelles de las aldeas los pone `Docks`, también en mundos ya creados.
- En la calavera, las piedras de las que Minecraft hace brotar manantiales no van seguidas: si no, le sale agua por un lado.
- En el cliente, `ShipModel` dibuja el casco con su propia luz y sombras, y `SeaClient` el panel, la cámara y las sogas. `SeaFolkRenderers` viste a piratas y marineros.
- Modelos y texturas salen de `tools/sea_art.py`; el botín, de `tools/stronghold_loot.py`; la música, de `tools/music.py`.

## La aldea propia

El paquete `hold`:

- `Holds` (datos `medievalrpg_holds`) guarda cada `Hold`: quién la fundó, sus ayudantes, su gente, sus arcas y lo que está pasando. Su terreno es un `Settlement` con dueño, que vive en un mapa aparte dentro de `Settlements`: `all()` son las del mundo, `owned()` las de los jugadores y `everywhere()` todas. Lo que solo vale para las del mundo (asedios con estandarte, cerraduras, fiestas por su cuenta, vacantes) mira `owned()`.
- `Survey` recorre el terreno a trozos, un chunk por paso, y con `Rooms` decide qué es una habitación: suelo, techo y una puerta, o un hueco de hasta tres pasos entre dos paredes. `Kind` dice qué bloque señala cada edificio y qué más necesita. Un edificio quemado sigue contando mientras `Scorch` lo repara.
- `Steward` reparte camas y oficios y hace las cuentas del día; `Strangers` lleva a quienes vienen; `Titles`, los encargos y la fama; `Festive`, las fiestas; `Perils`, los ataques, que usan `npc/Onslaught` (la batalla de las aldeas) y `dragon/Raids`.
- `Masons` levanta edificios. `village/HouseBuilder` dibuja la casa de verdad en el mundo, apunta los bloques y lo deja todo como estaba; luego se colocan poco a poco.
- `npc/Townsfolk` es la única puerta entre este paquete y la población (`NpcPopulation`), y `npc/Escorts` mueve a los guardias que acompañan a alguien.
- `Desk` prepara lo que enseña la mesa y cumple lo que se pide desde ella (`HoldPackets`). El servidor vuelve a comprobar siempre quién lo pide y desde dónde.

## Historia principal

- `story/StoryStep` son los pasos, en orden, con lo que piden (`Goal`). `StoryState` es por dónde va cada jugador; se guarda en el adjunto `STORY`, que también llega a su cliente. `Story` es la única que lo cambia: `settle` pasa de largo lo que ya está hecho y `finish` atiende lo que se ha escuchado.
- Los pasos que enseñan son los `FirstStep` del manual: no se cuentan dos veces.
- El servidor solo manda el nombre de la escena. Las palabras están en los archivos de idioma, `story.medievalrpg.*`: páginas `talk.<escena>.<n>`, respuestas `.choice.<k>` y `.answer.<k>`, y versiones por raza (`.<raza>`) o para la Legión (`.evil`). Al terminar, el cliente devuelve qué se eligió, y solo vale si el servidor había empezado esa charla.
- `Figure` (la cronista, el Corrector y los ecos) no se guarda ni se puede herir. Aparece cuando la historia de alguien la pide (`Story.wants`) y se va cuando nadie cerca la necesita.
- `Margin` es una dimensión. **Se crea por código al arrancar el servidor y no con un archivo de `data/…/dimension`,** porque con el archivo el juego trata cada mundo como experimental y avisa antes de abrirlo. Cada jugador tiene su página, a 1024 bloques de las demás; `MarginPage` la dibuja y la repara al entrar. El cielo lo pinta `client/MarginSky`.
- El Corrector es un `Lord` más (`LordKind.CORRECTOR`), con sus ataques en `CorrectorFight`. `StoryThings` tiene los objetos de los finales.
- Las imágenes salen de `tools/story_art.py`; la música, de `tools/music.py`.

## La familia de un jugador

- `family/Genes` guarda qué raza tiene cada parte del cuerpo, cuál podría haber salido (`hidden`), el aspecto de cada raza que lleva dentro (`Strain`) y los dones. `Genes.child` es la única regla de herencia; la usan las familias de los jugadores y las de las aldeas. `client/model/MixedModels` monta el cuerpo con piezas de varias razas y las texturas apiladas.
- `npc/Families` (`medievalrpg_families`, en el mundo principal) es la verdad: casas, parejas, hijos, edades y una copia del cuerpo de cada uno. El aldeano del mundo es solo su cuerpo: lleva un número (`medievalrpg:kin`) y si no es el último, desaparece al cargar. Así nadie se pierde ni se duplica al cambiar de dimensión, morir o descargar un chunk.
- `npc/Kinfolk` es cómo se comportan: seguir, pelear, trabajar y el efecto de cada don. Usa `GuardMarch` para caminar.
- Un familiar no lleva las marcas de aldea. Si era vecino, su ficha en `NpcPopulation` queda con `away`: sigue en el árbol de sus padres, pero su puesto queda libre.
- La muerte se cancela siempre: `Families.wound` retira el cuerpo y lo devuelve al hogar a los 12 000 ticks.

## Mods obligatorios y opcionales

`neoforge.mods.toml` declara como `required` lo que el código no puede evitar (Curios y Towns and Towers) y como `optional` lo demás (los dos mapas de Xaero y CTOV).

- **Xaero:** solo cuatro clases lo tocan (`XaeroErrandTargets`, `XaeroLandmarks`, `XaeroQuestMarkers` y `XaeroMinimapPlacement`). Todas miran antes `XaeroMinimapPlacement.LOADED` y guardan el código que usa sus tipos en una clase anidada. Esto último es necesario: NeoForge recorre los métodos de las clases con `@EventBusSubscriber`, y un tipo que falta en la firma de uno de ellos, aunque sea el de una lambda, hace caer el arranque.
- **CTOV:** `StarterSettlement.placeDecoration` usa su plantilla si existe y mide lo previsto. Si no, `VillageDecor` construye una pieza propia con el mismo nombre y la misma huella.
- **Destinos de los encargos:** `ErrandPackets.Target` lleva el id del encargo, y `ErrandClient.way` da la distancia y el rumbo al diario.

## Caravanas a la vista

`NpcCaravans` guarda el viaje de cada aldea (`Caravan`): estado, cuándo acaba el tramo, carga, dinero y si a medio camino la asaltaron (`halfway`, una vez por tramo y nunca si se está viendo). `CaravanRoads` revisa cada 10 ticks las que tienen un jugador a menos de 76 bloques del punto que les corresponde de la línea entre las dos aldeas, según el tiempo transcurrido, y ahí forma un `Convoy`. Mientras existe, manda lo que se ve: `until` se recalcula con lo que le queda por andar, y el tramo acaba cuando llega la carreta. Al alejarse los jugadores más de 100 bloques se deshace y vuelve a contar el tiempo.

Un `Convoy` son un `CaravanBeast`, un `CaravanCart` y dos `Carter`. Ninguno se guarda con el mundo ni recibe daño. El animal camina por etapas de unos 20 bloques con el buscador de caminos normal; si no avanza en 5 a 13 segundos salta el obstáculo, y tras tres saltos seguidos sin avanzar el convoy desaparece y el viaje sigue sin verse. La carreta no tiene física: cliente y servidor calculan por su cuenta dónde queda detrás del animal, y así rueda sin tirones. `CaravanRenderers` dibuja al animal con el modelo de su montura.

`CaravanRoads.yard` busca dónde espera la carreta: al aire libre, cerca del almacén, sin pisar su parcela ni los cultivos y mejor sobre una calle. Las aldeas subterráneas no tienen.

## Guerra viva, sedes y fiestas

- `War` guarda la campaña en curso y elige la aldea entre las cinco más cercanas a un jugador. Con jugadores cerca crea una `Battle` (tres oleadas y un corazón que baja si hay más atacantes que defensores en la plaza); sin ellos sortea el resultado con `odds`. Nunca coincide con un asedio (`Siege`). `Conquest` hace caer y recupera la aldea en ambos casos.
- `Parties` guarda los grupos y cancela el daño entre sus miembros. `Parties.friend` es lo que consultan las habilidades y las criaturas.
- `HallPlans` dibuja las sedes y `GuildHalls` lleva los sellos, el altar y la llave. Son `Strongholds` de tipo `HALL`, un conjunto de estructuras aparte (`guild_halls`). Los fundadores son `LordKind` con `guild` y pelean en `GuildFights`.
- `Festival` decide el día de cada aldea con su posición, viste la plaza y apunta cada bloque que cambia para dejarla como estaba. Solo quita lo suyo: si alguien puso otra cosa, se queda. No hay fiesta en una aldea caída, asediada o amenazada.
- `FestivalGames` lleva los tres juegos en memoria y paga solo lo que falta para la mejor marca del día (`Feast.paid`). Los globos son `BlockDisplay` marcados que se descartan si aparecen al cargar un mundo. En el torneo el último golpe se cancela por los dos lados.
- `FestivalGoods` registra el puesto, las fichas y los platos, y abre el comercio normal del juego con un `Merchant` propio.

## Música y sonidos

`Moods` mira una vez por segundo qué vive cada jugador (`Mood`, por orden de importancia) y se lo dice a su cliente solo cuando cambia. `MusicClient` funde un tema con el siguiente y calla la música del juego con `SelectMusicEvent`. Los combates suenan sin parar; los lugares descansan entre una vez y otra.

`tools/music.py` tiene las partituras. Genera MIDI, lo toca `fluidsynth` con un banco de instrumentos General MIDI (GeneralUser GS, cuya licencia permite usar lo que se toca con él) y guarda la segunda de dos vueltas para que el final enlace con el principio. `tools/sounds.py` sintetiza los efectos y escribe `sounds.json`; las voces siguen siendo de `tools/villager_voice.py`. `SkillSounds` elige el sonido de cada habilidad por su efecto y la escuela de su clase. Un sonido nuevo necesita su entrada en `ModSounds` y su subtítulo: lo vigila `SoundTests`.

## Pruebas repartidas

`runGameTestCommon` y `runGameTestApart` son las mismas pruebas de `runGameTestServer` en dos mitades: las que van en un lote propio y las demás. `TestParts` las separa y pueden correr a la vez.

## Lugar de inicio

`CharacterPackets.Create` lleva un `StartPlace` (`CAPITAL`, `RACE_VILLAGE` o `RANDOM`). `CharacterOnboarding` retiene al jugador en la fase de configuración hasta que el lugar está listo: la aldea de su raza (`StarterSettlement.requestStarter`), la capital (`Capital.want`, que la construye sin esperar a que haya jugadores) o un punto al azar (`RandomStart`, que descarta el mar con el ruido del generador y carga un chunk cada vez). `applyBeforeSpawn` coloca al jugador y fija allí su reaparición. Ninguna aldea inicial se construye hasta que alguien la elige.

## Cierre del mundo

`StaleUnloadMixin` corrige un fallo del juego en `ChunkMap.scheduleUnload`. Un chunk que se vuelve a pedir mientras espera su descarga deja en `unloadQueue` la orden vieja, que se encola otra vez mientras el chunk se genera. Al cerrar, `processUnloads` vacía esa cola sin límite de tiempo y el hilo del servidor nunca atiende la generación. El mixin descarta la orden si el chunk ya no está en `pendingUnloads`: no haría nada, y el juego crea otra si el chunk se suelta de nuevo.
