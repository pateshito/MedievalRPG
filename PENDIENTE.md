# Lo que falta por hacer

Puesto al día el 25 de diciembre de 2026, con el mar terminado. Sirve para retomar el trabajo sin tener que recordar nada más. Al terminar un punto, márcalo aquí.

- **`main`**: al día hasta el mar (barcos, puertos, piratas e islas del tesoro). Lo que hace cada cosa está en [CHANGELOG.md](CHANGELOG.md).
- **Lo siguiente**: la aldea propia del jugador, en la rama `aldea`. Las preguntas ya están respondidas más abajo.

Reglas del proyecto: nada se pierde para siempre, las mejoras no traen desventajas y se tienen que notar, nada depende de una parcela fija de una aldea, los lugares tienen que ser bonitos, lo que da miedo tiene que darlo de verdad, las animaciones nunca son estáticas y el manual solo informa, sin premios.

## Después: la aldea propia del jugador

Es la única idea tuya grande que no está empezada.

**Lo que pediste.** El jugador construye algo parecido a un ayuntamiento y con eso funda la aldea. Van llegando forasteros y se les puede pedir que se queden. El jugador construye las casas a su gusto y cubre lo que necesitan. Quien quiera la lleva como un juego de gestión en primera persona, y es opcional.

**Límites que ya marcaste.** El hogar está donde el jugador construye, sin casas compradas ni parcelas fijas. Lo que se pierde se puede recuperar. Las ventajas se tienen que notar.

**Lo que decidiste el 25 de diciembre de 2026:**
- **Fundar:** construyes el ayuntamiento como quieras y dentro pones una mesa de fundación, que se fabrica. El mod comprueba que haya techo, puerta y sitio, y ahí eliges nombre y estandarte.
- **Necesidades:** para quedarse bastan cama, techo y comida. Trabajo, seguridad, fiestas y sitios bonitos dan un extra: producen más y llegan forasteros mejores. Si faltan no se pierde nada.
- **Ataques:** el bando contrario, los dragones y los piratas si hay costa, siempre con aviso y solo si estás conectado. Lo roto se arregla solo, los vecinos quedan heridos pero no mueren, y perder cuesta unos días de recuperación.
- **Dueño:** una por jugador, con ayudantes nombrados por él que construyen y gestionan.
- **Lo que ganas:** impuestos y materiales, tiendas y servicios con mejores precios, guardias que puedes llamar a pelear, y títulos con encargos propios.
- **Vecinos:** solo de tu bando; las razas neutrales van con los dos.
- **Crecer:** campamento, aldea, pueblo y ciudad. Cada rango pide vecinos y edificios, amplía el territorio y abre cosas nuevas. Unos 40 vecinos como mucho.
- **Construir:** tú, a tu gusto, y el mod reconoce cada edificio. Si contratas a un constructor, levanta una casa donde le señales, con el estilo de la raza que elijas y materiales del almacén.

**Pasos propuestos.** El orden es de Claude; las decisiones de arriba, tuyas:
1. [ ] Fundar: la mesa, el nombre, el estandarte, el territorio, los ayudantes y los rangos, guardados en el mundo.
2. [ ] Reconocer edificios: casa, almacén, granja, herrería, posada, cuartel, establo, muelle.
3. [ ] Forasteros que llegan andando, con su raza y su oficio, y a los que se les pide que se queden. Comida y ánimo.
4. [ ] Trabajo y ganancias: lo que produce cada oficio, impuestos, tiendas y servicios.
5. [ ] La pantalla de gestión en la mesa, que no haga falta para disfrutar de la aldea.
6. [ ] El constructor que levanta casas de cada raza.
7. [ ] Guardias que te acompañan y ataques con aviso, reparación y recuperación.
8. [ ] Títulos, encargos de gobernante, festivales y familia.
9. [ ] Tests, fotos, manual, logros y documentos.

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
| El mar: barcos, puertos, piratas e islas del tesoro | Jugar una travesía entera, ajustar precios y piratas, y probar varios jugadores en un barco |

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
