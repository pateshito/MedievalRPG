# Configuración

En el primer arranque del servidor lógico se crea `config/medieval_rpg/settings.json` si falta. En desarrollo, la carpeta de configuración queda bajo `run/`. Esto se aplica tanto al servidor dedicado como al servidor integrado al abrir un mundo.

```json
{
  "schema_version": 1,
  "log_player_sync": false
}
```

`schema_version` es un entero y debe valer `1`. `log_player_sync` habilita en el registro del servidor una entrada de diagnóstico con el UUID del jugador por cada envío del perfil. Los dos campos son obligatorios y se rechazan claves desconocidas y duplicadas.

Ejecuta `/rpg reload` como operador para aplicar el archivo sin reiniciar. Si falla, el servidor mantiene el último valor válido y registra la causa y el archivo. En el arranque con un archivo inválido usa el valor predeterminado. El archivo inválido se conserva para que el administrador pueda corregirlo.

El TOML de ejemplo de la plantilla contenía parámetros de demostración. Si existe en una instancia anterior, este cambio no lo migra ni lo sobrescribe. El archivo de skins y las definiciones de cada sistema se incorporan en sus fases.

## Progresión

En el arranque del servidor se lee `config/medieval_rpg/progression.json` y se genera si falta.

```json
{
  "schema_version": 1,
  "max_level": 50,
  "first_level_xp": 100,
  "extra_xp_per_level": 25,
  "quadratic_xp_per_level": 1,
  "points_per_level": 5
}
```

| Campo | Rango |
|---|---|
| `schema_version` | 1 |
| `max_level` | 1–500 |
| `first_level_xp` | 1–1.000.000 |
| `extra_xp_per_level` | 1–100.000 |
| `quadratic_xp_per_level` | 0–100, opcional (1 si falta) |
| `points_per_level` | 1–100 |

Se necesitan `first_level_xp + extra_xp_per_level × nivel + quadratic_xp_per_level × nivel²` puntos de XP para subir. Con los valores predeterminados, del nivel 1 al 2 cuesta 126, del 49 al 50 cuesta 3.726 y llegar a 50 cuesta 76.050 en total. Con `quadratic_xp_per_level` a 0 la curva es lineal, como antes de este campo. El excedente pasa al siguiente nivel y se descarta al alcanzar el máximo. Un archivo inválido se conserva y se registran los errores al arrancar con los valores predeterminados. Todos los campos son obligatorios salvo `quadratic_xp_per_level`, para que los archivos anteriores sigan siendo válidos.

Los cambios requieren reiniciar el servidor lógico. Los niveles y puntos ya ganados se conservan. Reducir el máximo suspende las nuevas ganancias para perfiles en el máximo o por encima. El siguiente premio aplica la nueva curva a los jugadores que aún pueden subir.

## Fuentes de XP

En el arranque del servidor se lee `config/medieval_rpg/xp_sources.json` y se genera si falta. Define la XP RPG general de cada actividad. La XP de profesiones y maestrías es aparte.

| Campo | Predeterminado | Uso |
|---|---|---|
| `schema_version` | 1 | Debe valer 1. |
| `monster_health_factor` | 0,5 | XP por monstruo = vida máxima × factor, mínimo 1 (zombi 10, Wither 150). 0 desactiva la fuente. Cuenta el golpe cuerpo a cuerpo y las flechas o tridentes del jugador. Solo los monstruos de aparición natural, generación de chunks, estructuras, patrullas, eventos, jinetes y generadores de desafío, además del Wither y el dragón. Los de generador, huevo o comando no dan XP. |
| `ore_xp` | carbón, cobre y cuarzo 1 · redstone y oro del Nether 2 · hierro 3 · lapislázuli 4 · oro 5 · diamante 15 · esmeralda 20 · restos ancestrales 30 | XP por bloque, con su variante de pizarra profunda. |
| `default_ore_xp` | 1 | Bloques con la etiqueta `c:ores` que no están en `ore_xp`, como los minerales de otros mods. |
| `crop_xp` | 1 | Cultivo maduro cosechado, verruga del Nether madura o cacao maduro. |
| `fishing_xp` | 2 | Captura de pesca. |
| `fishing_treasure_xp` | 5 | Captura con un tesoro: libro encantado, etiqueta, montura, caparazón de nautilo u objeto encantado. |
| `trade_xp` | 1 | Compra o venta completada con un residente. |
| `trade_daily_limit` | 20 | Operaciones con XP por jugador y día del juego. |
| `profession_multiplier` | 2 | Multiplicador de 1 a 10 para la XP de una actividad de un oficio aprendido: minerales con minería, cultivos con agricultura y compras o ventas con comercio. Es opcional: los archivos antiguos usan 2. |

Solo dan XP los bloques con la etiqueta `c:ores`, que son los que el mod protege contra colocar y romper el mismo bloque. Un mineral roto sin la herramienta adecuada no da XP. Un archivo inválido se conserva, se registra el error y se usan los valores predeterminados. Los cambios requieren reiniciar el servidor lógico.

## Profesiones

En el arranque del servidor se lee `config/medieval_rpg/professions.json` y se genera si falta. Define qué residente enseña cada profesión y qué hay que entregarle.

| Campo | Uso |
|---|---|
| `schema_version` | Debe valer 1. |
| `max_professions` | Profesiones a la vez por jugador. Predeterminado 2. |
| `professions` | Mapa de profesión a `{ "master": rol, "costs": [...] }`. Cada coste es `{ "item": id, "count": n }` o `{ "tag": etiqueta, "count": n }`. Basta con una de las opciones (de una a cuatro). |

Las esmeraldas no son moneda en este mod: si un coste pide esmeraldas (el objeto, su bloque o una etiqueta de esmeraldas), esa profesión usa su entrega predeterminada, se avisa en el registro y el archivo se reescribe.

Profesiones: `mining`, `woodcutting`, `farming`, `smithing`, `tailoring`, `cooking`, `trading` y `hunting`. Las maestrías de armas (`swords`, `axes`) no se aprenden y se rechazan aquí. Roles de maestro: `smithy`, `farm`, `market`, `inn`, `guild`, `barracks`, `storehouse` y `town_hall`.

| Profesión | Maestro | Entrega predeterminada |
|---|---|---|
| Herrería | herrero (`smithy`) | 8 lingotes de hierro |
| Minería | herrero (`smithy`) | 16 de carbón |
| Agricultura | granjero (`farm`) | 16 de trigo |
| Sastrería | sastre del mercado (`market`) | 8 de lana (`minecraft:wool`) |
| Cocina | tabernero (`inn`) | 8 de pescado crudo (`c:foods/raw_fish`) o 8 de carne cruda (`c:foods/raw_meat`) |
| Comercio | maestro del gremio (`guild`) | 16 de papel |
| Caza | guardia del cuartel (`barracks`) | 8 de cuero |
| Tala | guarda del almacén (`storehouse`) | 16 troncos (`minecraft:logs`) |

### Ventajas de los oficios

Cada oficio aprendido da ventajas que crecen con su rango (100 XP por rango) y llegan al máximo en el rango 20. Un oficio abandonado deja de darlas, y al volver a aprenderlo se recuperan con la XP guardada. Los valores son fijos en el código.

| Oficio | Ventaja al máximo |
|---|---|
| Minería | +40 % de velocidad al picar con pico y 20 % de probabilidad de copia de cada botín de mineral natural (nunca del propio bloque con toque de seda). |
| Tala | +40 % de velocidad con hacha y 20 % de probabilidad de copia de los troncos naturales. |
| Agricultura | 25 % de probabilidad de copia de cada botín de un cultivo maduro. |
| Caza | 20 % de probabilidad de copia de cada botín de un animal salvaje adulto. |
| Herrería | +30 % de durabilidad en herramientas, armas y armaduras de metal fabricadas. |
| Sastrería | +30 % de durabilidad en armaduras de cuero y 20 % de probabilidad de una alfombra, cama o estandarte de más. |
| Cocina | 20 % de probabilidad de una ración de más por cada comida cocinada o fabricada. |
| Comercio | Hasta un 10 % mejor precio al comprar y vender, sumado al de Carisma. |

Además, la XP general de las actividades de un oficio aprendido se multiplica por `profession_multiplier` (2 por defecto, ver «Fuentes de XP»).

Reducir `max_professions` no quita profesiones ya aprendidas, pero impide aprender nuevas hasta quedar por debajo del límite. Un archivo inválido se conserva, se registra el error y se usan los valores predeterminados.

## Skins de aldeanos

`config/medieval_rpg/villager_skins.json` contiene exactamente cuatro listas: `male`, `female`, `boy` y `girl`. Cada entrada es una URL HTTPS directa en el puerto 443. En una instalación nueva, el archivo se genera con la skin adulta validada en las categorías `male` y `female`. Las categorías infantiles empiezan vacías y usan apariencias locales. El servidor selecciona una URL al crear al aldeano y la conserva con su identidad. El comando administrativo `/rpg skin reload` valida y recarga las listas para nuevas selecciones.

El cliente intenta descargar la skin seleccionada por el servidor automáticamente y usa una apariencia local cuando no hay URL o la descarga falla. Para desactivar las descargas, añade `-Dmedievalrpg.remoteSkins=false` a los argumentos de Java del cliente. El proveedor de la skin puede ver la IP del cliente cuando descarga una imagen. Se admiten PNG de 64 × 64 y 64 × 32.

Opcionalmente, crea `config/medieval_rpg/skin_allowed_hosts.txt` con un dominio exacto por línea. Con una lista de dominios, solo se aceptan nuevas URL de esos orígenes. Los NPC que ya existen conservan su referencia al recargar.

Usa skins dibujadas para **Slim** en `female` y `girl`, y para el modelo clásico en `male` y `boy`. El modelo se elige por la identidad del aldeano.

## Vida de los NPC

NeoForge crea `config/medievalrpg-server.toml` en la instancia del servidor o del cliente de desarrollo.

| Opción | Predeterminado | Efecto |
|---|---:|---|
| `daysPerYear` | 7 | Días de Minecraft por año de vida. |
| `populationLimit` | 120 | Límite para nacimientos en la aldea inicial. |
| `birthCooldownDays` | 14 | Días mínimos entre nacimientos de la misma madre. |
| `naturalDeath` | `true` | Fallecimiento al alcanzar la longevidad de la raza. |
| `births` | `true` | Nacimientos de residentes gestionados por el mod. |

La sección `[king]` del mismo archivo ajusta el camino hasta el rey de la capital:

| Opción | Predeterminado | Efecto |
|---|---:|---|
| `passRank` | 3 | Rango de gremio que pide el salvoconducto de la Torre: 0 = E, 1 = D, 2 = C, 3 = B, 4 = A, 5 = S, 6 = SS. |
| `duelLevel` | 30 | Nivel RPG desde el que el rey acepta el duelo. |
| `duelSeconds` | 60 | Segundos que hay que aguantar para ganar el duelo. |
| `duelDamage` | 100 | Daño al rey que gana el duelo en el acto. |
| `darkKingDays` | 7 | Días hasta que vuelve un rey muerto, el Oscuro o el de la Corona. |
| `conquestDays` | 5 | Días que sigue en ruinas una aldea tomada por la Legión. |
| `warDays` | 3 | Días, más o menos, entre dos ejércitos que marchan solos contra una aldea. 0 = ninguno. |
| `festivalDays` | 12 | Días entre dos fiestas de la misma aldea. 0 = ninguna. |
| `dragonDays` | 7 | Días, más o menos, entre dos aldeas atacadas por un dragón cuya guarida ya ha visto alguien. 0 = ninguno. |
| `dragonReturnDays` | 20 | Días hasta que otro dragón ocupa la guarida de uno muerto. |
| `holdAttackDays` | 5 | Días, más o menos, entre dos ataques a la aldea de un jugador, contando solo los que juega quien la fundó. 0 = ninguno. |
| `pirateMinutes` | 14 | Minutos navegando por océano profundo, más o menos, entre dos barcos pirata. De noche cuentan doble. 0 = ninguno. |
| `family.childDays` | 20 | Días que tarda en crecer un hijo de un jugador. |
| `family.familySize` | 24 | Miembros que puede tener como mucho la familia de un jugador, sin contar a los jugadores. |

Las misiones del rey y las habilidades definitivas van dentro del mod (`data/medievalrpg/king/quests.json`, `dark_quests.json` y `data/medievalrpg/skills/ultimates.json`) y no son configurables.

## Comercio

En el arranque del servidor se lee `config/medieval_rpg/trade.json` y se genera con los valores predeterminados si falta. Cada clave de `shops` es el oficio de un residente: `smithy`, `farm`, `market`, `inn`, `guild`, `barracks`, `town_hall` o `storehouse`. Los precios están en cobres: 100 cobres son una plata y 100 platas, un oro.

```json
{
  "schema_version": 2,
  "shops": {
    "guild": {
      "starting_capital": 1000,
      "sells": [{ "item": "medievalrpg:scroll_of_rebirth", "price": 1000 }],
      "buys": [
        { "item": "minecraft:paper", "price": 3, "limit": 24 },
        { "item": "minecraft:lapis_lazuli", "price": 10, "limit": 16 }
      ],
      "starting_stock": [{ "item": "medievalrpg:scroll_of_rebirth", "count": 1 }],
      "production": [{
        "inputs": [
          { "item": "minecraft:paper", "count": 3 },
          { "item": "minecraft:lapis_lazuli", "count": 2 }
        ],
        "output": { "item": "medievalrpg:scroll_of_rebirth", "count": 1 },
        "ticks": 2400,
        "max_stock": 2
      }]
    }
  }
}
```

- `starting_capital` y `starting_stock` se aplican una sola vez, la primera vez que un jugador abre la tienda de ese residente. Después, el capital se guarda con el registro de residentes y las existencias en el inventario del aldeano.
- `sells` son los productos que el residente vende. Solo puede vender lo que tiene en su inventario.
- `buys` son los productos que compra. `limit` es cuántas unidades admite guardar como máximo (1–512). También deja de comprar cuando le falta capital o espacio.
- `production` son las recetas que el residente fabrica durante su jornada, junto a su puesto. Usa la primera receta cuyos materiales tenga en el inventario. `inputs` admite de 1 a 4 materiales, `ticks` es la espera hasta el siguiente trabajo (20–24 000) y `max_stock` deja de fabricar cuando ya guarda esa cantidad del producto (1–64, 8 por defecto). Los materiales llegan cuando los jugadores se los venden o, en el caso del granjero, de su cosecha.
- Cada lista admite hasta 8 entradas. Un oficio no puede comprar un objeto por más de lo que lo vende, para impedir beneficios infinitos al revender.
- `services` (opcional) son los trabajos que hace: `{ "id": "repair", "price": 4 }`. `repair` cobra `price` por cada décima de durabilidad perdida del objeto de la mano principal; `heal` (curar) y `lodging` (alojamiento, que también fija la reaparición) cobran `price` una vez. Cada servicio puede aparecer una vez por oficio.
- Los precios se ajustan solos por oferta y demanda: lo que vende sube un 25 % si le queda menos de la mitad de su existencia habitual (la reserva inicial o la mitad de `max_stock`, la mayor) y baja un 10 % si tiene el doble; lo que compra se paga entero hasta la mitad de `limit` y después baja hasta la mitad del precio.
- Una vez al día, una tienda con menos de la cuarta parte de `starting_capital` recibe una décima parte de él.
- El almacén (`storehouse`) reparte cada minuto entre los talleres de su aldea: compra a su precio de `buys` lo que les sobre por encima de cuatro tandas de sus recetas (salvo lo que el taller vende o compra a los jugadores) y les vende al mismo precio los materiales que les falten.

Si a un `trade.json` le falta alguno de los oficios predeterminados, se añade con sus valores de fábrica al cargarlo, sin reescribir el archivo.

Un `trade.json` con `schema_version` 1 se mueve a `trade.v1.json` y se genera el catálogo nuevo. Si quieres conservar precios propios, cópialos desde la copia. Si el archivo es inválido o nombra un objeto desconocido, el servidor registra el error, usa el catálogo predeterminado y no sobrescribe el archivo. Los cambios se aplican al reiniciar el servidor.

## Encargos

En el arranque del servidor se lee `config/medieval_rpg/errands.json` y se genera con los valores predeterminados si falta. Si el archivo no es válido, se registra el error, se usan los valores predeterminados y el archivo no se sobrescribe.

```json
{
  "schema_version": 3,
  "interval_minutes": 15,
  "offer_minutes": 30,
  "scope": "village",
  "active_radius": 160,
  "max_available_per_village": 3,
  "max_active_per_player": 3,
  "definitions": [
    { "id": "smith_iron", "roles": ["smithy"], "type": "gather", "target": "minecraft:iron_ingot",
      "min": 3, "max": 6, "base_copper": 10, "copper_per_unit": 12, "xp": 25 },
    { "id": "guard_zombies", "roles": ["barracks"], "type": "hunt", "target": "minecraft:zombie",
      "min": 3, "max": 6, "base_copper": 15, "copper_per_unit": 8, "xp": 35, "time_limit_minutes": 0 }
  ]
}
```

- `interval_minutes` y `offer_minutes` son minutos de tiempo de servidor activo (1–1440). Cada intervalo se hace una ronda y las ofertas sin aceptar caducan pasado `offer_minutes`.
- `scope`: con `village`, cada aldea que tenga un jugador a menos de `active_radius` bloques de su plaza ofrece un encargo por ronda. Con `global`, solo lo ofrece una de esas aldeas, elegida al azar.
- `max_available_per_village` limita las ofertas abiertas de cada aldea, y `max_active_per_player`, los encargos que un jugador lleva a la vez.
- `type` puede ser:
  - `gather`: traer objetos (`target` es un objeto o una etiqueta `#minecraft:logs`).
  - `craft`: lo mismo, con algo que hay que fabricar (una estantería, un cubo, una tarta).
  - `hunt`: matar criaturas (`target` es una criatura, una etiqueta de entidades o `monster`).
  - `explore`: ir a un lugar. `target` es `place`, y `min`/`max` son la distancia en bloques desde la plaza (16 o más). El lugar se sortea al ofrecer el encargo, y cuenta al llegar a 16 bloques de él.
  - `visit`: ir a ver a otro residente de la aldea y volver. `target` es `family` (su pareja, sus padres o sus hijos) o `neighbour` (cualquier otro). Cuenta al llegar a 5 bloques de esa persona; si muere, el encargo fracasa.
  - `transport`: llevar un paquete a otro residente y volver a cobrar. `target` es `family`, `neighbour` o `workshop` (un adulto con tienda o taller, de otro oficio). El paquete se entrega al aceptar, hace falta sitio en el inventario, y se entrega solo al llegar a 5 bloques de esa persona con él encima.
  - `escort`: acompañar al aldeano que lo pide hasta un lugar (`target` `place`, distancia `min`–`max`). El aldeano sigue al jugador mientras dure el encargo, se queda esperando si el jugador se aleja más de 32 bloques, y el encargo queda listo cuando llega a 8 bloques del lugar. Si muere por el camino, fracasa.
  - `recover`: encontrar algo que el aldeano perdió en un lugar (`target` `place`). El objeto aparece en el suelo, brillando, cuando el jugador llega a 24 bloques del lugar, y vuelve a aparecer si desaparece. Se entrega al aldeano.
  - Los paquetes y los objetos perdidos solo sirven para su encargo: desaparecen del inventario cuando el encargo termina de cualquier forma.
- `traits` (opcional) triplica el peso cuando el carácter del aldeano es uno de la lista (`patient`, `curious`, `reserved`, `cheerful`, `grumpy`, `proud`, `shy`). `with_children: true` lo triplica cuando el aldeano tiene hijos pequeños.

- Cada definición tiene un `id` único y los `roles` que la ofrecen: `smithy`, `farm`, `market`, `inn`, `guild`, `instructor`, `barracks`, `town_hall`, `storehouse`, `home` (vecinos) o `*` (cualquiera).
- La cantidad se sortea entre `min` y `max` (1–256). La recompensa es `base_copper + copper_per_unit × cantidad` cobres. `xp` es la XP RPG, `friendship` la amistad que se gana (0–20, 3 por defecto), `time_limit_minutes` el plazo para terminar una vez aceptado (0 = sin plazo) y `weight` el peso al sortear (1–100).
- Al cargar se comprueba que existen los objetos y entidades nombrados. Para mostrar bien el nombre de una etiqueta nueva, añade la traducción `errand.medievalrpg.target.tag.<namespace>.<ruta>`.

Un `errands.json` con `schema_version` 1 se mueve a `errands.v1.json` y se genera el catálogo nuevo con los tipos nuevos. Uno con `schema_version` 2 se copia a `errands.v2.json` y se le añaden los encargos predeterminados de transporte, escolta y objetos perdidos cuyo `id` no use; el resto del archivo se conserva.

## Gremios

En el arranque del servidor se lee `config/medieval_rpg/guilds.json` y se genera con los valores predeterminados si falta. Si el archivo no es válido, se registra el error, se usan los valores predeterminados y el archivo no se sobrescribe.

```json
{
  "schema_version": 3,
  "contract_interval_minutes": 20,
  "contract_offer_minutes": 120,
  "max_contracts_per_village": 4,
  "starting_treasury": 5000,
  "rank_thresholds": [0, 50, 150, 300, 600, 1000, 1600],
  "contracts": [
    { "id": "d_iron", "type": "gather", "target": "minecraft:iron_ingot", "min": 16, "max": 24,
      "base_copper": 50, "copper_per_unit": 15, "xp": 100, "rank": "D", "reputation": 15, "time_limit_minutes": 120 },
    { "id": "smith_gold", "type": "gather", "target": "minecraft:gold_ingot", "min": 8, "max": 16,
      "base_copper": 80, "copper_per_unit": 20, "xp": 150, "rank": "C", "reputation": 25, "guild": "smiths" },
    { "id": "c_raid_party", "type": "hunt", "target": "#medievalrpg:raiders", "min": 8, "max": 12,
      "base_copper": 150, "copper_per_unit": 20, "xp": 250, "rank": "C", "reputation": 30, "coop": true }
  ]
}
```

- `contract_interval_minutes` es cada cuánto publica el gremio un contrato (minutos de servidor activo), y `contract_offer_minutes` cuánto sigue publicado sin que nadie lo acepte. No dependen de los 15/30 minutos de los encargos personales.
- `rank_thresholds` es la reputación de cada rango, de E a SS: siete valores crecientes que empiezan en 0.
- Cada contrato tiene `type` `gather`, `craft`, `hunt` o `explore` (no `visit`), con los mismos campos que un encargo, más `rank` (el rango mínimo: E, D, C, B, A, S o SS) y `reputation` (la que da al entregarlo). En `explore`, `min` y `max` admiten hasta 1000 bloques; en los demás, hasta 256 unidades.
- `starting_treasury` es la tesorería inicial de cada gremio. Una vez al día, si está por debajo, recupera una décima parte de ese valor.
- `guild` (opcional) dice qué gremio publica el contrato. Vacío es el gremio de aventureros (tablero y maestro del gremio); `merchants`, `smiths` y `mages` son los gremios temáticos, que funcionan en edificios que ya existen y los dirige el trabajador del mercado, el herrero o el instructor de clase. Cada gremio temático tiene su propia inscripción, reputación, rangos y tesorería, y sus contratos solo se ven y se entregan hablando con quien lo dirige.
- Ventajas de los gremios temáticos por rango (E = 0 … SS = 6): los mercaderes dan un 2 % de mejor precio por rango con todos los vecinos de su aldea; los herreros, un 4 % por rango en la herrería; los magos acortan los tiempos de recarga de las habilidades un 3 % por rango (cuenta el mejor rango entre todas las aldeas). La suma de las ventajas de precio, el Carisma y el oficio de comercio no pasa del 50 %.
- `coop: true` (solo en cacerías) hace un contrato compartido: después de que alguien lo acepte, hasta dos miembros más pueden unirse desde el mismo sitio. Cuentan las muertes de todos, cualquiera puede entregarlo, todos reciben la XP y la reputación, y el dinero se reparte a partes iguales en la bolsa de cada uno (si no cabe, se lo queda quien entrega). Si quien lo aceptó lo abandona, sigue el primer ayudante.

Un `guilds.json` con `schema_version` 1 se copia a `guilds.v1.json` y se le añaden los contratos predeterminados de los gremios temáticos y las cacerías compartidas cuyo `id` no use; el resto del archivo se conserva. Uno con `schema_version` 2 se copia a `guilds.v2.json`: los contratos predeterminados que pedían un evocador, un devastador o saqueadores dejan paso a los de los fortines, y los que hayas cambiado se conservan.

En las cacerías, `target` admite además `medievalrpg:captain` (el capitán de un fortín) y `medievalrpg:shaman` (un chamán de los fortines o un evocador). Las etiquetas `#medievalrpg:raiders`, `#medievalrpg:stronghold_warriors` y `#medievalrpg:war_beasts` reúnen a la gente de los fortines con los saqueadores que se les parecen. Al aceptar una de estas cacerías, el jugador recibe el rumbo del fortín más cercano.

## Interfaz (cliente)

Cada jugador la ajusta en su equipo desde Mods → Medieval RPG → Configurar, o en `config/medievalrpg-client.toml`. Los cambios se aplican al momento.

| Opción | Uso |
|---|---|
| `raceModel` | Tu personaje se ve con el modelo de su raza. Apagado, con tu skin y la armadura que llevas. Por defecto, encendido. |
| `modMotion` | Tu personaje usa las animaciones del mod. Apagado, las de Minecraft; con tu skin siempre son esas. Por defecto, encendido. |
| `ownMusic` | Música del mod en jefes, batallas, capitales, mazmorras de gremio y fiestas. Su volumen es el de la música del juego. Por defecto, encendida. |
| `hudScale` | Tamaño de la placa de nivel, XP, maná y estamina, en porcentaje. De 50 a 150; por defecto 75. |
| `errandMarkScale` | Tamaño de las marcas «!» y «?» sobre los aldeanos, en porcentaje. De 50 a 300; por defecto 100. |
| `errandMarkDistance` | Distancia máxima, en bloques, a la que se dibujan esas marcas. De 8 a 64; por defecto 64. |
| `storyTracker` | Muestra en pantalla el paso actual de la historia y hacia dónde ir. También se cambia en el libro de la historia (**I**). Por defecto, encendido. |
| `hudCorner` | Esquina donde se dibuja: `AUTO` (por defecto), `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT` o `BOTTOM_RIGHT`. `AUTO` la pone arriba, en el lado contrario al minimapa de Xaero, si está instalado: a la derecha si el minimapa está arriba a la izquierda y a la izquierda en cualquier otro caso. Arriba a la derecha, la placa baja para no tapar los iconos de efectos. |
