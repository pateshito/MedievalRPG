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

El comercio de la fase 11 funciona con precios según el carisma y la amistad, y la fase 12 ya tiene encargos de entrega y de caza con diario e indicadores. Lo siguiente es probar ambos en el cliente y seguir con los servicios de la fase 11 (reparación, curación y alojamiento) y con los gremios y contratos del tablero de la fase 13, que reutilizarán el motor de encargos. El MVP incluye una aldea inicial grande y segura, creación de personaje, progresión manual, pergamino, bolsa comprable, NPC persistentes con oficios, comercio, misiones y tablero de gremio.
