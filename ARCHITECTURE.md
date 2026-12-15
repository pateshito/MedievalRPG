# Arquitectura

## Identificadores y arranque

El punto de entrada `rpg.medievalrpg.Medievalrpg` registra contenido y payloads en el bus del mod y conecta comandos y eventos de jugador en el bus de juego. Se conservó el namespace existente `medievalrpg` para mantener los IDs registrados por la plantilla. La ruta de ajustes es `config/medieval_rpg/`, según la especificación. `registry.ExampleContent` conserva el bloque, el objeto comestible y la pestaña de ejemplo como contenido de plantilla. Conservan su presentación provisional. Un mixin de cliente aplaza los avisos vanilla durante la creación y dos mixins comunes conectan el flujo de incorporación con el almacenamiento de jugadores y el punto previo a la sincronización inicial de Minecraft.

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

La curva de niveles de `ProgressionRules` suma un término cuadrático opcional, 1 por defecto. `XpRewards` concede la XP general a partir de `XpSources`, leído de `xp_sources.json`: monstruos según su vida máxima (cuerpo a cuerpo o flechas, con una marca persistente para no repetir), minerales con la etiqueta `c:ores` según su rareza, cultivos maduros, pesca (`ItemFishedEvent`) y compras o ventas con residentes. Las compras y ventas tienen un límite diario guardado en los datos persistentes del jugador. El mixin de cosecha consulta primero `TrainingService`, que descarta los minerales y troncos colocados por jugadores, y solo entonces da la XP general.

Las estadísticas derivadas se calculan en `DerivedAttributes` a partir del valor efectivo de cada atributo menos la base 10, con los multiplicadores de raza y clase ya aplicados. Cada punto vale el 100 % hasta el 10.º y después rinde menos, con un suelo del 25 %. Los valores negativos, por penalización de raza o clase, son lineales. Todas las bonificaciones son números fijos. Carisma es la excepción, porque es un porcentaje de precio. `ProgressionService` aplica como modificadores aditivos con IDs persistentes la vida máxima, el daño y el empuje cuerpo a cuerpo, la armadura, la resistencia al empuje, la velocidad de movimiento y de ataque, la distancia de caída segura y la suerte. `AttributeEffects` aplica lo que no tiene atributo vanilla: crítico RPG en golpes y flechas, daño extra de flechas, protección mágica de Sabiduría, reducción fija por la armadura por encima de 30 y regeneración natural acelerada. `CharismaPricing` ajusta los precios de `NpcTrade` sin permitir que vender a un residente pague más que comprarle el mismo objeto. Maná, estamina y daño mágico se muestran en el libro, pero no tienen efecto hasta que existan las habilidades. El diseño completo está en `DISEÑO_PROGRESION.md`.

## Catálogo de personajes

`CharacterCatalog` lee `data/medievalrpg/character/catalog.json` del JAR al inicializar el mod. Las definiciones tienen IDs con namespace y mapas de multiplicadores. Un atributo sin entrada usa 1,0. Para las razas, un factor describe las dimensiones objetivo de pie respecto a 0,60 × 1,80 bloques. La validación impone el tamaño humano vanilla y comprueba que el ancho y el alto objetivo del enano sean menores que un bloque. En este incremento el catálogo se consulta mediante un comando. La creación de personaje y la aplicación efectiva de multiplicadores y dimensiones quedan para los siguientes incrementos de la fase.

La identidad de personaje se guarda en el campo opcional `character` del attachment existente. El servidor valida nombre e IDs contra el catálogo y confirma una sola vez. El perfil distingue la ausencia del campo de un valor ilegible para evitar sobrescribir datos. La progresión y el registro anterior de primer ingreso se conservan.


La tarea de configuración de NeoForge bloquea la transición a PLAY hasta que el servidor valida la elección. Durante la tarea se consulta el NBT del perfil sin construir ni incorporar un jugador. La selección se vincula a la conexión y, al completar la incorporación de Minecraft, se guarda en el attachment y se aplican escala y atributos antes de la sincronización inicial. La escala usa un modificador nativo de `Attributes.SCALE` y ajusta la posición inicial si una raza de mayor tamaño necesita espacio. Los perfiles existentes omiten la tarea interactiva. El cliente y servidor usan el protocolo 4.

## Pergamino de Renacimiento

Cada apertura queda ligada al jugador, la mano, el objeto y la revisión de asignación mediante un token de un solo uso. El servidor invalida la oferta al responder y comprueba la caducidad y que el mismo objeto siga en la mano. La confirmación válida devuelve las inversiones, descuenta una unidad y recalcula los atributos sin curar al jugador. El protocolo de red pasa a la versión 5.

## Monedas y bolsa

Cada bolsa guarda su saldo normalizado en unidades de cobre en el Data Component persistente `medievalrpg:pouch_balance`, con límite de mil millones. El servidor ejecuta depósitos y retiradas a través de las interacciones normales del inventario y sincroniza el ItemStack. Un depósito acepta solo lo que cabe. Una retirada coloca primero las monedas en el cursor y descuenta el valor solo si la operación se acepta. El protocolo de red actual es 6.

La ranura de la bolsa se añade al final de `InventoryMenu` y sincroniza su ItemStack con el mecanismo normal del menú. El attachment persistente `medievalrpg:equipped_pouch` contiene el objeto y se consulta en cada acceso para respetar la clonación de jugador. Al morir sin `keepInventory`, el objeto se retira del attachment y se añade a la ruta de caída normal. La ranura está inactiva en creativo porque el protocolo de inventario creativo valida solo los índices vanilla. Cliente y servidor usan el protocolo 7.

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

La versión inicial del plano está en `data/medievalrpg/village/starter_plan.json`. El arranque marca la aldea como pendiente en mundos nuevos y retoma una preparación pendiente o fallida. La preparación prueba primero el punto de aparición del mundo, sin comparar otros emplazamientos. Si el sitio no admite la aldea, evalúa centros cercanos y amplía la búsqueda por etapas. Entre los candidatos alternativos compara una cuadrícula de 25 muestras de altura y penaliza las zonas sumergidas antes de solicitar chunks completos. Reutiliza las muestras entre centros vecinos y carga un sitio a la vez. El registro separa el tiempo de localización y carga del de construcción. La rasante mínima de cada columna es su superficie natural, incluida la cobertura de nieve. El perímetro también toma la altura de la columna exterior adyacente. Cada parcela comparte una cota horizontal y las vías unen cotas con diferencias de hasta un bloque. Los huecos locales se rellenan hasta el suelo sólido. Se descartan emplazamientos con lava, agua extensa o relleno excesivo. La entrada requiere tres columnas con salida seca. El cliente puede crear el personaje mientras se prepara la aldea. La confirmación espera a que el servidor registre la plaza antes de permitir la aparición. Se construyen caminos de tres bloques de ancho de pizarra profunda, viviendas y edificios cívicos sobre el terreno ajustado. Las construcciones se cargan a través de `StructureTemplate` con IDs de la variante de taiga de CTOV que proporciona CTOV. El origen vertical se calcula alineando la entrada de cada plantilla con el suelo de su parcela. En viviendas, el cimiento se coloca un bloque más alto y el sendero de pizarra profunda salva la diferencia con un descansillo de ladrillos y una losa de ladrillos de pizarra profunda. Los accesos cívicos conservan su cota. La frecuencia del conjunto vanilla de aldeas es cero. Cada referencia incluye la entrada, los puntos de trabajo o las camas y la orientación. Se sustituyen los conectores de jigsaw y se ignoran las entidades del molde para que Medieval RPG gestione la población. El registro persistente identifica la versión del plano, el radio del distrito, la plaza, el acceso y el recuento inicial. Los residentes guardan referencias al asentamiento y a su puesto o vivienda en su NBT. La aparición inicial usa un punto de plaza con espacio para la raza mayor durante la incorporación de un personaje nuevo. La aparición natural de hostiles se bloquea cerca de la superficie del distrito, mientras que el resto del mundo conserva sus reglas.

## Vida de los NPC

`NpcPopulation` guarda los residentes por UUID en `data/medievalrpg_npc_population.dat` de la dimensión. Persiste la cama, el trabajo, la pareja, los padres, la edad y hasta 32 relaciones por habitante. Los adultos fundadores tienen antepasados históricos y los fallecidos conservan sus registros. El parentesco usa IDs estables. La búsqueda de pareja descarta ancestros compartidos hasta tres generaciones.

Cada 20 ticks se procesan hasta ocho residentes del registro. Cerca del jugador se actualizan rutinas e interacciones; lejos se espacian las actualizaciones de navegación. El envejecimiento usa el reloj de ticks del mundo y funciona con los chunks descargados. Al volver una entidad, se aplica la edad del registro o se descarta si ya falleció. Los nacimientos requieren entidades cargadas, una cama sin reservar y el pan presente en sus inventarios. El registro y las entidades usan guardados separados de Minecraft.


### Producción y seguridad del asentamiento

Los primeros oficios usan el inventario persistente de la entidad. La herrería comprueba distancia, mesa, insumos y capacidad antes de fabricar. La granja obtiene las posiciones autorizadas de la plantilla CTOV original y comprueba que conserven tierra de cultivo. Aplica el evento de NeoForge que decide si una entidad puede modificar bloques. El trabajo agrícola vanilla se desactiva para los residentes del asentamiento para que usen esa misma autorización. Las actividades de trabajo requieren chunks cargados y respetan el descanso y el peligro.

El guardia consulta amenazas a distancia limitada, patrulla cruces de las vías y descansa en el cuartel. Tiene un equipo inicial asignado una sola vez. La búsqueda de objetivos se limita a monstruos hostiles visibles dentro del distrito y de su radio de persecución.

## Comercio

`NpcTrade` abre la tienda de un residente adulto cuando el jugador hace clic derecho con la mano vacía y el oficio figura en el catálogo. Las mercancías salen y entran del inventario real del aldeano. El capital es un `long` en cobres guardado en `NpcPopulation` junto al resto del registro. Cada oferta enviada al cliente lleva un token de un solo uso. El servidor revisa en cada solicitud el token, la distancia de 6 bloques, que el residente siga vivo, el índice, la cantidad (1–64), las existencias, el límite de compra, el capital y el espacio. El cliente solo envía el índice y la cantidad, nunca precios ni importes.

`Wallet` planifica cada pago sobre una copia del inventario principal y lo aplica solo si todo cabe. Paga primero con la bolsa equipada y después con monedas físicas, de menor a mayor denominación. El cambio y los ingresos van a la bolsa equipada, o al inventario como monedas si no hay bolsa o está llena. Los NPC solo compran unidades sin componentes adicionales, para que no se vendan por error objetos renombrados o encantados. El protocolo de red pasa a la versión 10.

Cada tienda puede declarar recetas `production`. `NpcWork.produce` usa la primera receta con materiales suficientes y con espacio en el inventario, siempre bajo el límite `max_stock`. Simula el resultado sobre una copia antes de consumir y respeta la espera de la receta. Las mercancías exclusivas no tienen receta de fabricación ni botín, así que solo entran al mundo por este camino. La piedra de afilar guarda en el arma el componente `sharpened_until`, y `WeaponEffects` suma el daño en `LivingIncomingDamageEvent` solo para ataques cuerpo a cuerpo directos.

## Roles de los aldeanos

Cada residente tiene un rol desde que nace: el oficio de su edificio o `home` (vecino), y un oficio destinado (`trade` en `NpcPopulation`; vacío para un vecino sin oficio). Los trabajadores tienen `trade` igual a su rol. Los registros guardados sin `trade` lo toman del rol si es de un oficio. `NpcRoles` asocia cada oficio a una profesión vanilla, solo para el aspecto: herrero, granjero, pastor (sastre), bibliotecario (gremio), pescador (posada), armero (guardia), cartógrafo (ayuntamiento) y peletero (almacén).

No hay búsqueda de trabajo vanilla. `VillagerJobMixin` marca con `ManagedBrains` la construcción del cerebro de un residente del asentamiento. Mientras dura, `VillagerGoalPackagesMixin` sustituye en el paquete central las conductas que reclaman un bloque de trabajo (`AcquirePoi` con dos memorias), asignan la profesión del bloque (`AssignProfessionFromJobSite`) y la quitan a quien no tiene bloque (`ResetProfession`) por una conducta que nunca arranca. Los aldeanos cargados de disco ya tienen sus datos del asentamiento al construir el cerebro. Para uno recién creado, `NpcLife.onJoin` lo reconstruye con `refreshBrain` al registrarlo. Al entrar en el mundo, también se liberan las memorias `JOB_SITE` y `POTENTIAL_JOB_SITE` que quedaran de versiones anteriores. `NpcRoles.sync` alinea las etiquetas, la cama y la profesión de la entidad con su registro, así que un vecino que hubiera cogido un oficio vuelve a `NONE`.

El hijo de un trabajador y un vecino nace en la casa del vecino como aprendiz del oficio del trabajador (`medievalrpg:trade` en su NBT). Si los dos padres son vecinos, hereda el aprendizaje de uno de ellos. Pueden casarse dos vecinos o un vecino y un trabajador que vivan a menos de 64 bloques, pero no dos trabajadores, porque ninguno tiene casa. Los nacimientos los gestiona el vecino de la pareja. Un trabajador no sale de su parcela, así que solo el vecino tiene que estar en casa con pan.

Cada 200 ticks, `NpcRoles.fillVacancies` busca puestos vacantes: los de residentes fallecidos con un oficio cuyo lugar de trabajo no tiene ningún titular vivo. Así también se cubren las muertes anteriores a este cambio. El sucesor es el aprendiz adulto de ese oficio de más edad o, si no lo hay, el vecino adulto sin oficio de más edad del mismo pueblo. Recibe el rol, el lugar de trabajo, la parcela y la cama del titular, y deja su hogar. Es el único cambio de rol. Cuando su entidad está cargada, `NpcRoles.sync` actualiza las etiquetas, la memoria `HOME` y la profesión.

## Rutina de los vecinos

`NpcRoutine` cambia el horario vanilla de los adultos, con trabajo y reunión, por uno de reposo de día y descanso de noche. Por eso nadie se reúne en la campana. De día, la rutina manda al vecino a su casa si está a más de 6 bloques. Cada 5 ticks, `NpcRoutine.keepNearHome` cancela los paseos que lo alejarían más de 12 bloques y devuelve a casa al que esté fuera. El recado es la excepción. `NpcRoutine.errand` decide, a partir del UUID y del día, si un vecino sale una vez entre los ticks 2000 y 11000 durante 1500 ticks al mercado, la herrería o la posada. Sale con probabilidad 3/4 si es curioso, 1/2 si es paciente y 1/4 si es reservado, de modo que en cada momento hay fuera alrededor de uno de cada diez.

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

`Accessories` gestiona la ranura de espalda propia: un `Slot` respaldado por el adjunto `equipped_back`, como la bolsa de monedas, que se conserva al morir con `keepInventory` y si no se suelta. Admite los objetos de la etiqueta `medievalrpg:back_accessories`. Cuando `ModList` informa de `curios`, la ranura propia se desactiva y su contenido vuelve al inventario. Los efectos se consultan mediante `CuriosCompat`, la única clase que referencia la API de Curios, y solo se carga en ese caso. La API se compila como `compileOnly` y el JAR no la incluye. Los datos `curios/tags/item/back.json` y `curios/entities/player.json` registran la capa y la ranura `back` del jugador. Otros mods de accesorios con capa de compatibilidad con Curios deberían aprovechar la misma ruta, pero no se ha probado.

## Interfaz gráfica

Todas las pantallas del cliente heredan de `client/gui/MedievalScreen`. La clase oscurece el mundo, centra la ventana con `layout(ancho, alto)`, dibuja el panel y pone el título en una cinta que se puede cambiar con `heading()`. Los elementos comunes están en `client/gui`:

- `MedievalGui`: sprites, colores (tinta, carmesí, dorado, crema) y utilidades para dibujar el panel, el hueco hundido, la cinta, el separador, la barra, las filas alternas, los párrafos y los importes con iconos de monedas.
- `MedievalButton`: botón de madera tallada con estados normal, resaltado e inactivo. Con `selected(true)`, una pestaña activa conserva el ribete dorado.
- `MedievalEditBox`: casilla de texto escrita a tinta sobre un hueco de pergamino.
- `MedievalTooltips`: tiñe los tooltips mediante `RenderTooltipEvent.Color`, solo dentro de las pantallas del mod. En 1.21.1 el fondo del tooltip no admite sprites.

Los sprites están en `assets/medievalrpg/textures/gui/sprites` y usan el escalado de GUI de 1.21 (`nine_slice` o `tile` en el `.png.mcmeta`). Son pixel art original y se generan con `python3 tools/gui_art.py sprites madera <carpeta>`. El mismo script genera las maquetas de comparación con `mockup <estilo> <archivo.png>`, y conserva las paletas de los estilos descartados («piedra» y «codice»). El HUD de nivel y las ranuras de bolsa y espalda del inventario usan los sprites `hud` y `slot`. `FoundationChecks` comprueba que existe cada sprite de `MedievalGui.SPRITES` y que el tamaño declarado en su `.mcmeta` coincide con el de la imagen.
