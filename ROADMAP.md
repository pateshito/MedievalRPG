# Hoja de ruta

El orden sigue la sección 34 de la [especificación maestra](MEDIEVAL_RPG_MASTER_SPEC.md). El estado y las tareas de cada fase se registran en [PROGRESS.md](PROGRESS.md).

| Fase | Entregable | Dependencias principales |
|---:|---|---|
| 1 | Fundamentos de NeoForge, datos, configuración, red y comandos | Java 21, Minecraft 1.21.1 y NeoForge 21.1.x |
| 2 | Nivel y XP RPG, puntos manuales, atributos y HUD | Perfil y red |
| 3 | Creación de personaje, razas, clases, dimensiones y habilidades | Perfil, atributos y capa de cliente |
| 4 | Pergamino de Renacimiento | Asignación manual y sincronización |
| 5 | Monedas y bolsa equipada con ranura visible | Persistencia, red y menús |
| 6 | Maestrías, profesiones y afinidades raciales | Razas, clases y acciones de juego validadas |
| 7 | NPC, identidad y skins | Dimensiones y persistencia |
| 8 | Aldeas medievales y aparición inicial | NPC, estructuras, terreno y POI |
| 9 | Familias, relaciones y rutinas | Identidad, aldeas y navegación |
| 10 | Profesiones de NPC y guardias | Rutinas, edificios e inventarios |
| 11 | Comercio, servicios y economía | Producción y transacciones con monedas |
| 12 | Misiones dinámicas | NPC, persistencia, necesidades, recompensas y reloj de simulación |
| 13 | Gremios y tableros | Edificios, economía y motor de misiones |
| 14 | Integraciones opcionales y lanzamiento | Sistemas jugables, balance y pruebas de compatibilidad |

La prioridad inmediata es completar las cadenas de producción de la fase 10 y pasar al comercio de la fase 11, del que dependen el puesto de bolsas de la aldea y la bolsa comprable del MVP. El MVP incluye una aldea inicial grande y segura, creación de personaje, progresión manual, pergamino, bolsa comprable, NPC persistentes con oficios, comercio, misiones y tablero de gremio.
