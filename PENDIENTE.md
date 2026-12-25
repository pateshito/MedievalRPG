# Lo que falta por hacer

Escrito el 25 de diciembre de 2026, a mitad del mar. Sirve para retomar el trabajo sin tener que recordar nada más. Al terminar un punto, márcalo aquí. Cuando el mar esté acabado, su resumen pasa a [CHANGELOG.md](CHANGELOG.md) y a los demás documentos, y su parte se borra de aquí.

- **`main`**: al día hasta los dragones (PR 18). Monturas, historia principal, poderes con G y familia también están dentro.
- **`mar`**: rama local con el mar a medias. No está subida a GitHub.
- **Orden acordado**: terminar el mar y después la aldea propia del jugador.

## Lo que se decidió para el mar

1. Barcos grandes: el jugador los maneja y camina por la cubierta mientras navegan.
2. Se compran en un puerto y se mejoran allí. No se construyen bloque a bloque.
3. Piratas con barcos que atacan y se pueden abordar, con capitanes y botín.
4. Un barco hundido no se pierde: se recupera pagando la reparación en un puerto, con su carga intacta.
5. También gustaron las islas del tesoro y que algunas aldeas tengan puerto.

Reglas del proyecto que aplican aquí: nada se pierde para siempre, las mejoras no traen desventajas y se tienen que notar, nada depende de una parcela fija de una aldea, los lugares tienen que ser bonitos, lo que da miedo tiene que darlo de verdad, las animaciones nunca son estáticas y el manual solo informa, sin premios.

## Mar: lo que ya está

| Qué | Dónde |
|---|---|
| Tres barcos (balandra, carabela, galeón) dibujados bloque a bloque: casco, mástiles, velas en tres tramos, camarote, cofa, cañones | `stronghold/ShipPlans.java`, `sea/ShipKind.java` |
| Forma sólida del barco en sus propias medidas: choques, escalones, escaleras de mano, a qué pieza se apunta | `sea/ShipShape.java` |
| El barco: navegar, girar, flotar, encallar, romper hielo fino, chocar con otros, llevar a quien va a bordo, dañarse, hundirse | `sea/Ship.java`, `sea/Ships.java` |
| Cubierta firme, borde al agacharse, subir al mástil, piernas quietas mientras el barco se mueve | `mixin/DeckCollisionMixin`, `DeckEdgeMixin`, `RiggingMixin`, `DeckLegsMixin` |
| Datos de cada barco (mejoras, vida, bodega, precios) y la flota de cada jugador, guardada en `medievalrpg_ships` | `sea/Hull.java`, `sea/Fleet.java` |
| Timón, cañones, bodega, teñir velas, reparar con tablones, poner nombre con etiqueta, trepar desde el agua | `sea/Deck.java` |
| Andanadas con puntería automática y balas que no rompen el mundo | `sea/Gunnery.java`, `sea/Cannonball.java` |
| Dibujo en el cliente, velas que ondean y se transparentan para quien lleva el timón, panel de vida, velas y cañones, cámara alejada | `client/ShipModel.java`, `client/SeaClient.java` |
| Buscar sitio en el agua para un barco | `sea/Berths.java` |
| Modelos y texturas del timón, el cañón y la bala | `tools/sea_art.py` |
| `/rpg ships give <sloop, caravel o galleon> [best]` y `/rpg ships clear` | `sea/SeaCommands.java` |

**Controles.** Clic derecho en el timón para tomarlo. W suelta un tramo de vela y S lo recoge; con las velas recogidas, S va marcha atrás. A y D giran, clic izquierdo dispara el costado hacia el que se mira y Mayús suelta el timón.

### Qué está comprobado

- Los dos GameTests de `sea/SeaTests` pasan: la cubierta lleva a un animal mientras el barco avanza y gira, la barandilla lo frena, se sube andando hasta el timón, y el barco obedece al timón y se para contra la orilla.
- Vistos en el cliente: los tres barcos, sus cubiertas, y un jugador que sigue en su sitio en el timón mientras el galeón navega y gira.

### Qué está escrito pero sin probar

- [ ] Cañones, daño, hundimiento y recuperación con `Fleet.launch`.
- [ ] Reparar con tablones, teñir, nombrar, abrir la bodega y trepar desde el agua.
- [ ] Guardar y volver a cargar el mundo con un barco, con carga y con alguien a bordo.
- [ ] Varios jugadores en el mismo barco (`SeaPackets.Stand` y `Stood`).
- [ ] La batería completa de tests con estos cambios. Los mixins nuevos afectan a todas las entidades, así que hay que pasarla antes de mezclar.

### Fallos y dudas que ya se conocen

- [ ] Tras soltar el timón en `DevTour`, el jugador salía con `onGround` en falso y clavado en el sitio del timón. No se sabe si seguía montado o si falla el suelo para el jugador local. El recorrido `sea` ya escribe en el registro a qué va subido, su movimiento y si vuela. **Es lo primero que hay que mirar**, porque caminar por cubierta depende de ello.
- [ ] El aviso «Pulsa Mayús izdo. para bajarte» se cruza con el panel del barco.
- [ ] Las flechas atraviesan los barcos. Solo las balas de cañón chocan con ellos.
- [ ] El recorrido `sea` se movió a z = 6400 porque la plataforma de siempre tapaba la luz y había un dragón cerca. Falta repetir las fotos allí.
- [ ] `Pirate` y `Pirates.Crew` son clases vacías para que compile. `Pirate` aún no está registrado.

## Mar: lo que falta, en orden

### 1. Cerrar los barcos y los cañones
- [ ] Resolver la duda del suelo de arriba.
- [ ] Tests: una andanada daña a otro barco, a vida cero se hunde, la carga sigue en la flota y `Fleet.launch` lo devuelve; reparar con tablones; un barco sobrevive a guardar y cargar; un cuerpo viejo desaparece al traer el barco desde lejos.
- [ ] Fotos de un combate y de un hundimiento.

### 2. Puertos
- [ ] Una estructura de puerto en la costa mirando al agua: muelle, astillero, faro y un constructor de barcos. Tiene que ser bonita. `StrongholdStructure.level()` rechaza el terreno bajo el nivel del mar, así que hace falta un `Kind` propio con su regla.
- [ ] Muelles que aparezcan solos en aldeas junto a agua profunda, también en mundos ya creados, como hace `mount/StableYards`.
- [ ] Pantalla del astillero, con el estilo de las demás: comprar (hasta `Fleet.MOST`, 5 barcos), mejorar casco, velas y cañones hasta 3 veces, reparar, recuperar uno hundido, poner nombre, elegir color y traer el barco al muelle.
- [ ] Los precios ya están en `Hull.price`, `Hull.repair` y `ShipKind.price`. Se paga con `Wallet`.
- [ ] Que los aldeanos y un comando digan dónde está el puerto más cercano, como `Foes.pointToLair`.

### 3. Piratas
- [ ] Registrar `Pirate` y el capitán, con aspecto y armas propios, atributos y huevos de aparición.
- [ ] `Pirates.Crew`: perseguir, ponerse de costado, disparar, enganchar para el abordaje y rendirse o hundirse. Los métodos que `Ship` ya llama son `wheel`, `hurt`, `founders` y `beaten`.
- [ ] Moverse por cubierta sin el buscador de caminos normal, que no ve los bloques del barco.
- [ ] Aparecen cerca de quien navega en océano profundo, no se guardan y se van si no queda nadie cerca.
- [ ] Al vencer al capitán se abre la bodega con el botín y a veces un mapa del tesoro. Después el barco se hunde.
- [ ] Tienen que imponer: velas negras con calavera (ya dibujadas), faroles, gritos y música.

### 4. Islas del tesoro
- [ ] Islas en el océano, levantadas desde el fondo, con varios temas y un tesoro enterrado.
- [ ] Mapas que llevan a ellas, de capitanes piratas o en botellas.
- [ ] Barcos naufragados en los arrecifes. Los planos de `ShipPlans` sirven tal cual.

### 5. Cierre
- [ ] Música para navegar y para el combate naval (`tools/music.py`, `sound/Moods`).
- [ ] Capítulo del manual sobre el mar, solo informativo, y algunos logros (`tools/advancements.py`).
- [ ] Textos en español e inglés de todo lo nuevo.
- [ ] CHANGELOG, README, ARCHITECTURE, TESTING, PROGRESS y CONFIGURATION.
- [ ] Un mundo de prueba para ver los barcos, como `Prueba dragones`.
- [ ] Enseñar fotos y **preguntar antes de subir y mezclar**.

## Después: la aldea propia del jugador

Es la única idea tuya grande que no está empezada. Va justo después del mar.

**Lo que pediste.** El jugador construye algo parecido a un ayuntamiento y con eso funda la aldea. Van llegando forasteros y se les puede pedir que se queden. El jugador construye las casas a su gusto y cubre lo que necesitan. Quien quiera la lleva como un juego de gestión en primera persona, y es opcional.

**Límites que ya marcaste.** El hogar está donde el jugador construye, sin casas compradas ni parcelas fijas. Lo que se pierde se puede recuperar. Las ventajas se tienen que notar.

**Preguntas que hay que hacerte antes de empezar:**
- [ ] ¿Cómo se funda: un bloque especial, un edificio que el mod reconoce o un permiso del rey?
- [ ] ¿Qué necesitan los vecinos: solo cama y comida, o también trabajo, seguridad y fiestas?
- [ ] ¿Pueden atacarla el bando contrario, los dragones y los piratas? ¿Cómo se recupera?
- [ ] ¿Qué gana el jugador: impuestos, tiendas propias, guardias, rango?
- [ ] ¿Puede haber una por jugador o también compartida por un grupo?

**Pasos propuestos.** Son una propuesta de Claude, no algo que hayas decidido:
1. [ ] Fundar: el ayuntamiento, el nombre, el estandarte y el territorio, guardados en el mundo.
2. [ ] Forasteros que llegan andando, con su raza y su oficio, y a los que se les pide que se queden.
3. [ ] Reconocer las casas que construye el jugador: techo, puerta y cama, con el estilo que quiera.
4. [ ] Necesidades y ánimo de los vecinos, y trabajos según los edificios.
5. [ ] Una pantalla de gestión en el ayuntamiento, que no haga falta para disfrutar de la aldea.
6. [ ] Unirla a lo que ya existe: guardias, guerra viva, festivales, establos, puerto y familia.
7. [ ] Tests, fotos, manual y documentos.

## Tus ideas anteriores: cómo está cada una

Todas estas ya están hechas y en `main`. Lo que queda es sobre todo jugarlas y ajustar los números. Esa columna es lo que hay que hacer con cada una.

| Tu idea | Qué queda por hacer |
|---|---|
| Subclases para los robots de los gnomos, que solo añadan cosas | Jugar y ajustar combustible, daño y precio de los módulos |
| Forja de runas para los enanos | Verla en el cliente y ajustar los números |
| Humanos cazadores de monstruos | Ajustar puntos, experiencia y probabilidad de los materiales |
| Usar tu propia skin, y el armario de apariencias | Probarlo con varios jugadores y con armaduras de otros mods |
| Dos bandos, capital malvada, razas malvadas y traición | Ajustar asedios, jefes y Rey Oscuro |
| Que la capital y las aldeas enemigas te detecten y se enfaden | Ajustar jugando la sospecha y la fuerza de los guardias |
| Clases especiales por raza | Ajustar la fuerza de cada una |
| Más especies de hombres bestia, con ventajas que se noten | Nada pendiente. No añadir especies con cuernos sin preguntarte |
| Guerra viva, casas de gremio, grupos, festivales y música | Ajustar frecuencia y premios, y mantener el estilo de música que te gustó |
| Familia con genética que se hereda | Ajustar la fuerza de los familiares y lo que consiguen en casa |
| Un poder con G para cada raza | Ajustar jugando |
| Monturas por raza y el autito de los gnomos | Ajustar velocidades y precios. Confirmar contigo si se queda el ganso, que no es de ninguna raza |
| Historia principal que sirve de tutorial | Que alguien la juegue entera y ajustar el ritmo y el jefe final |
| Dragones enormes que dan miedo | Ajustar fuerza, botín y cada cuánto atacan |

### Pendiente común a todas
- [ ] Una partida larga de verdad, desde crear el personaje, para ajustar la dificultad y los precios.
- [ ] Una sesión con varios jugadores. Casi nada se ha probado así.

### Arte y detalles que faltan
- [ ] Iconos propios para las habilidades que todavía usan objetos de Minecraft.
- [ ] Un edificio propio para la escuela.
- [ ] Caravanas visibles, con carreta y animales, que entren y salgan andando.
- [ ] Recetas y habilidades propias de cada oficio.
- [ ] Decidir si los mapas de Xaero dejan de ser obligatorios.

La lista completa, fase por fase, está en [PROGRESS.md](PROGRESS.md). Algunas casillas de allí pueden estar anticuadas porque ya se hicieron en ramas posteriores: compruébalas en el código antes de ponerte con una.

### Ideas que descartaste
No volver a proponerlas: séquito de soldados, caballero montado, señor feudal, bonos de versatilidad para los humanos, árbol de los elfos, furia de los orcos y comprar una casa en una aldea.

## Cómo compilar y probar

Compilar:

```bash
./gradlew compileTestJava
```

Solo los tests del mar:

```bash
./gradlew runGameTestApart -PtestOnly=sea
```

Las dos mitades de la batería completa. Había 326 tests antes del mar:

```bash
./gradlew runGameTestApart
```

```bash
./gradlew runGameTestCommon
```

Fotos de los barcos, que quedan en `run-shots/screenshots/tour_sea_*.png`:

```bash
MEDIEVALRPG_DEVTOUR=sea ./gradlew runClient -PgameDir=run-shots -PquickPlay=shots0
```

Dibujo de los planos sin abrir el juego:

```bash
./gradlew strongholdPreview --args="build/stronghold-preview ship_sloop ship_caravel ship_galleon"
```

`villagesSellThem`, `theyComeAndGo` y `theSquareIsDressedAndLeftAsItWas` fallaron juntos alguna vez sin causa confirmada. Si vuelve a pasar, repite la batería antes de buscar un fallo nuevo.
