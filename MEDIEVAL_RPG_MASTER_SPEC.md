# Medieval RPG — Especificación maestra e instrucciones de desarrollo

> Documento de referencia para una IA desarrolladora y para los colaboradores del proyecto.  
> **Minecraft Java Edition 1.21.1 · NeoForge 21.1.x · Java 21**  
> Nombre y `modid` provisionales: `medieval_rpg`.  
> Estado: diseño y requisitos; no implica que los sistemas estén implementados o probados.

## 0. Cómo utilizar este documento

Actúa como un desarrollador senior de mods de Minecraft, especializado en NeoForge, Java, arquitectura de software, generación procedural, inteligencia artificial de NPC, persistencia, networking y diseño de sistemas RPG.

Tu tarea es desarrollar un mod funcional, modular, extensible y estable que cumpla esta especificación. Léela completa antes de escribir código. Si existe un repositorio, inspecciona su código, recursos, documentación y estado de compilación antes de modificarlo. Si no existe, inicialízalo desde una plantilla oficial compatible de NeoForge 1.21.1.

Este documento consolida las ideas originales del proyecto y las modificaciones posteriores. En particular, la **asignación manual de estadísticas, las monedas de cobre/plata/oro y la bolsa equipable** sustituyen cualquier propuesta anterior incompatible.

Convenciones:

- **OBLIGATORIO:** requisito explícito del usuario o condición indispensable de funcionamiento.
- **PROPUESTA:** decisión de diseño inicial modificable; sus valores no son definitivos.
- **FUTURO:** ampliación prevista que no debe bloquear las primeras versiones.
- No interpretes una propuesta como autorización para eliminar un requisito obligatorio. Si necesitas cambiar una decisión importante, registra la justificación y consulta al responsable del proyecto cuando sea necesario.
- No intentes implementar todo de una vez. Completa una fase funcional, compila, prueba, documenta y luego continúa.

### 0.1. Requisitos esenciales que nunca deben perderse

1. Minecraft 1.21.1 con NeoForge, no Forge antiguo ni Fabric.
2. RPG medieval con razas, clases, estadísticas, maestrías y profesiones.
3. El jugador comienza en nivel RPG 0; la experiencia RPG es independiente de la vanilla.
4. Subir de nivel concede puntos sin distribuir; **ningún atributo aumenta automáticamente por subir de nivel**.
5. Cada raza y clase tiene multiplicadores por atributo; el jugador puede invertir puntos donde quiera, sin obligación de seguir su arquetipo.
6. Existe un objeto consumible que devuelve los puntos de atributos invertidos.
7. Los NPC tienen identidades, profesiones, personalidades, familias, antepasados, relaciones y rutinas persistentes.
8. Las skins de NPC se gestionan mediante un JSON con exactamente cuatro categorías principales: hombre, mujer, niño y niña; cada entrada es únicamente una URL de imagen de skin.
9. Cada 15 minutos se ofrece una misión aleatoria de aldeano; si nadie la acepta en 30 minutos, desaparece. La interpretación inicial es una misión por aldea activa.
10. Indicadores de misiones sobre NPC e integración opcional con minimapas compatibles.
11. Gremios físicos en las aldeas y tableros para contratos importantes.
12. Todo jugador nuevo comienza en una **aldea medieval grande**, funcional y segura, incluso si la generación normal no ofrece una adecuada.
13. Razas para jugadores y NPC; inicialmente skins, posteriormente modelos 3D que aportará el usuario.
14. Los edificios profesionales y los trabajos de los NPC tienen funciones reales, no son meramente decorativos.
15. Comercio mediante monedas propias de cobre, plata y oro, obtenibles entre otros medios al completar misiones.
16. Comercio o servicios con todos los NPC profesionales adultos y con comerciantes especializados.
17. Bolsa de monedas comprable a un NPC, que almacena exclusivamente monedas y se equipa en una ranura adicional del inventario, independiente de la armadura y la mano secundaria.
18. Todos los menús personalizados tienen temática medieval.
19. Las razas de jugadores y NPC tienen tamaños físicos e hitboxes diferenciados; el humano conserva el tamaño vanilla y el enano adulto puede caminar erguido por un túnel de un bloque de altura.
20. Los enanos destacan por defensa y resistencia y tienen afinidades adicionales para profesiones físicas, especialmente minería y tala, sin restringir la libertad de clase, atributos o profesión.

---

## 1. Visión general

Transformar Minecraft en un RPG medieval de mundo abierto, con inspiración en MMORPG, fantasía medieval, Skyrim y simuladores de comunidades vivas. El jugador decide quién quiere ser: aventurero, combatiente, mago, artesano, comerciante, explorador o una combinación libre.

Las aldeas deben sentirse como comunidades reales que existen independientemente del jugador. Sus habitantes trabajan, consumen recursos, producen bienes, se relacionan, forman familias, descansan, protegen la comunidad y generan necesidades. Esas necesidades dan origen a encargos, comercio y contratos.

La prioridad no es acumular funciones aisladas, sino conectar los sistemas:

```mermaid
flowchart TD
    A[Mundo medieval y aldeas] --> B[Jugador: raza y clase]
    A --> C[NPC: identidad y personalidad]
    B --> D[Progresión y atributos manuales]
    D --> E[Maestrías y profesiones]
    C --> F[Familias, relaciones y rutinas]
    F --> G[Producción, inventarios y economía]
    G --> H[Misiones personales y gremios]
    E --> H
    H --> I[Experiencia, monedas y reputación]
    I --> D
    I --> J[Comercio y bolsa de monedas]
    J --> G
```

Ejemplo de experiencia: un elfo explorador llega a la aldea inicial; el herrero se queda sin hierro, solicita 32 minerales y ofrece monedas. El jugador entrega el mineral, el herrero lo utiliza para fabricar herramientas y el mercader distribuye productos. Por la noche los guardias patrullan y las familias se refugian. El gremio ofrece un contrato para investigar una mina abandonada. El jugador progresa y elige libremente sus atributos.

## 2. Requisitos técnicos y compatibilidad

- Minecraft Java Edition **1.21.1**, NeoForge **21.1.x**, Java **21**, Gradle mediante wrapper.
- No modificar la versión de Minecraft, el loader ni introducir dependencias obligatorias sin autorización.
- Funcionar tanto en partida individual (servidor integrado) como en servidor dedicado multijugador.
- Separar estrictamente código común/servidor y código de cliente. Un servidor dedicado jamás debe intentar cargar clases de renderizado, pantallas o texturas del cliente.
- El servidor es la autoridad sobre estadísticas, inventarios, economía, misiones, progresión, entidades y permisos. El cliente solicita acciones y representa estados sincronizados.
- Usar API, mappings y eventos de la versión exacta. No inventar métodos ni copiar código de otras versiones sin adaptarlo.
- Mantener un diseño modular, sin dependencias circulares, con servicios, registros, interfaces y modelos de datos diferenciados.
- Utilizar JSON y datapacks para contenido modificable. No implementar comportamiento complejo mediante código arbitrario procedente de JSON; referenciar comportamientos Java registrados y validados.
- Localización al menos en español (`es_es`, con `es_cl` opcional) e inglés (`en_us`). Evitar textos de interfaz hardcodeados.
- Compatibilidad razonable con mods de worldgen, combate, inventario, equipos y minimapas. Las integraciones deben ser opcionales.
- Mantener el funcionamiento vanilla que no sea objeto explícito del RPG: experiencia de encantamientos, camas, reaparición posterior, dimensiones y demás mecánicas compatibles.
- Priorizar rendimiento, seguridad, migraciones de datos y estabilidad.

Referencias para consultar durante la implementación (verificar la versión y disponibilidad de cada API antes de usarla):

- NeoForge 1.21.1: https://docs.neoforged.net/docs/1.21.1/gettingstarted/
- Data Attachments: https://docs.neoforged.net/docs/1.21.1/datastorage/attachments/
- SavedData: https://docs.neoforged.net/docs/1.21.1/datastorage/saveddata/
- Networking: https://docs.neoforged.net/docs/1.21.1/networking/
- JourneyMap API: https://github.com/TeamJM/journeymap-api (buscar la rama/release compatible con 1.21.1).
- Xaero: investigar las capacidades de integración documentadas para las versiones concretas que se quieran soportar. No asumir una API de iconos dinámicos que no exista.

---

## 3. Creación del personaje

Al entrar por primera vez a un mundo, el jugador aparece en la aldea inicial grande y segura y se abre una interfaz medieval de creación de personaje.

El menú debe permitir:

- Introducir el nombre del personaje (independiente del nombre de cuenta Minecraft).
- Elegir raza y clase.
- Elegir apariencia, cuando esté disponible.
- Consultar características, estadísticas base, multiplicadores, ventajas y desventajas de cada opción, incluyendo altura, hitbox, movilidad y afinidades de maestría/profesión.
- Confirmar la creación con una vista previa.

Guardar la elección de forma persistente. El menú no vuelve a abrirse al morir, cambiar de dimensión o reconectarse si el personaje ya existe. Si se desconecta antes de confirmar, debe poder terminar el proceso más tarde. Evitar duplicar recompensas iniciales o permitir cambios gratuitos de clase/raza mediante reconexión. La bolsa de monedas no se entrega automáticamente al crear el personaje (propuesta inicial).

## 4. Razas

Implementar razas tanto para jugadores como para aldeanos. En la primera versión, utilizar un modelo humanoide compartido con skins diferentes y escalas físicas y visuales raciales propias desde el principio. El usuario diseñará modelos 3D de otras razas posteriormente; preparar puntos de extensión de modelos, renderizadores, texturas y animaciones desde el principio, separándolos de la lógica.

Razas iniciales propuestas:

| Raza | Afinidades orientativas |
|---|---|
| Humano | Equilibrio y versatilidad |
| Elfo | Magia, agilidad, precisión |
| Elfo oscuro | Sigilo y oscuridad |
| Enano | Defensa, vitalidad, resistencia, minería, tala, herrería y otros oficios físicos |
| Orco | Fuerza física y resistencia |
| Bestial | Agilidad y sentidos mejorados |

Cada raza debe tener identificador estable, nombre traducible, descripción, atributos base o modificadores iniciales, multiplicadores de atributos, bonificaciones, desventajas, habilidades raciales, esperanza de vida de los NPC, probabilidad de aparición, dimensiones físicas y escala visual, afinidades de XP profesional y de maestrías, y referencias opcionales a modelos y apariencias.

Las razas se definen mediante datos JSON. No deben restringir qué atributos, profesiones o clases puede elegir el jugador. No determinan obligatoriamente la personalidad ni el trabajo de un NPC. En jugadores, decidir y documentar cómo se aplica el modelo/skin de raza sin romper la apariencia original ni la compatibilidad con renderizadores de otros mods.

### 4.1. Tamaños físicos y hitboxes raciales

**OBLIGATORIO:** la raza determina diferencias reales de tamaño corporal, tanto para jugadores como para NPC RPG. No basta con reducir o aumentar el modelo renderizado. Las colisiones, la hitbox de combate y la altura de los ojos/cámara deben corresponder a la forma física efectiva. Los humanos adultos conservan el tamaño normal del jugador vanilla como referencia. Para NPC humanos RPG utilizar esa misma referencia corporal, sin alterar las dimensiones de los aldeanos vanilla ajenos al sistema.

Valores adultos iniciales propuestos (unidades en bloques, posición de pie, escala uniforme de referencia respecto al humano de 0.60 × 1.80):

| Raza | Altura objetivo | Ancho aproximado | Escala de referencia |
|---|---:|---:|---:|
| Humano | 1.80 | 0.60 | 1.0000 |
| Enano | 0.90 | 0.30 | 0.5000 |
| Elfo oscuro | 1.65 | 0.55 | 0.9167 |
| Elfo | 1.90 | 0.63 | 1.0556 |
| Bestial | 2.05 | 0.68 | 1.1389 |
| Orco | 2.25 | 0.75 | 1.2500 |

**Garantía de los enanos:** un enano adulto debe poder caminar y desplazarse normalmente, de pie, por túneles de sección libre de 1 × 1 bloque, sin activar sigilo, agacharse, nadar ni arrastrarse. Su altura de colisión de pie debe ser estrictamente inferior a 1 bloque (objetivo 0.90) y su ancho debe caber en la abertura. No utilizar no-clip ni desactivar colisiones para simularlo. Debe poder entrar, salir, girar, detenerse e interactuar dentro del túnel de forma normal. Los NPC enanos deben poder encontrar y recorrer esas rutas mediante su navegación normal.

Las razas grandes tienen ventajas y desventajas espaciales reales. Una raza de más de dos bloques de altura no debe atravesar erguida una abertura de dos bloques; debe utilizar una postura que quepa realmente o una ruta alternativa. La reducción de altura al agacharse no garantiza que todas las razas quepan en todos los huecos. Los humanos conservan sus posturas y dimensiones vanilla salvo efectos externos compatibles.

### 4.2. Implementación física, visual y sincronización

- Investigar primero `Attributes.SCALE` (atributo de escala disponible en Minecraft 1.21.1) y `EntityDimensions`, así como los puntos de extensión de NeoForge de la versión exacta. Preferir mecanismos nativos comprobados antes de recurrir a mixins o dependencias externas. Consultar https://lexxie.dev/neoforge/1.21.1/net/minecraft/world/entity/EntityDimensions.html y los mappings de la versión. Verificar su comportamiento específico con jugadores y NPC; no asumir que todos los cambios se resuelven únicamente con el atributo de escala.
- Aplicar dimensiones autoritativas en servidor y sincronizarlas con el cliente. Recalcular al confirmar la raza, cargar entidades, reconectar, morir/reaparecer, cambiar dimensión, cambiar de etapa vital y cuando cambien legítimamente las dimensiones. Usar modificadores identificables e idempotentes; no multiplicar la escala repetidamente al cargar ni aplicar dos veces el mismo factor al modelo y a la hitbox.
- Considerar colisiones por postura (de pie, agachado, nadando, arrastrándose, durmiendo, volando y montando), altura de ojos, cámara en primera y tercera persona, alcance de interacción y combate, raycasts, proyectiles, oclusión, puertas, escaleras, agua, saltos, vehículos, portales, camas, equipo, armadura, objetos sostenidos y animaciones. Conservar alcance y movimiento vanilla por defecto salvo cambios raciales explícitos y balanceados; no añadir ventajas ocultas por escalar el cuerpo.
- El jugador no puede enviar dimensiones arbitrarias al servidor. Validar factores finitos, positivos y acotados, coherencia física/visual y referencias de raza. Evitar cambios de tamaño que introduzcan al jugador dentro de bloques sólidos; verificar espacios seguros antes de aplicar un aumento y establecer una política de recuperación segura para migraciones, crecimiento y reaparición.
- Los NPC deben navegar según sus dimensiones reales y no según las de un humano estándar. Las camas, lugares de trabajo, POI, refugios, rutas y puntos de aparición deben ser accesibles para la raza correspondiente. Ajustar indicadores de misión y nombres a la altura efectiva.
- Los niños de cada raza usan dimensiones por etapa vital derivadas de su tamaño racial adulto; evitar duplicar escalado infantil y racial. Al crecer, comprobar que haya espacio para la nueva hitbox y resolver obstrucciones de forma segura.
- El modelo provisional debe reflejar el tamaño físico. Los futuros modelos 3D aportados por el usuario podrán tener proporciones distintas (por ejemplo, enanos robustos y orcos anchos), manteniendo la correspondencia con las dimensiones de colisión. Separar escala visual, dimensiones físicas y apariencia, sin convertirlas en ajustes contradictorios ni exigir nuevos campos en `villager_skins.json`.

### 4.3. Afinidades raciales de defensa, maestrías y profesiones

**OBLIGATORIO:** los enanos están especializados en defensa, resistencia y trabajos físicos, en especial minería y tala. La raza proporciona ventajas, no restricciones de clase, atributos o profesiones. El nivel RPG nunca asigna atributos automáticamente. El enano puede ser mago, comerciante o cualquier otra construcción; otras razas pueden dominar los mismos oficios.

Propuestas para el enano: fuerza 1.20×, vitalidad 1.30×, resistencia 1.50× y agilidad 0.80×. La defensa física debe beneficiarse de la resistencia/vitalidad mediante las fórmulas de atributos ya definidas, evitando contabilizar dos veces una misma bonificación. Diferenciar al enano defensivo del orco orientado a fuerza bruta.

| Afinidad del enano | Multiplicador de XP propuesto |
|---|---:|
| Minería | 1.50 |
| Tala / leñador | 1.40 |
| Herrería | 1.35 |
| Carpintería | 1.25 |
| Maestría de escudos | 1.30 |
| Maestría de hachas en combate | 1.25 |

Los multiplicadores de XP de profesiones y maestrías se aplican a acciones válidas de su sistema respectivo, de forma independiente de la XP RPG general. La tala es una actividad profesional diferenciada de la maestría de combate con hachas. No conceder XP de combate por cortar madera. Una raza sin afinidad explícita utiliza 1.00×. El progreso más rápido no cambia por sí solo el nivel máximo ni bloquea el acceso de las demás razas. Para NPC, aplicar las afinidades pertinentes a su progreso profesional, respetando consumo de recursos y límites de producción; no duplicar resultados ni crear materiales gratuitos.

Cada raza debe admitir afinidades profesionales y de maestrías propias mediante datos; definir las demás durante el balance. Ejemplo de fragmento conceptual de una definición racial (integrar con el esquema existente, no es un archivo completo ni una API implementada):

```json
{
  "id": "medieval_rpg:dwarf",
  "body": {
    "standing_height": 0.90,
    "standing_width": 0.30,
    "visual_scale": 0.50
  },
  "attribute_multipliers": {
    "strength": 1.20,
    "vitality": 1.30,
    "resistance": 1.50,
    "agility": 0.80
  },
  "profession_xp_multipliers": {
    "medieval_rpg:mining": 1.50,
    "medieval_rpg:woodcutting": 1.40,
    "medieval_rpg:blacksmithing": 1.35,
    "medieval_rpg:carpentry": 1.25
  },
  "mastery_xp_multipliers": {
    "medieval_rpg:shields": 1.30,
    "medieval_rpg:axes": 1.25
  }
}
```

Los identificadores, nombres de campos, dimensiones distintas de las garantías obligatorias y multiplicadores son propuestas configurables. Derivar la escala física de las dimensiones de referencia o utilizar un único factor cuando sea suficiente, sin aplicar dos veces el mismo cambio. La interfaz de creación debe mostrar diferencias de tamaño y sus consecuencias, además de afinidades.

## 5. Clases y habilidades

Clases iniciales propuestas: Guerrero, Caballero, Arquero, Explorador, Asesino, Mago, Hechicero, Paladín, Clérigo y Druida.

Cada clase debe definir descripción, estadísticas base o modificadores iniciales, multiplicadores por atributo, habilidades activas y pasivas, afinidades de armas, árbol de habilidades o especializaciones y condiciones de desbloqueo.

Las clases orientan y ofrecen ventajas; no bloquean una construcción libre. Un guerrero puede invertir en inteligencia, usar magia o practicar alquimia; un mago puede invertir en fuerza y luchar cuerpo a cuerpo. Los requisitos de habilidades concretas deben ser transparentes y no convertirse en restricciones arbitrarias de clase para atributos, profesiones o equipamiento general.

Las definiciones se cargan desde JSON. Las habilidades con comportamiento complejo deben referenciar implementaciones registradas en Java. La ejecución de habilidades, costes de maná/estamina, objetivos, tiempos de recarga y desbloqueos se validan en el servidor. No atribuir aumentos automáticos de estadísticas al nivel general.

## 6. Nivel y experiencia RPG

**OBLIGATORIO:** todos los personajes nuevos empiezan con nivel RPG 0 y experiencia RPG 0. La XP vanilla permanece separada y disponible para encantamientos, yunques, etc.

Fuentes de XP RPG: combate contra enemigos, misiones, exploración, descubrimiento de estructuras, actividades profesionales, objetivos especiales, jefes y eventos. Cada fuente debe validar una acción real y evitar explotación por acciones sin resultado, granjas automáticas, descubrimientos repetidos o recompensas duplicadas.

Implementar una curva configurable de experiencia creciente, límite máximo de nivel configurable y puntos de atributos concedidos por nivel. Los puntos de habilidades, si corresponden, son un recurso independiente. Si una recompensa permite subir varios niveles a la vez, conceder una sola vez los puntos de todos los niveles obtenidos.

**Subir de nivel solo desbloquea la progresión prevista y otorga puntos; no modifica por sí mismo ningún atributo principal ni derivado.** Las estadísticas derivadas solo cambian cuando cambian sus entradas (inversión manual, equipo, efectos, etc.). No usar el nivel directamente en fórmulas de daño, vida o maná si produce aumentos automáticos contrarios a esta regla.

Guardar nivel, XP, puntos asignados y disponibles al reiniciar, morir, desconectarse, cambiar de dimensión y recargar el mundo. El jugador puede acumular puntos indefinidamente hasta que decida invertirlos, dentro de límites técnicos seguros.

## 7. Atributos y distribución manual de puntos

### 7.1. Atributos principales

| Atributo | Función orientativa |
|---|---|
| Fuerza | Daño físico, armas pesadas |
| Destreza | Precisión, armas ligeras y a distancia |
| Vitalidad | Vida máxima y resistencia física |
| Inteligencia | Poder mágico y maná |
| Sabiduría | Regeneración de maná y resistencia mágica |
| Agilidad | Movilidad y velocidad de acciones |
| Resistencia | Aguante y defensa física |
| Carisma | Negociación, comercio y relaciones sociales |
| Suerte | Probabilidad de resultados favorables |

Atributos secundarios derivados: vida máxima, maná máximo, estamina máxima, daño físico y mágico, probabilidad de crítico, daño crítico, defensa física, resistencia mágica, regeneración y velocidad de movimiento.

### 7.2. Multiplicadores raciales y de clase

Cada raza y clase tendrá un multiplicador independiente para cada atributo. El coste de invertir un punto es el mismo sin importar la afinidad. El multiplicador determina el beneficio efectivo de ese punto, no la posibilidad de asignarlo.

Fórmula inicial propuesta:

```text
Atributo base = base común + ajustes iniciales de raza y clase
Atributo efectivo = (Atributo base + puntos asignados) × multiplicador racial × multiplicador de clase
```

Definir explícitamente redondeo, límites, precisión y orden de aplicación de equipo, efectos y atributos secundarios. Los valores internos pueden conservar decimales; la UI debe mostrarlos de forma coherente. Evitar multiplicadores inválidos, negativos, infinitos o fuera de límites razonables. Usar modificadores estables para los atributos vanilla correspondientes sin acumularlos cada vez que se carga el jugador.

Ejemplo de multiplicadores de clase (provisionales, no son balance definitivo):

| Atributo | Guerrero | Mago | Asesino | Arquero |
|---|---:|---:|---:|---:|
| Fuerza | 1.40 | 0.80 | 1.10 | 1.00 |
| Destreza | 1.00 | 0.90 | 1.40 | 1.50 |
| Vitalidad | 1.30 | 0.80 | 0.90 | 1.00 |
| Inteligencia | 0.80 | 1.50 | 0.90 | 0.80 |
| Sabiduría | 0.90 | 1.40 | 0.90 | 1.00 |
| Agilidad | 0.90 | 1.00 | 1.50 | 1.30 |
| Resistencia | 1.40 | 0.80 | 1.00 | 1.00 |
| Carisma | 1.00 | 1.00 | 0.90 | 1.00 |
| Suerte | 1.00 | 1.00 | 1.20 | 1.10 |

Ejemplo de multiplicadores raciales provisionales:

| Atributo | Humano | Elfo | Enano | Orco |
|---|---:|---:|---:|---:|
| Fuerza | 1.00 | 0.90 | 1.20 | 1.30 |
| Destreza | 1.00 | 1.20 | 0.90 | 1.00 |
| Vitalidad | 1.00 | 0.90 | 1.30 | 1.20 |
| Inteligencia | 1.00 | 1.20 | 1.00 | 0.80 |
| Sabiduría | 1.00 | 1.10 | 1.00 | 0.80 |
| Agilidad | 1.00 | 1.20 | 0.80 | 1.00 |
| Resistencia | 1.00 | 0.90 | 1.50 | 1.20 |
| Carisma | 1.00 | 1.00 | 1.00 | 0.90 |
| Suerte | 1.00 | 1.00 | 1.00 | 1.00 |

Por ejemplo, con fuerza base 10, cinco puntos asignados, raza humana (1.00) y clase guerrero (1.40), la fuerza efectiva es 21. Si no se asignan puntos al subir de nivel, la fuerza efectiva permanece igual a la que tenía antes de subir.

La cantidad de puntos por nivel no está cerrada; cinco puntos por nivel es un ejemplo provisional que permitiría tener 25 puntos al nivel 5 si no se han gastado.

### 7.3. Interfaz y validación

Mostrar nivel, XP RPG, puntos disponibles, base, puntos invertidos, multiplicador racial, multiplicador de clase, valor efectivo y atributos secundarios. Botones `+` y `-` para preparar una distribución, vista previa, confirmar y cancelar.

El botón `-` solo puede retirar asignaciones aún no confirmadas. No permite recuperar gratuitamente puntos ya gastados. Para ello existe el consumible de reinicio.

El servidor comprueba identidad del jugador, saldo de puntos, límites, identificadores de atributos, versión de los datos y ausencia de valores negativos. Confirmar toda la distribución de forma atómica; una petición duplicada no puede gastar ni conceder puntos dos veces. Mantener el invariante de que los puntos disponibles más los invertidos equivalen al total legítimamente otorgado, descontando únicamente mecanismos explícitos que se documenten.

## 8. Objeto de reinicio de atributos

Crear un consumible llamado provisionalmente **Pergamino de Renacimiento** (`scroll_of_rebirth`, Scroll of Rebirth). Estilo de pergamino mágico medieval.

- Restablece a cero los puntos de atributos invertidos y devuelve todos ellos a los puntos disponibles, conservando los que ya estaban sin gastar.
- Mantiene raza, clase, atributos base, multiplicadores, nivel, XP, maestrías, profesiones y habilidades desbloqueadas. No es un objeto para cambiar raza ni clase.
- Si una habilidad depende de un atributo mínimo, documentar cómo se mantiene desbloqueada pero se desactiva su uso mientras no cumpla el requisito, si corresponde.
- Abrir confirmación medieval que explique las consecuencias. Consumir una unidad únicamente tras una operación válida y exitosa. Cancelar no consume nada.
- Recalcular atributos secundarios y sincronizar el resultado sin provocar duplicación, curaciones indebidas ni valores imposibles.
- Obtención configurable por comerciantes, gremios, misiones o recompensas especiales; precio inicial ilustrativo: 10 monedas de plata.
- Validar que el objeto existe realmente y sigue disponible al confirmar. Proteger contra confirmaciones repetidas y desconexiones durante la operación.

## 9. Maestrías

Progresión independiente del nivel RPG general mediante el uso real de una habilidad o arma.

Maestrías propuestas: espadas, mandobles, hachas, dagas, arcos, ballestas, lanzas, escudos, combate sin armas, magia de fuego, hielo, naturaleza, curación y magia oscura.

Cada maestría tiene XP, nivel, curva, bonificaciones pasivas, técnicas, habilidades especiales y posibles mejoras de eficiencia o reducción de consumo. Utilizar tags o registros de tipos de armas para admitir equipamiento de otros mods y futuras armas propias. No dar XP por golpear al aire, curar sin resultado o repetir acciones inválidas. Aplicar afinidades raciales de XP de maestría según la sección 4.3 a acciones válidas, sin modificar la XP RPG general. Mostrar avances y multiplicadores en una interfaz medieval.

No todas las armas o escuelas propuestas deben implementarse inmediatamente; las que no existan aún deben quedar marcadas como pendientes, no como funcionales.

## 10. Profesiones del jugador

Independientes de las clases, razas y maestrías de combate. El jugador puede practicar varias profesiones; las especializaciones limitadas son una opción configurable futura, no una restricción obligatoria inicial.

Profesiones propuestas: herrería, minería, tala/leñador, agricultura, pesca, cocina, alquimia, carpintería, sastrería, caza, encantamiento, recolección de hierbas, joyería, ganadería y comercio.

Cada profesión tiene XP y nivel propios, recetas, bonificaciones de eficiencia, posibles grados de calidad de productos y servicios especializados. Otorgar progreso por resultados reales y evitar farmear XP colocando y rompiendo el mismo bloque o repitiendo transacciones abusivas. Los productos profesionales pueden venderse a NPC y utilizarse en misiones y cadenas productivas. Aplicar las afinidades de XP por raza de la sección 4.3; para tala y minería, validar origen y resultado de los bloques para impedir XP por colocar y romper repetidamente el mismo bloque.

---

## 11. NPC medievales personalizados

Crear NPC que sustituyan o amplíen a los aldeanos vanilla dentro de aldeas RPG. Evaluar entidades personalizadas frente a extensión de aldeanos vanilla o solución híbrida. Documentar la elección considerando Brain/Goals, navegación, renderizado, POI, persistencia, compatibilidad y rendimiento. Los aldeanos vanilla que permanezcan fuera del sistema RPG no necesitan cambiar su comercio de esmeraldas.

Cada NPC tiene identidad persistente con UUID estable. No regenerar sus datos cada vez que se carga un chunk.

Datos mínimos y de expansión:

- Identidad: UUID, nombre, apellido, sexo, edad, raza, etapa vital y apariencia asignada.
- Vida profesional: profesión, nivel profesional, lugar de trabajo, inventario, capital monetario y necesidades.
- Residencia: aldea de origen, aldea actual, vivienda y cama asignadas, puntos de interés.
- Personalidad: rasgos, preferencias, rutina, estado de actividad y diálogos.
- Familia: estado civil, pareja, padres, hijos, hermanos, abuelos y antepasados.
- Sociedad: amistades, enemistades, relaciones con jugadores, reputación e historial relevante.
- Misiones: ofertas, encargos en curso y referencias a sus estados.

Separar identidad persistente de estado físico de una entidad activa. Los registros históricos y de NPC descargados pueden existir sin entidad cargada. Evitar duplicar una entidad si ya existe un NPC con ese UUID.

## 12. Skins por URL: configuración obligatoria

Generar automáticamente `config/medieval_rpg/villager_skins.json` si no existe. Debe contener exactamente cuatro categorías principales. Cada categoría es un array de cadenas URL, sin necesidad de introducir IDs, nombres, rutas locales ni objetos adicionales para registrar una skin.

```json
{
  "male": [],
  "female": [],
  "boy": [],
  "girl": []
}
```

- `male`: hombres adultos.
- `female`: mujeres adultas.
- `boy`: niños.
- `girl`: niñas.

Ejemplo ilustrativo (las URLs son ficticias y deben reemplazarse por enlaces reales):

```json
{
  "male": ["https://i.imgur.com/ejemplo1.png", "https://i.imgur.com/ejemplo2.png"],
  "female": ["https://i.imgur.com/ejemplo3.png"],
  "boy": ["https://i.imgur.com/ejemplo4.png"],
  "girl": ["https://i.imgur.com/ejemplo5.png"]
}
```

### 12.1. Descarga, selección y renderizado

- Aceptar URL directa de cualquier proveedor permitido (Imgur u otros), no páginas HTML de visualización ni depender de una API de Imgur. No exigir una extensión `.png` si el contenido descargado es una skin PNG válida.
- Admitir PNG de Minecraft 64×64 y formato antiguo 64×32 cuando pueda convertirse de forma correcta. Una foto cualquiera no es automáticamente una skin válida: debe respetar el mapeado UV de Minecraft.
- Seleccionar aleatoriamente según categoría, guardar la URL o referencia estable junto al NPC y conservar la apariencia al recargar. Al crecer, elegir una apariencia adulta compatible sin cambiar arbitrariamente su identidad.
- Manejar categorías vacías y URLs rotas con skins locales predeterminadas incluidas en el mod.
- Descargar y decodificar en tareas asíncronas con concurrencia limitada. Registrar/actualizar texturas en el hilo de renderizado apropiado. Nunca bloquear el hilo principal de cliente o servidor.
- Caché local por URL/referencia estable, con deduplicación, límites de tamaño, política de actualización y enfriamiento de reintentos fallidos. Liberar texturas y memoria cuando corresponda.
- Permitir modelos humanoides base; documentar la selección de brazos estándar/delgados cuando se implemente. Mantener una interfaz de apariencia extensible para modelos 3D raciales futuros.
- Configuraciones adicionales de apariencias por raza pueden vivir en archivos separados; no alterar las cuatro claves principales ni complicar la edición del JSON de skins.
- El servidor determina las referencias autorizadas. Los clientes no pueden indicar al servidor que descargue una URL arbitraria. El cliente representa la apariencia recibida y puede deshabilitar imágenes remotas.
- Comando administrativo para recargar el JSON. Los cambios afectan nuevas selecciones; definir cómo manejar referencias eliminadas sin cambiar toda la población de forma inesperada.

### 12.2. Seguridad de recursos externos

Restringir descargas a HTTP(S), preferiblemente HTTPS; permitir HTTP solo si está configurado y justificado. Bloquear direcciones privadas, loopback, link-local, reservadas, metadatos de infraestructura y esquemas locales. Validar DNS y destino efectivo de conexiones y cada redirección para evitar SSRF/rebinding; limitar puertos, redirecciones, tamaño de archivo, dimensiones, tiempo de espera y número de descargas. No confiar únicamente en el Content-Type o la extensión; comprobar formato real y límites antes de decodificar. No ejecutar contenido remoto ni incluir credenciales en las peticiones.

Ofrecer desactivación de descargas externas en cliente y una opción administrativa de dominios permitidos. Informar que las descargas directas pueden revelar la IP del cliente al proveedor de imágenes. Utilizar siempre una alternativa local segura. No asumir que un alojamiento mantendrá permanentemente la misma imagen o enlace.

## 13. Personalidad y diálogos

Rasgos iniciales: amable, tímido, agresivo, valiente, cobarde, avaricioso, generoso, trabajador, perezoso, sociable, solitario, arrogante, honesto, desconfiado, curioso, alegre y gruñón.

Cada NPC puede tener varios rasgos compatibles. Deben influir realmente en comportamiento, horarios, decisiones, precios, relaciones, recompensas y diálogos. Ejemplos: trabajador dedica más tiempo al empleo; sociable visita la plaza; cobarde huye antes; guardia valiente defiende; avaricioso ofrece peores precios; generoso puede ofrecer mejores recompensas dentro de su presupuesto.

Los diálogos se eligen según personalidad, raza/cultura cuando sea pertinente, profesión, edad, relación, horario, necesidades y acontecimientos. Implementar inicialmente plantillas JSON con variables contextuales y localización. No se necesita un servicio externo de IA para generar diálogos.

## 14. Familia, genealogía y etapas de vida

Crear familias persistentes coherentes desde la generación inicial de una aldea: parejas, padres, madres, hijos, hijas, hermanos, abuelos, apellidos y antepasados. Permitir formación de parejas, matrimonios, nacimientos, crecimiento, envejecimiento y fallecimientos mediante reglas configurables.

Los niños deben comportarse de manera distinta: jugar, visitar a sus padres, asistir a la escuela, ayudar en tareas apropiadas y dormir antes. No deben ocupar profesiones adultas ni participar en trabajos peligrosos. Al llegar a la adultez podrán adquirir profesión y vivienda según disponibilidad.

Los antepasados fallecidos pueden existir únicamente como registros históricos, no como entidades. Conservar genealogía y vínculos al morir o descargar chunks. La población inicial no necesita simular siglos completos: generar antecedentes coherentes. Evitar ciclos en relaciones de parentesco, duplicaciones de familiares y crecimiento ilimitado mediante límites poblacionales, disponibilidad de vivienda, alimentos y tasas configurables. La esperanza de vida puede variar por raza.

Crear una interfaz medieval de árbol genealógico con datos relevantes y paginación o límites de profundidad.

## 15. Relaciones sociales y reputación

Relaciones entre NPC y entre NPC/jugador mediante valores persistentes, por ejemplo de -100 a 100. Estados propuestos: enemigo, hostil, desagrado, desconocido, neutral, conocido, amigo y mejor amigo. Almacenar solo conexiones relevantes (grafo disperso), no una matriz de todos los NPC del mundo.

Modificar relaciones por conversaciones, regalos, ayuda, misiones, trabajo conjunto, conflictos, robos, agresiones y acontecimientos. Un NPC puede recordar hechos relevantes y reaccionar si un jugador ayuda o perjudica a un familiar. Diferenciar reputación de aldea, reputación de gremio y relación personal.

Aplicar límites, caducidad o compactación del historial cuando corresponda. Evitar propagación ilimitada de cambios de relación y efectos excesivos por repetir interacciones triviales.

## 16. Rutinas e inteligencia artificial

Actividades: despertar, comer, trabajar, comprar, descansar, visitar familiares, hablar con amigos, pasear, ir a la taberna, participar en eventos, defender, refugiarse y dormir.

Ejemplo de horario orientativo (hora del día de Minecraft):

| Hora | Actividad |
|---|---|
| 06:00 | Despertar |
| 07:00 | Desayunar |
| 08:00 | Ir al trabajo |
| 12:00 | Descansar |
| 13:00 | Continuar trabajando |
| 18:00 | Actividades sociales |
| 21:00 | Regresar a casa |
| 22:00 | Dormir |

No todos siguen exactamente el mismo horario. Variar según profesión, personalidad, edad, clima, relaciones, emergencias y eventos; días de la semana si se incorporan. Usar máquina de estados, planificador, Brain/Goals u otro mecanismo apropiado y documentado.

Las amenazas tienen prioridad sobre el trabajo o descanso. Asignar destinos reales (cama, taller, plaza, taberna, escuela) y rutas seguras. No recalcular navegación cada tick; distribuir cálculos y recuperar NPC atascados sin teletransportes visibles injustificados ni búsquedas infinitas. Si falta un POI, elegir alternativa coherente. No mantener chunks cargados artificialmente solo para ejecutar rutinas.

## 17. Profesiones funcionales de los NPC

Los NPC adultos trabajan de verdad. Cada profesión debe tener un lugar de trabajo reconocible, inventario, entradas/salidas de recursos, rutinas y comercio/servicio asociado. Definir comportamiento inicial mínimo y extensiones futuras por profesión. No declarar una profesión terminada si solo posee un nombre o una animación.

| Profesión | Actividad real | Edificio/estación |
|---|---|---|
| Herrero | Fabricar y reparar armas, armaduras y herramientas | Herrería |
| Guardia | Patrullar, vigilar y defender | Cuartel |
| Granjero | Sembrar, cosechar y almacenar cultivos | Granja |
| Pescador | Pescar y almacenar pescado | Muelle |
| Minero | Extraer recursos en zonas autorizadas | Mina |
| Leñador | Talar y replantar árboles | Aserradero / bosque gestionado |
| Carpintero | Procesar madera y fabricar objetos | Carpintería |
| Panadero | Transformar ingredientes en pan | Panadería |
| Cocinero | Preparar y distribuir comidas | Cocina |
| Alquimista | Preparar pociones con ingredientes | Laboratorio |
| Sacerdote | Curación y apoyo | Templo |
| Médico | Atender heridos | Enfermería |
| Mercader | Comprar, vender y distribuir mercancías | Mercado |
| Tabernero | Servir comidas y recibir visitantes | Taberna |
| Maestro | Enseñar y cuidar niños | Escuela |
| Cazador | Cazar en zonas permitidas | Refugio de cazadores |
| Ganadero | Alimentar y cuidar animales | Establo |
| Bibliotecario | Gestionar libros y conocimiento | Biblioteca |
| Sastre | Elaborar prendas y bolsas | Sastrería |
| Constructor | Reparar estructuras autorizadas | Taller |
| Mensajero/transportista | Llevar mensajes y recursos | Oficina / almacén |
| Maestro de gremio | Administrar contratos y servicios | Gremio |
| Alcalde | Administrar la comunidad | Ayuntamiento |

El herrero, por ejemplo, consume hierro y combustible y obtiene una herramienta; no crea productos infinitos sin insumos. El granjero siembra y recoge en parcelas asignadas. Los transportistas mueven recursos entre inventarios. El guardia patrulla y el médico presta atención funcional.

Registrar áreas de trabajo, permisos y propiedad. No permitir que mineros, leñadores, constructores u otros NPC destruyan, modifiquen, saqueen o utilicen construcciones de jugadores sin autorización. Respetar protección de terrenos y reglas pertinentes. Definir procesos de producción, tiempos, inventarios, capacidad de almacén y recuperación ante estaciones destruidas o inaccesibles.

---
## 18. Monedas medievales

**OBLIGATORIO:** el comercio de los aldeanos RPG utiliza cobre, plata y oro. Crear tres objetos propios, con texturas pixel art medievales, independientes de los lingotes y minerales vanilla:

| Objeto | ID propuesto | Valor inicial propuesto en cobres |
|---|---|---:|
| Moneda de cobre | `copper_coin` | 1 |
| Moneda de plata | `silver_coin` | 100 |
| Moneda de oro | `gold_coin` | 10000 |

Equivalencia inicial: 100 cobres = 1 plata; 100 platas = 1 oro. Los valores son configurables. Evitar cambios de equivalencia en mundos existentes sin una migración clara, especialmente si existen monedas físicas y saldos almacenados.

### 18.1. Obtención y gasto

Obtener monedas por misiones personales, contratos de gremio, venta de materiales, productos profesionales, actividades remuneradas, tesoros, exploración y eventos. No permitir fabricarlas directamente a partir de lingotes vanilla para evitar que granjas de minerales generen dinero ilimitado.

Gastar monedas en objetos, materias primas, comida, armas, armaduras, reparaciones, alojamiento, servicios, formación, gremios, bolsa y pergaminos de reinicio. Los precios deberán ser configurables.

### 18.2. Representación y transacciones

Internamente, representar el valor monetario mediante enteros de capacidad suficiente (por ejemplo `long` en unidades de cobre) con límites y operaciones verificadas. No utilizar `float` o `double` para saldos. Mostrar descomposición en oro, plata y cobre; la bolsa puede guardar un valor total normalizado, sin conservar necesariamente cada denominación original.

Aceptar pagos mediante combinación de denominaciones, saldo de la bolsa equipada y monedas físicas accesibles del jugador, evitando contar dos veces la misma moneda. Entregar cambio automáticamente, sin exigir conversiones manuales. Si no hay bolsa equipada, las monedas son objetos físicos normales. Comprobar que el jugador tiene espacio para productos y cambio antes de confirmar; si no puede completarse, rechazar sin pérdida de recursos ni dinero.

Validar las operaciones en el servidor de forma atómica: jugador, NPC, distancia, permisos, precio vigente, cantidad, existencias, capacidad, capital, fondos, cambio y estado del inventario. No aceptar importes arbitrarios del cliente. Evitar saldos negativos, desbordamientos, doble gasto, doble recompensa y duplicación por reintentos o desconexiones. Definir explícitamente el orden de uso de bolsa y monedas físicas (propuesta: bolsa primero).

### 18.3. Precios y recompensas de referencia

| Producto o actividad | Precio/recompensa provisional |
|---|---:|
| Pan | 5 cobres |
| Comida en taberna | 15 cobres |
| Misión sencilla de aldeano | 30 cobres |
| Reparación de herramienta | 50 cobres |
| Bolsa de monedas | 1 plata |
| Espada de hierro | 3 platas |
| Contrato de gremio | 5 platas |
| Pergamino de Renacimiento | 10 platas |
| Armadura especial | 1 oro |
| Contrato de alta dificultad | 3 oros |

Estos valores solo sirven como punto de partida para pruebas y balance. No representan precios definitivos.

## 19. Bolsa de monedas y ranura exclusiva

Crear **Bolsa de monedas** (`coin_pouch`, Coin Pouch), objeto físico no apilable y equipable. Aspecto inicial: bolsa pequeña de cuero o tela, con cordón, en pixel art medieval.

### 19.1. Adquisición

Debe poder comprarse a un sastre, mercader u otro NPC especializado. Garantizar que al menos un NPC de la aldea inicial la ofrece. No exigir una moneda que el jugador no pueda conseguir inicialmente. Propuesta: precio de una plata; no se entrega automáticamente con el personaje.

### 19.2. Ranura de equipamiento

Crear una ranura adicional visible en el inventario del jugador, similar a una ranura de armadura:

- Exclusiva para objetos de tipo bolsa de monedas. No ocupa las 4 ranuras de armadura, mano secundaria, hotbar ni inventario principal.
- Permite equipar, desequipar, arrastrar y transferir la bolsa mediante reglas seguras de menú, incluyendo shift-click cuando corresponda.
- El inventario principal sigue funcionando con normalidad. La ranura debe aparecer en el inventario de jugador, no únicamente en un menú independiente.
- Mostrar icono de ranura vacía y saldo de la bolsa equipada mediante tooltip, panel de inventario o interfaz específica; HUD opcional.
- Diseñar el almacenamiento de la ranura, el menú/slot y la sincronización del objeto como un único sistema consistente. No agregar una ranura visual sin persistencia real.
- Sin dependencia obligatoria de Curios, Accessories u otros mods. Preparar integraciones opcionales si son útiles. Evaluar cuidadosamente los puntos de extensión de NeoForge 1.21.1 y, si no existe alternativa compatible, justificar cualquier modificación de pantalla/menú necesaria. Evitar conflictos con inventarios de otros mods.

### 19.3. Funciones

Cuando la bolsa esté equipada:

- Recoger monedas directamente en ella (automático configurable).
- Depositar recompensas monetarias de misiones y ventas directamente.
- Pagar compras y servicios directamente desde el saldo.
- Guardar el cambio automáticamente.
- Depositar monedas manualmente desde el inventario.
- Retirar cantidades elegidas como monedas físicas (respetar espacio disponible y capacidad de stacks).
- Mostrar saldo en las tres denominaciones.

Solo acepta monedas; no actúa como mochila genérica. Sin bolsa equipada, las monedas físicas ocupan espacio normal de inventario. Una bolsa desequipada conserva su contenido, pero no se usa automáticamente para pagos. No acceder automáticamente a bolsas guardadas dentro de contenedores o mochilas de otros mods.

Si la bolsa está llena, no eliminar monedas: dejar sobrante en el inventario si hay espacio, rechazar la parte de la transacción que no puede completarse o utilizar un mecanismo seguro de entrega pendiente documentado. Para la primera versión se propone una capacidad alta configurable con un límite técnico seguro.

### 19.4. Persistencia y seguridad

El saldo pertenece a **la bolsa individual**, no a una cuenta del jugador. Guardarlo en un Data Component persistente del ItemStack compatible con 1.21.1. Guardar el objeto equipado en datos persistentes del jugador, sin crear una segunda copia del saldo como otra fuente de verdad. El servidor sincroniza la ranura y el contenido necesario para la interfaz.

Al transferir la bolsa a otro jugador, dejarla caer o guardarla en un cofre, debe conservar todo su dinero. Al morir, definir un comportamiento configurable que respete `keepInventory`; si corresponde soltar la bolsa, hacerlo una única vez con su saldo intacto y limpiar la ranura original. Verificar respawn, clonación de jugador y cambios de dimensión.

Validar depósitos, retiradas, cambios de ranura, clicks simultáneos y transacciones comerciales. Evitar duplicación mediante muerte, desconexión, transferencia, recarga, intercambio rápido de bolsas o solicitudes de red repetidas. Una retirada debe crear exactamente el valor que descuenta; un depósito debe consumir exactamente el valor que añade.

**FUTURO:** bolsas básica (tela), reforzada (cuero) y real (decorada), con distintas capacidades o apariencia. No implementar varias versiones antes de que la bolsa básica funcione correctamente.

## 20. Comercio por profesión

**OBLIGATORIO:** todos los aldeanos adultos con profesiones deben ofrecer comercio o servicios acordes con su actividad, además de existir NPC cuya profesión sea comerciar. Un guardia puede ofrecer protección o servicios relacionados con seguridad, un maestro formación, un médico curación; no todos necesitan una tienda de objetos genérica.

Cada NPC comercial debe tener catálogo de compra, catálogo de venta, inventario comercial real, capital monetario, servicios, precios base y modificadores, horario, nivel profesional y políticas de reposición.

Ejemplos:

| NPC | Compra | Vende / presta servicios |
|---|---|---|
| Herrero | Mineral, hierro, materiales | Armas, armaduras, herramientas, reparación |
| Granjero | Semillas, herramientas | Cultivos, productos agrícolas |
| Alquimista | Hierbas e ingredientes | Pociones, elixires |
| Sastre | Lana, cuero, hilo | Ropa, bolsas de monedas; mochilas como ampliación |
| Mercader | Bienes de distintos oficios | Mercancías variadas y distribución |
| Tabernero | Ingredientes | Comida, bebidas, alojamiento |
| Médico | Ingredientes medicinales | Atención y curación |
| Maestro | Materiales educativos | Formación cuando corresponda |

La interfaz de comercio tendrá estética medieval y pestañas de comprar, vender y servicios. Mostrar precio total, saldo, cantidades, existencias, relación/reputación relevante y razones de restricciones. El jugador podrá elegir cantidades y confirmar.

Los precios pueden depender de oferta/demanda, escasez, personalidad, carisma, reputación, relación personal, profesión/maestría y sucesos de la aldea. Limitar descuentos y márgenes para impedir ciclos de comprar y revender con beneficio infinito sin valor añadido. Los NPC no tienen existencias ni capital ilimitado: reponen mediante producción y adquisición, con mecanismos controlados para evitar parálisis total de la economía.

## 21. Economía de aldeas

La economía conecta todas las profesiones mediante inventarios, almacenes y transferencias reales de recursos. Ejemplo: minero extrae hierro, transportista lo lleva al herrero, herrero fabrica herramientas y comerciante las distribuye. La panadería compra trigo del granjero; los aldeanos consumen alimento y pagan por servicios. El dinero circula entre NPC y jugadores.

Cada aldea puede tener:

- Almacén comunitario, almacenes de talleres e inventarios de residentes.
- Necesidades de alimentos, herramientas, materiales y servicios.
- Producción, consumo, transporte, oferta, demanda y reservas.
- Tesorería comunitaria y de gremios, capital individual y registro básico de transacciones relevantes.
- Presupuestos para encargos y recompensas; reservar fondos cuando se ofrece una misión y liberarlos si expira o falla según sus reglas.
- Fuentes y sumideros de dinero explícitos y configurables, evitando emisión incontrolada y estancamiento por falta de liquidez.
- Comercio entre aldeas y caravanas en fases futuras.

Los productos no deben aparecer infinitamente sin entradas. La simulación simplificada puede representar producción de manera abstracta, pero debe respetar los mismos balances y reconciliarse al cargar la aldea, sin producir dos veces un mismo resultado. El sistema debe funcionar de manera incremental: empezar por una cadena productiva demostrable, luego expandir a otras profesiones.

Las necesidades generan encargos. Por ejemplo, si la herrería se queda sin hierro, solicita suministro a otro NPC o genera una misión elegible. Si el jugador compra una espada, el herrero recibe dinero para comprar hierro y alimento. Evitar que un déficit imposible bloquee eternamente la economía; permitir reservas iniciales y mecanismos de reposición controlados.

---

## 22. Misiones personales de aldeanos

Implementar un motor de misiones configurable y reutilizable para encargos personales y contratos. No limitarse a diálogos estáticos: relacionar los objetivos con las necesidades, trabajo, situación familiar y personalidad del NPC.

### 22.1. Generación y caducidad obligatorias

- Cada **15 minutos de tiempo de servidor activo**, seleccionar aleatoriamente un aldeano elegible y generar una misión disponible. Interpretación inicial: una selección por cada aldea RPG activa, no por cada NPC individual. Hacer configurable el alcance (por aldea o global).
- La oferta permanece disponible durante **30 minutos**. Si nadie la acepta, expira y desaparece de NPC, diario de ofertas y minimapa.
- Estos 30 minutos son el plazo de aceptación. Una misión aceptada puede tener otro plazo de finalización o ninguno, según su definición.
- Los tiempos por defecto son minutos reales de simulación activa, no horas del día de Minecraft. Dormir o usar `/time set` no debe alterar el temporizador. Guardar un reloj o contador monotónico persistente de servidor, no depender de hora del día. Documentar comportamiento con lag, pausa en singleplayer y servidor apagado. Propuesta inicial: no avanzar mientras el servidor esté apagado o pausado.
- No reiniciar el reloj al descargar/cargar chunks, cambiar de dimensión o reconectar. La generación no debe acumular ofertas en ráfaga tras una inactividad prolongada.
- Seleccionar aleatoriamente entre candidatos válidos, considerando necesidades, recursos, presupuesto, disponibilidad y límites. Evitar repetir siempre al mismo NPC y generar objetivos imposibles.
- Si no hay candidatos válidos, omitir esa ronda y registrar el motivo para depuración; no inventar una misión inválida. Limitar simultáneas y hacer configurables intervalos y caducidad.
- Propuesta multijugador: una misión personal solo puede ser aceptada por un jugador; reservarla de manera atómica. Los demás ven el cambio inmediatamente.

### 22.2. Tipos de misiones

Recolección de materiales, entrega de objetos, eliminación de monstruos, caza, agricultura, fabricación, protección de aldeanos, búsqueda de personas, exploración, transporte de mercancías, investigación, reparación, ayuda familiar y recuperación de objetos perdidos.

Cada definición debe admitir objetivos parametrizables y condiciones. Para objetivos complejos, registrar implementaciones Java en lugar de escribir scripts arbitrarios. Comprobar que el contenido requerido existe y es alcanzable.

### 22.3. Datos y ciclo de vida

Identificador único de instancia, ID de definición, NPC solicitante, aldea/gremio, título, descripción, objetivos, progreso, requisitos, dificultad, recompensas (monedas, XP RPG, objetos, reputación cuando corresponda), tiempo de creación, caducidad de oferta, plazo de finalización opcional, jugador asignado y estado.

Estados: `AVAILABLE`, `ACCEPTED`, `IN_PROGRESS`, `READY_TO_TURN_IN`, `COMPLETED`, `FAILED`, `EXPIRED` (cancelación administrativa opcional). Definir transiciones válidas y cuál es la autoridad del estado. Una misión completada o expirada nunca vuelve a disponible con la misma instancia.

La aceptación, seguimiento y entrega se validan en servidor. Los objetivos de combate y recolección deben proceder de eventos válidos. Una entrega debe consumir los objetos requeridos exactamente una vez. No conceder recompensas duplicadas. Si el NPC fallece, desaparece o el objetivo resulta imposible, establecer reglas coherentes de fallo, sustitución o entrega alternativa.

Crear diario de misiones, seguimiento de objetivos y notificaciones de aceptación, progreso, expiración, finalización y fallo. Las recompensas monetarias entran en la bolsa equipada, o se entregan como monedas físicas de forma segura si no hay bolsa.

## 23. Indicadores de misiones y minimapas

### 23.1. Indicadores sobre NPC

Simbología inicial:

| Símbolo | Estado |
|---|---|
| `!` dorado | Misión disponible |
| `?` gris | Misión en progreso |
| `?` dorado | Lista para entregar |
| `!` azul | Misión especial o de gremio |

Renderizar sobre la cabeza del NPC, con distancia máxima configurable, buena legibilidad y actualización al cambiar el estado. Los indicadores de progreso personal solo se muestran a jugadores autorizados. Añadir alternativas accesibles que no dependan exclusivamente del color.

### 23.2. Integración opcional con mapas

Objetivo: si el jugador tiene un mod de minimapa compatible, mostrar marcadores de NPC con misiones y puntos de interés relevantes de las aldeas. Integraciones propuestas: JourneyMap, Xaero's Minimap y Xaero's World Map cuando sea posible.

Crear una interfaz interna de proveedores de mapas; implementar adaptadores separados que solo se carguen cuando el mod y la API compatibles estén presentes. El mod principal debe funcionar sin minimapas y sin clases externas en el servidor dedicado.

Actualizar marcadores al aparecer, moverse el NPC, aceptarse, expirar o completarse la misión, descargar la entidad, desconectar o cambiar de dimensión. Limpiar marcadores obsoletos. Limitar frecuencia de actualización de NPC en movimiento y enviar al cliente únicamente los datos necesarios/permitidos. No revelar misiones privadas a otros jugadores ni usar carga forzada de chunks.

Verificar la API y versión concreta. Si un minimapa no permite iconos dinámicos personalizados, estudiar waypoints temporales u otra alternativa documentada y autorizada. No afirmar compatibilidad universal ni alterar internamente un mod externo mediante APIs inexistentes. Si no es posible la integración, los indicadores propios y diario deben seguir funcionando.

## 24. Gremios y contratos importantes

Las aldeas grandes tendrán gremios físicos, no solo menús. Propuestas: Gremio de Aventureros, Mercaderes, Herreros, Magos, Cazadores, Exploradores y Artesanos.

Cada gremio tiene ID, edificio, maestro, miembros, reputación, tesorería/presupuesto, rangos, requisitos, servicios, recompensas y contratos especializados. Propuesta de rangos: E, D, C, B, A, S y SS. La reputación aumenta por contratos y ayuda; las misiones difíciles pueden requerir rango, nivel u otras condiciones transparentes.

La pertenencia a gremios no debe restringir arbitrariamente la distribución de atributos. Preparar posibilidad de pertenecer a varios si las reglas de diseño lo permiten.

### 24.1. Tablero de misiones

Crear bloque `quest_board` con modelo de madera, pergaminos y anuncios medievales, interactuable y vinculado a una aldea y a los gremios que publican en él. Los gremios, no un generador desconectado, son responsables de publicar sus contratos importantes.

Contratos: eliminar grupos de monstruos, derrotar jefes, explorar mazmorras, escoltar comerciantes, investigar desapariciones, defender aldeas, recuperar artefactos y conseguir grandes cantidades de recursos. Inicialmente se podrán limitar a objetivos que existan realmente en el mundo.

La GUI muestra contratos, títulos, dificultad, gremio, objetivos, recompensas, requisitos, plazos, disponibilidad, filtros y botón de aceptación. Definir renovación y vencimiento independientes de las ofertas personales de 15/30 minutos. Reutilizar el motor de misiones con reglas de contratos.

**FUTURO:** contratos cooperativos o compartidos, escalado por participantes y reparto de recompensas sin duplicación. No bloquear contratos individuales funcionales por esta ampliación.

---

## 25. Aldeas medievales: generación y diseño

Las aldeas RPG deben ser mucho más grandes y mejor diseñadas que las vanilla. Priorizar asentamientos que parezcan comunidades planificadas, con arquitectura medieval de calidad y edificios funcionales. Integrar o sustituir progresivamente la generación vanilla según una decisión técnica documentada; no alterar o destruir aldeas existentes sin una política explícita de migración.

Características: calles conectadas, plaza central, viviendas detalladas, barrios residenciales y profesionales, mercado, granjas, establos, gremios, tabernas, puentes, fuentes, jardines, iluminación, murallas y torres según el asentamiento.

Tamaños propuestos, sujetos a pruebas de rendimiento:

| Asentamiento | Edificios aproximados | Población aproximada |
|---|---:|---:|
| Aldea pequeña | 15–25 | 20–35 |
| Aldea mediana | 25–45 | 35–60 |
| Aldea grande | 45–80 | 60–120 |
| Ciudad | 80–150 | 120–250 |

Estos valores son metas de diseño y configurables, no garantías de rendimiento ya comprobadas. El asentamiento inicial debe ser grande; un grupo de unas pocas casas de prueba no satisface el requisito final.

### 25.1. Generación técnica

Evaluar estructuras NBT, template pools, jigsaw structures, structure sets, procesadores y mecanismos de worldgen pertinentes a Minecraft 1.21.1. Separar los planos y construcciones del código Java, para que el usuario y colaboradores puedan diseñar o sustituir edificios.

- Adaptar al terreno, bioma y cultura; evitar casas flotantes, enterradas, solapadas, entradas bloqueadas, caminos desconectados y puntos de aparición peligrosos.
- Validar la conectividad de calles y acceso a edificios, especialmente los esenciales de la aldea inicial. Dimensionar entradas, pasillos, techos, camas y puestos de trabajo según las razas residentes y visitantes previstos; los servicios esenciales de la aldea inicial deben ser accesibles a todas las razas jugables. Permitir túneles enanos de 1 × 1 como rutas especiales, no como único acceso a servicios comunes.
- Etiquetar edificios, camas, estaciones de trabajo, almacenes, zonas de cultivo, rutas de patrulla y POI mediante metadatos o marcadores de estructura.
- Crear registros persistentes de aldeas y edificios con ID estable, posición, dimensión, límites, cultura y capacidad.
- Generar población y asignar viviendas/profesiones una sola vez por asentamiento, sin duplicar NPC cuando se vuelven a cargar chunks.
- Evitar depender de que todas las piezas aleatorias estén presentes: edificios imprescindibles deben verificarse y tener mecanismos alternativos.
- Usar recursos provisionales únicamente durante desarrollo; identificar cuáles faltan. La versión final debe incluir construcciones medievales de calidad, no cubos de prueba.
- Respetar construcciones existentes y modificaciones del jugador. No regenerar una aldea encima de ellas al reconectar.

### 25.2. Aparición inicial obligatoria

**Todo jugador nuevo debe aparecer en una aldea RPG GRANDE**, incluido en multijugador. No confundir este requisito con reaparición tras morir.

Flujo propuesto:

1. Al inicializar un mundo, elegir o localizar una ubicación válida para un asentamiento grande mediante una búsqueda acotada.
2. Generar o localizar la aldea inicial y guardar su identificador de forma persistente.
3. Verificar que sus edificios esenciales, acceso y población inicial sean válidos; preparar solo los chunks necesarios.
4. Definir un punto seguro dentro de la aldea, preferentemente en la plaza central, libre de peligros y obstrucciones.
5. Situar allí al jugador antes de permitir que comience su aventura. En servidor, los nuevos jugadores comparten la aldea inicial designada (propuesta inicial).
6. Abrir creación del personaje si todavía no existe.

Edificios mínimos del asentamiento inicial: ayuntamiento, plaza, mercado, herrería, taberna, cuartel, granjas, Gremio de Aventureros, tablero de misiones, viviendas, almacén comunitario y un punto de venta de bolsas de monedas (puede estar integrado en el mercado o sastrería).

Si la búsqueda normal no encuentra un lugar válido, implementar un asentamiento alternativo de tamaño y calidad requeridos, con preparación segura del terreno y generación acotada. No resolver el requisito dejando al jugador en el spawn vanilla, ni con una aldea diminuta. Si una condición excepcional impide completar la generación, registrar un error explícito y evitar declarar cumplida la garantía. Probar numerosas semillas, terrenos difíciles y combinaciones de worldgen compatibles.

Evitar bucles infinitos, generación masiva de chunks y bloqueo prolongado del servidor. Puede existir una etapa controlada de preparación inicial, con información para el jugador cuando corresponda. No modificar la reaparición normal mediante camas, anclas u otros sistemas compatibles después del primer ingreso. En mundos existentes, aplicar una política de migración no destructiva.

## 26. Razas y culturas de aldeas

Propuestas de asentamientos: humanos con arquitectura medieval tradicional, elfos en bosques, enanos en montañas, orcos en terrenos agrestes, ciudades multiculturales. Otras razas podrán incorporarse mediante datos y recursos nuevos.

Cada cultura define estilo arquitectónico, distribución racial, nombres, apellidos, costumbres, profesiones predominantes, gremios, recursos, diálogos, biomas compatibles y relaciones con otras culturas. La composición puede ser mixta; no imponer personalidad u oficio por raza.

En las primeras versiones compartir estructuras cuando sean físicamente accesibles y modelo humanoide con diferentes skins y dimensiones raciales reales; en fases posteriores incorporar modelos raciales del usuario y construcciones particulares. Mantener separadas definiciones culturales, lógica de entidades y recursos gráficos.

## 27. Guardias y seguridad

Los guardias son NPC profesionales funcionales con estadísticas, nivel, equipo, horarios y rutas asignadas. Patrullan calles, vigilan entradas, investigan amenazas, protegen civiles y edificios, combaten monstruos hostiles, solicitan ayuda y descansan/cambian turno en cuartel. Los civiles se refugian ante peligro.

Implementar un sistema configurable de delitos y reputación para agresiones y robos. No atacar indiscriminadamente a jugadores, no duplicar sanciones y no interferir innecesariamente con otros mods. Diferenciar defensa ante amenaza inmediata de consecuencias sociales posteriores. Limitar radio de persecución y recuperar rutinas al desaparecer el peligro.

---

## 28. Interfaces medievales y HUD

**OBLIGATORIO:** todos los menús personalizados deben tener una identidad visual medieval consistente. Referencias estéticas: pergaminos, madera, metal, bordes dorados, sellos de cera, iconos de fantasía, pixel art de Minecraft, tonos beige/marrón/dorado/gris, tipografía legible y animaciones discretas. Inspiración general en interfaces de RPG clásicos, sin copiar recursos protegidos.

Centralizar componentes, texturas, iconos, fuentes, colores, tamaños, botones, tooltips y estados de selección. No usar pantallas vanilla sin tematizar cuando se trate directamente de un sistema RPG. La UI debe ser funcional antes de perfeccionar recursos gráficos y los placeholders deben estar identificados.

Pantallas necesarias:

- Creación de personaje, selección de raza y clase.
- Perfil del personaje, atributos, distribución de puntos y confirmación de reinicio.
- Árbol de habilidades, maestrías, profesiones y libro de conocimientos.
- Diario de misiones, seguimiento de objetivos, tablero de contratos y gremios.
- Diálogo y perfil del NPC, árbol genealógico y relaciones sociales.
- Comercio, servicios y reputación.
- Inventario con ranura exclusiva de bolsa, saldo monetario, depósitos y retiradas.

Concepto del menú de atributos: pergamino oscuro con título, raza, clase, nivel, puntos disponibles y filas de atributos con afinidad, valor actual y botones `+/-`; previsualizar cambios y confirmar. Concepto de bolsa: ranura adicional junto a la representación del jugador y la armadura, con panel de saldo en oro, plata y cobre; no consumir las ranuras normales.

Adaptar a escalas de GUI, resoluciones, idiomas y longitud de textos; desplazamiento y paginación si corresponde. Incluir navegación clara, tooltips, estados deshabilitados, mensajes de errores, alternativas a indicadores por color y buena legibilidad. Evitar que un cliente pueda modificar directamente los datos a través de una pantalla.

HUD configurable: nivel y XP RPG (distintos de la barra vanilla), vida, maná, estamina, misión seleccionada, objetivos, habilidades disponibles, efectos y saldo monetario opcional. Permitir mover, ocultar y configurar componentes. No ocultar o interferir con el HUD vanilla ni de otros mods salvo opción explícita del jugador.

## 29. Contenido configurable y JSON

Organizar configuraciones administrativas y definiciones de contenido de forma coherente. Usar datapacks para definiciones y recursos que se beneficien del sistema de recarga de Minecraft; usar `config/` para ajustes del usuario/administrador y, obligatoriamente, para el JSON sencillo de skins. La siguiente estructura es orientativa y no obliga a duplicar datos en ambos lugares.

```text
config/
└── medieval_rpg/
    ├── villager_skins.json
    ├── settings.json
    ├── progression.json
    ├── attributes.json
    ├── currency.json
    ├── economy.json
    ├── coin_pouch.json
    ├── quest_timing.json
    ├── performance.json
    ├── races/                  # o datapack
    ├── classes/
    ├── skills/
    ├── masteries/
    ├── professions/
    ├── personalities/
    ├── names/
    ├── dialogues/
    ├── quests/
    ├── guilds/
    ├── cultures/
    ├── economy/
    └── villages/
```

Usar una sola fuente autoritativa por definición o especificar precedencia clara entre valores por defecto, datapacks y ajustes administrativos. Aplicar namespace e IDs únicos, validación de referencias cruzadas, esquemas versionados, valores por defecto seguros y errores descriptivos con archivo/campo. Generar ejemplos y configuraciones predeterminadas sin sobrescribir cambios del usuario.

La recarga debe validar un conjunto completo antes de sustituirlo. Si falla, conservar la última configuración válida e informar. No eliminar silenciosamente clases, razas o profesiones ya utilizadas por entidades/jugadores. Definir migraciones o referencias de sustitución. No añadir metadatos como `schemaVersion` al nivel raíz de `villager_skins.json`, pues debe mantener exactamente cuatro categorías; versionar ese formato por separado si se necesita.

Las definiciones JSON referencian comportamientos registrados en Java; no son un mecanismo para ejecutar código externo. Documentar qué campos requieren reinicio, cuáles permiten recarga y cuáles están sincronizados por servidor.

## 30. Arquitectura del código

Organización de paquetes propuesta (adaptar al namespace Java real del repositorio):

```text
medievalrpg/
├── core/
├── registry/
├── config/
├── api/
├── player/
│   ├── character/
│   ├── race/
│   ├── classes/
│   ├── attributes/
│   ├── leveling/
│   ├── skills/
│   ├── mastery/
│   └── profession/
├── npc/
│   ├── entity/
│   ├── identity/
│   ├── personality/
│   ├── family/
│   ├── relationship/
│   ├── behavior/
│   ├── schedule/
│   ├── profession/
│   ├── inventory/
│   └── skin/
├── quest/
│   ├── generation/
│   ├── objectives/
│   ├── rewards/
│   ├── tracking/
│   └── board/
├── guild/
├── economy/
│   ├── currency/
│   ├── wallet/
│   ├── trade/
│   ├── production/
│   └── transaction/
├── item/
├── inventory/
│   └── equipment/
├── village/
│   ├── generation/
│   ├── population/
│   ├── culture/
│   ├── building/
│   └── simulation/
├── worldgen/
├── data/
├── networking/
├── integration/
│   ├── journeymap/
│   └── xaero/
├── command/
└── client/
    ├── gui/
    ├── hud/
    ├── model/
    ├── renderer/
    └── texture/
```

Separar dominio, persistencia, lógica de servidor, adaptadores a Minecraft y presentación. Usar servicios e interfaces/eventos para comunicar módulos, no gestores globales que se conocen entre todos. Ejemplos de responsabilidades: servicio de progresión, servicio de asignación de atributos, servicio monetario/transacciones, registro de NPC, servicio de relaciones, gestor de asentamientos, motor de misiones, adaptador de mapas. No imponer estas clases exactas si una organización mejor es justificable.

Separar código y recursos (assets, data, traducciones, texturas, modelos, estructuras NBT y pruebas) siguiendo las convenciones exactas de 1.21.1. Usar registro de entidades, ítems, bloques, menús, componentes de datos y payloads mediante los mecanismos oficiales de la versión.

## 31. Persistencia, sincronización y seguridad

Considerar mecanismos de NeoForge 1.21.1 tras verificar su API:

| Información | Mecanismo orientativo | Fuente autoritativa |
|---|---|---|
| Personaje, clase, raza, nivel, XP, puntos, maestrías y profesiones | Data Attachments persistentes | Datos del jugador en servidor |
| Ranura de bolsa equipada | Datos persistentes de equipamiento del jugador | ItemStack de la ranura en servidor |
| Dinero dentro de bolsa | Data Component del ItemStack | Bolsa individual |
| Estado físico de entidad NPC | NBT/serialización de entidad | Entidad en servidor |
| Identidad, familia y relaciones de NPC | SavedData o almacenamiento particionado apropiado | Registro persistente NPC |
| Aldeas, gremios, economía, misiones y reloj | SavedData o almacenamiento particionado apropiado | Servicios/registro del mundo |
| Definiciones de contenido | JSON/datapacks validados | Configuración del servidor |
| UI, HUD y visualización de marcadores | CustomPacketPayload u API correspondiente | Réplica cliente no autoritativa |

UUID para jugadores, NPC, familias, aldeas y misiones. Guardar posiciones con dimensión. Definir datos que se conservan al morir/clonar jugador, cambiar dimensión, descargar chunks, desconectar, cerrar/reiniciar servidor y actualizar versión del mod. No duplicar autoridad entre NBT y registro global.

Versionar esquemas y migraciones; marcar registros modificados para guardado, limitar crecimiento de archivos y recuperar datos con errores sin sobrescribirlos indiscriminadamente. Considerar consistencia al guardar datos repartidos entre jugador, entidad y mundo; diseñar las transacciones críticas para minimizar duplicación/pérdida ante fallos y documentar lo que realmente se garantiza, especialmente frente a un cierre abrupto.

Sincronizar solo información necesaria al jugador correspondiente. Diferenciar snapshots iniciales y cambios incrementales, validar payloads (longitud, rangos, IDs, permisos, distancia, frecuencia y contexto), ejecutar cambios en el hilo de servidor correcto. No confiar en valores de XP, dinero, recompensas, costes, estadísticas u objetivos reportados por cliente.

## 32. Rendimiento y simulación

La población de aldeas grandes es uno de los principales desafíos. Diseñar para escalar desde el inicio y medir en lugar de asumir que funcionará con cientos de NPC.

Tres niveles de simulación:

1. **Completa:** NPC cercanos en zonas activas. Navegación, animación, combate, trabajo físico, interacciones y rutinas reales.
2. **Simplificada:** NPC activos pero lejanos. Actualizaciones espaciadas de objetivos, horarios, necesidades y producción, con menos navegación y consultas.
3. **Abstracta:** aldeas descargadas. Registros persistentes y simulación acotada de producción, consumo, envejecimiento y acontecimientos cuando proceda, sin cargar entidades ni chunks artificialmente.

Reconciliar resultados abstractos y físicos una sola vez al volver a cargar, con marcas de tiempo/estado y balances de inventario consistentes. Limitar tiempo máximo de recuperación y trabajo por tick, especialmente al cargar varias aldeas. No simular de forma ilimitada todo el tiempo que estuvo cerrado el servidor; la política debe ser explícita.

Aplicar presupuestos, colas, actualizaciones escalonadas, cachés e índices espaciales. No ejecutar sistemas completos cada tick, ni escanear globalmente entidades, recalcular rutas de todos los NPC a la vez o almacenar todas las relaciones posibles. Limitar población, inventarios, historial, misiones simultáneas, texturas, paquetes de red y costes de worldgen.

Instrumentar tiempo de tick/MSPT, TPS, memoria, número de entidades y chunks, navegación, tareas pendientes, tráfico de red, tiempo de generación y caché. Probar varias aldeas, varios jugadores y períodos largos de funcionamiento. Usar perfiladores pertinentes cuando estén disponibles. Objetivo orientativo: mantener 20 TPS con carga razonable; establecer presupuesto y hardware de referencia en pruebas, no prometer ese rendimiento sin medir.

## 33. Comandos administrativos y de depuración

Usar Brigadier y permisos adecuados. Sintaxis inicial propuesta, adaptar a convenciones del proyecto:

```text
/rpg reload
/rpg debug
/rpg debug performance
/rpg player info
/rpg player setlevel
/rpg player addxp
/rpg player reset
/rpg player attributes
/rpg npc info
/rpg npc spawn
/rpg npc setprofession
/rpg npc setpersonality
/rpg village info
/rpg village locate
/rpg village generate
/rpg quest generate
/rpg quest list
/rpg quest cancel
/rpg skin reload
/rpg guild info
/rpg economy info
/rpg economy balance
/rpg economy give
/rpg economy audit
/rpg pouch info
```

Separar comandos de consulta de comandos destructivos o que conceden recursos. Los jugadores normales no pueden modificar arbitrariamente atributos, niveles, dinero, NPC o misiones. Registrar operaciones administrativas críticas y añadir confirmación cuando corresponda. Los comandos de prueba deben facilitar acelerar intervalos sin cambiar los valores por defecto de producción.

---
## 34. Plan de desarrollo por fases

Implementar en incrementos verificables. No avanzar a funcionalidades complejas sobre una base que no compila. Cada fase debe incluir lógica real, recursos mínimos, persistencia/sincronización que corresponda, pruebas y documentación. El orden puede ajustarse por dependencias, siempre que se conserve la meta y se documente el cambio.

| Fase | Objetivo | Entregable mínimo |
|---:|---|---|
| 1 | Fundamentos | Proyecto oficial NeoForge 1.21.1; registros, configuración, networking, persistencia inicial y comandos; cliente y servidor dedicado arrancan. |
| 2 | Progresión RPG | Nivel 0, XP independiente, curva, puntos manuales, atributos y menú/HUD básico. |
| 3 | Razas y clases | Creación de personaje, multiplicadores por atributo, libertad de asignación, apariencias base, dimensiones/hitboxes raciales, prueba de túnel enano de 1 × 1 y estructura de habilidades. |
| 4 | Reinicio de atributos | Pergamino consumible con confirmación, devolución de puntos y protección contra duplicación. |
| 5 | Monedas y bolsa | Tres monedas, conversiones, transacciones básicas, Data Component, ranura real de equipamiento, depósito/retirada y pruebas de persistencia. |
| 6 | Maestrías y profesiones del jugador | Progresión independiente, eventos válidos, primeras maestrías y oficios funcionales, afinidades raciales de XP (incluida minería y tala), habilidades/recetas iniciales. |
| 7 | NPC y apariencias | Entidad o adaptación elegida, identidad, edad, raza, nombre, rasgos y diálogos; dimensiones raciales y navegación según tamaño; JSON de skins, caché y renderizado seguro. |
| 8 | Generación medieval | Estructuras NBT, calles, POI, viviendas/trabajos, registro y población; aldea inicial grande y segura garantizada, incluyendo punto de venta de bolsa. |
| 9 | Vida de los NPC | Familias, genealogía, relaciones, etapas vitales, rutinas diferenciadas y simulación por niveles. |
| 10 | Profesiones de NPC | Primeras cadenas productivas reales, inventarios, edificios de trabajo, actividades y guardias; expansión progresiva al catálogo de profesiones. |
| 11 | Comercio y economía | Compra/venta/servicios, stock y precios, capital, bolsa integrada, reservas y flujo de recursos. |
| 12 | Misiones dinámicas | Motor, objetivos, recompensas en XP y monedas, intervalos de 15 min, caducidad de 30 min, diario e indicadores. |
| 13 | Gremios y tablero | Edificios, maestros, rangos, reputación, contratos importantes y GUI de tablero. |
| 14 | Integraciones y lanzamiento | Minimap adapters donde exista soporte, ampliación de culturas/modelos/edificios, habilidades, optimización, compatibilidad, balance, refinamiento visual y documentación. |

Las monedas y la bolsa se implementan antes de que existan comerciantes definitivos; pueden probarse con comandos o entornos de desarrollo. La compra real a un NPC debe incorporarse al integrar comercio, no darse por terminada en la fase 5. Los modelos 3D definitivos y construcciones que aporte el usuario no son necesarios para prototipar los sistemas.

Hito de MVP jugable (propuesta): una aldea inicial grande y funcional, creación de personaje, nivel/atributos manuales, pergamino, bolsa comprable, NPC persistentes con skins y trabajos básicos, comercio, misiones personales y tablero de gremio. Las primeras pruebas del MVP pueden realizarse con un subconjunto de profesiones/razas; eso no elimina el resto de los requisitos finales.

### 34.1. Prioridad y complejidad orientativas

| Sistema | Complejidad | Prioridad |
|---|---|---|
| Nivel/XP y puntos manuales | Baja-media | Muy alta |
| Estadísticas, razas y clases | Media | Muy alta |
| Monedas, pergamino y bolsa | Media-alta | Muy alta |
| Skins remotas seguras | Media-alta | Alta |
| Maestrías y profesiones del jugador | Media | Alta |
| Interfaces medievales | Media-alta | Alta |
| NPC persistentes y misiones dinámicas | Alta | Muy alta |
| Generación de aldeas y spawn garantizado | Muy alta | Muy alta |
| Familias, personalidades y relaciones | Alta | Alta |
| Rutinas y profesiones funcionales de NPC | Muy alta | Muy alta |
| Gremios y contratos | Alta | Alta |
| Economía dinámica | Muy alta | Alta |
| Integración de minimapas | Alta, depende de API externa | Alta |
| Simulación de aldeas descargadas | Muy alta | Muy alta |

---

## 35. Criterios de aceptación y plan de pruebas

Utilizar pruebas unitarias para lógica independiente (curvas, atributos, moneda, relaciones, temporizadores, transiciones), GameTests u otros mecanismos compatibles para comportamiento de Minecraft, y pruebas manuales reales de cliente/servidor. No confundir una compilación exitosa con una prueba funcional.

| ID | Prueba | Resultado esperado |
|---|---|---|
| T01 | Crear mundo y personaje | Aparece en aldea grande segura, nivel RPG 0, XP RPG 0; creación solo una vez. |
| T02 | Subir uno o varios niveles sin invertir | Se conceden puntos correctos; ningún atributo principal ni secundario aumenta automáticamente. |
| T03 | Asignar fuerza a un mago o inteligencia a un guerrero | El servidor acepta la asignación si hay puntos, aplicando multiplicadores correctos. |
| T04 | Enviar asignación inválida o repetida | Se rechaza sin alterar el estado ni duplicar puntos. |
| T05 | Cancelar y confirmar reinicio | Cancelar no consume; confirmar consume un pergamino y devuelve exactamente los puntos invertidos, sin alterar nivel o profesión. |
| T06 | Ganar XP RPG y XP vanilla | Los sistemas son independientes. |
| T07 | Usar maestría/profesión con acción válida e inválida | Solo la acción válida otorga progreso. |
| T08 | Cargar skins en cuatro categorías, incluyendo enlace sin extensión | Selección correcta, persistente, con renderizado válido y caché. |
| T09 | Categoría vacía, enlace roto, archivo inválido, URL privada, redirección insegura | Fallback local; sin bloqueo de juego ni acceso a destino prohibido. |
| T10 | Recargar config de skins o reiniciar | NPC conserva identidad y apariencia según política documentada. |
| T11 | Descargar y volver a cargar aldeas | No se duplican NPC, familias, inventarios, trabajos ni recursos. |
| T12 | Rutinas diurnas, nocturnas y amenaza | NPC trabaja, se desplaza, descansa y reacciona; guardia protege. |
| T13 | Producción profesional sin y con insumos | No genera productos sin materiales; consume entradas y entrega salida real. |
| T14 | Niño crece y familiar fallece | Etapa vital y genealogía permanecen coherentes. |
| T15 | Selección de misión después de 15 min activos | NPC elegible aleatorio ofrece misión; no es siempre el mismo por error. |
| T16 | No aceptar una misión en 30 min | Expira y desaparece de indicadores/mapa; no puede aceptarse después. |
| T17 | Aceptar antes de expirar | Se mantiene según plazo de finalización propio, no caduca por el plazo de oferta. |
| T18 | Dos jugadores aceptan la misma misión | Solo uno obtiene la misión personal por defecto. |
| T19 | Entregar misión con inventario insuficiente o doble solicitud | Se valida correctamente y se concede recompensa una sola vez. |
| T20 | Minimapa compatible presente/ausente | Marcadores correctos donde exista API; sin dependencia obligatoria ni errores de carga. |
| T21 | Abrir tablero y aceptar contrato | Contrato de gremio persistente, requisitos y recompensas correctos. |
| T22 | Pagar con cobre, plata, oro o combinación | Precio correcto, cambio exacto, sin saldos negativos. |
| T23 | Comprar/vender con stock, fondos o inventario insuficiente | Rechazo íntegro o resultado seguro documentado; no se pierden bienes. |
| T24 | Equipar bolsa | Ranura visible exclusiva; armadura y mano secundaria intactas. |
| T25 | Depositar, recoger monedas, cobrar misiones, vender y comprar con bolsa | Saldo exacto; las monedas almacenadas no ocupan inventario principal. |
| T26 | Retirar monedas con inventario lleno o alcanzar límite de bolsa | No se pierde ni duplica dinero; se aplica política segura. |
| T27 | Transferir, desequipar y volver a equipar bolsa | El dinero pertenece al ItemStack; se conserva al cambiar de dueño. |
| T28 | Morir con y sin `keepInventory` | Se conserva o suelta la bolsa una sola vez según reglas; saldo intacto. |
| T29 | Reinicio de servidor, desconexión, cambio de dimensión | Datos persistentes y sincronizados; sin segunda creación de personaje. |
| T30 | Primer ingreso multijugador en distintas semillas | Spawn seguro en aldea RPG grande; edificios esenciales y vendedor de bolsa disponibles. |
| T31 | Dormir o cambiar hora del día durante oferta | Temporizador de 15/30 min no depende del reloj solar de Minecraft. |
| T32 | Intento de modificar saldo, XP o inventario mediante paquete manipulado | El servidor rechaza la petición. |
| T33 | Simulación con varias aldeas y jugadores | Rendimiento medido, sin carga forzada generalizada, duplicación ni crecimiento descontrolado. |
| T34 | Menús a distintas escalas, resoluciones e idiomas | Legibles, funcionales, estética medieval coherente. |
| T35 | Configuración JSON inválida o definición faltante | Error descriptivo; se conserva configuración válida o fallback seguro. |
| T36 | Iniciar servidor dedicado sin clases cliente ni minimapas | Arranca y funciona correctamente. |
| T37 | Seleccionar cada raza adulta en jugador y NPC | Tamaño visual, colisión, hitbox y altura de ojos coherentes; humano con dimensiones de referencia vanilla. |
| T38 | Enano adulto entra, gira y sale de un túnel libre de 1 × 1 | Camina erguido, sin agacharse/arrastrarse ni atravesar bloques; NPC enano navega por el túnel. |
| T39 | Razas grandes en puertas, techos y rutas estrechas | Colisiones reales según postura; no atraviesan sólidos ni se atascan en rutas de NPC incompatibles. |
| T40 | Reconectar, morir, cambiar dimensión, crecer y recargar definición racial | Dimensiones persistentes y sincronizadas, sin multiplicación acumulada, desajustes ni asfixia provocada por cambios de tamaño. |
| T41 | Comparar XP profesional/maestría de humano y enano en acciones válidas e inválidas | Se aplican los multiplicadores configurados a cada sistema; sin XP adicional por explotación ni cambios automáticos de atributos. |
| T42 | Probar cámara, combate, equipo, camas, monturas y posturas con cada tamaño | Representación y colisión coherentes entre cliente y servidor; alcance conforme a las reglas definidas. |
| T43 | Completar creación y acceder a servicios de aldea inicial con todas las razas | Spawn seguro para cada tamaño y acceso a edificios/servicios esenciales. |

Para temporizadores, permitir valores reducidos únicamente en entornos de prueba, y verificar adicionalmente que los defaults de producción sean 15 y 30 minutos. Para la aparición inicial, usar varias semillas, terrenos difíciles y casos en los que no haya aldea grande accesible por generación normal. Para rendimiento, documentar hardware, número de entidades, jugadores, distancia de simulación y resultados medidos.

## 36. Reglas de trabajo para la IA desarrolladora

Antes de cada fase:

1. Leer este documento y revisar `README.md`, `ROADMAP.md`, `PROGRESS.md`, `ARCHITECTURE.md` y código existente.
2. Identificar dependencias, requisitos y pruebas relevantes.
3. Verificar las API oficiales correspondientes a la versión exacta.
4. Presentar un plan breve y registrar decisiones técnicas importantes.
5. Implementar código real y recursos necesarios, evitando reescribir módulos funcionales sin motivo.
6. Ejecutar compilación con el wrapper del proyecto (`./gradlew build` o `gradlew.bat build`). Usar tareas de cliente/servidor/test realmente disponibles en el proyecto, consultando Gradle si es necesario.
7. Ejecutar pruebas pertinentes y corregir fallos. Probar arranque de cliente y servidor dedicado cuando corresponda.
8. Actualizar documentación y registrar qué se probó, qué falló y qué falta.
9. Entregar un resumen verificable y el próximo objetivo.

Reglas adicionales:

- No inventar archivos, APIs, resultados de compilación, comportamiento ni pruebas realizadas.
- No usar pseudocódigo, TODO, stubs o texturas vacías como si fueran una implementación final. Se permiten prototipos identificados y pendientes explícitos.
- No eliminar funcionalidades para resolver errores de forma superficial. Preservar cambios del usuario y trabajo existente; no sobrescribir archivos sin inspeccionarlos.
- No añadir dependencias, mixins o modificaciones invasivas sin necesidad justificada y evaluación de compatibilidad.
- No copiar recursos visuales de terceros sin verificar licencias; documentar atribuciones. El usuario aportará modelos personalizados de razas posteriormente.
- No poner secretos, credenciales ni URLs privadas en el repositorio. No descargar texturas arbitrarias sin las medidas de seguridad descritas.
- No confiar en el cliente para dinero, inventario, atributos, permisos, misiones ni progresión.
- Si no se puede ejecutar una prueba por falta de entorno, decirlo y documentar el comando/procedimiento necesario; no afirmar que pasó.
- Si existe una limitación externa (como API de minimapa), documentarla y mantener el núcleo funcional. No eliminar requisitos obligatorios sin dejar constancia y buscar una solución.
- Hacer cambios incrementales. Si se utiliza Git, proponer commits pequeños y descriptivos; no publicar ni ejecutar operaciones destructivas sin autorización.

### 36.1. Documentación que debe mantenerse en el repositorio

| Archivo | Contenido |
|---|---|
| `README.md` | Descripción, requisitos, instalación, compilación y uso. |
| `ROADMAP.md` | Fases, dependencias, prioridades e hitos. |
| `PROGRESS.md` | Estado de cada sistema: pendiente, en progreso, implementado sin verificar, probado. |
| `ARCHITECTURE.md` | Arquitectura, fuentes de datos, límites, decisiones y justificaciones. |
| `CHANGELOG.md` | Historial de cambios. |
| `CONFIGURATION.md` | Archivos JSON, ejemplos, defaults, recarga, migraciones y opciones. |
| `TESTING.md` | Pruebas, comandos, entorno, resultados, fallos y limitaciones. |
| `MEDIEVAL_RPG_MASTER_SPEC.md` | Este documento; especificación funcional consolidada. |

### 36.2. Formato de informe al completar una fase

```markdown
## Fase X — Nombre
- Estado: pendiente / en progreso / implementada sin verificar / probada
- Objetivo y requisitos cubiertos:
- Funcionalidades implementadas:
- Archivos creados:
- Archivos modificados:
- Decisiones técnicas y motivos:
- Comandos ejecutados y resultados reales:
- Pruebas superadas:
- Pruebas pendientes o fallidas:
- Limitaciones y errores conocidos:
- Cambios de configuración o migraciones:
- Próximo objetivo:
```

## 37. Decisiones provisionales y puntos que requieren balance o validación

Las siguientes decisiones consolidan propuestas anteriores, pero el usuario no ha confirmado todos sus detalles:

- Nombre del mod, `modid`, nombres exactos de objetos y clases/razas iniciales.
- Atributos base, multiplicadores, curva de XP, puntos por nivel y límite máximo.
- Alturas, anchos y escalas raciales exactas, afinidades de XP, proporciones de modelos y balance de movilidad son provisionales. No son opcionales las diferencias físicas reales, el tamaño humano normal, el paso erguido de enanos por túneles de 1 × 1 ni su especialización defensiva y profesional.
- Fórmula de multiplicación, reglas de redondeo y balance de habilidades/equipo.
- Obtención, rareza y precio del Pergamino de Renacimiento.
- Conversión de monedas 100:1 entre denominaciones, precios, capacidad de bolsa, uso prioritario del saldo y ausencia de bolsa inicial gratuita.
- El saldo pertenece a la bolsa individual; comportamiento configurable de caída/conservación al morir.
- Interpretación de intervalos: una misión por aldea activa cada 15 minutos, 30 minutos de plazo de aceptación, sin progreso durante apagado/pausa; exclusividad por jugador por defecto. El usuario estableció los intervalos, pero estos detalles son interpretaciones de diseño.
- Rangos de gremios, catálogo de profesiones, cantidades de edificios y población, generación cultural y NPC históricos.
- Estrategia exacta de entidades (personalizadas o híbridas), técnica de worldgen y de ranura adicional. Deben investigarse con la API real de 1.21.1.
- Compatibilidad efectiva con versiones específicas de JourneyMap y Xaero; no está garantizada hasta probar sus APIs.
- Diseños gráficos, modelos 3D definitivos, skins reales, estructuras NBT detalladas y recursos artísticos aún deben producirse o aportarse.
- Requisitos de rendimiento y compatibilidad deben verificarse con pruebas reales; este documento no constituye un mod implementado.

Mantener estas decisiones configurables cuando sea razonable, sin comprometer los requisitos obligatorios. No confundir libertad de configuración con falta de una experiencia predeterminada jugable.

---

## 38. Primera instrucción de ejecución para la IA

> Lee esta especificación completa y revisa el repositorio actual. Identifica qué está implementado realmente, qué falta y qué errores existen. Si no hay proyecto, inicializa uno compatible con Minecraft 1.21.1, NeoForge 21.1.x y Java 21 mediante la plantilla oficial. Crea o actualiza la documentación de desarrollo. Empieza por la fase 1 o por la primera fase incompleta que corresponda al estado real del repositorio. No avances a una fase nueva hasta que la base sea estable y hayas registrado las comprobaciones efectuadas. Mantén todos los requisitos obligatorios de este documento, especialmente los relativos a asignación manual de estadísticas, tamaños/hitboxes raciales reales y túneles enanos de 1 × 1, afinidades defensivas y profesionales de los enanos, monedas, bolsa equipable, NPC vivos, misiones dinámicas y aparición inicial en una aldea grande.

**Fin de la especificación maestra.**
