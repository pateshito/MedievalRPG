# Historial de cambios

## Profesiones que se aprenden con un maestro

- Las profesiones se aprenden hablando con su maestro en la aldea, en la nueva pestaña «Oficio» de su pantalla. No cuestan monedas, pero hay que entregarle materiales: 8 lingotes de hierro para Herrería, 16 de carbón para Minería, 16 de trigo para Agricultura, 8 de lana para Sastrería, 8 de pescado o carne cruda para Cocina, 1 esmeralda para Comercio, 8 de cuero para Caza y 16 troncos para Tala.
- Como máximo se tienen 2 profesiones. Abandonar una es gratis y su experiencia se conserva para cuando vuelvas a aprenderla.
- Sin la profesión no se gana su experiencia. La primera vez se avisa de qué maestro la enseña. Las maestrías de espadas y hachas siguen sin necesitar maestro.
- Seis profesiones nuevas con experiencia propia: Agricultura (cultivos maduros), Herrería (herramientas, armas y armaduras de metal), Sastrería (armaduras de cuero, alfombras, camas y estandartes), Cocina (comida fabricada o del horno), Comercio (compras y ventas, con el mismo límite diario que la XP general) y Caza (animales salvajes adultos, no criados).
- El guarda del almacén enseña Tala mientras no exista un edificio de leñador.
- Nuevo archivo `config/medieval_rpg/professions.json`. El protocolo de red pasa a la versión 11: cliente y servidor deben actualizarse a la vez.
- Los jugadores que ya tenían experiencia de minería o tala la conservan, pero tienen que aprender el oficio para seguir subiéndolo.

## XP según la actividad

- La XP RPG general depende de lo que haces. Un monstruo da la mitad de su vida máxima: un zombi 10, un enderman 20, el Wither 150. Los minerales dan según su rareza: carbón 1, hierro 3, diamante 15, esmeralda 20, restos ancestrales 30. Un cultivo maduro da 1, una captura de pesca 2 (5 si es un tesoro) y cada compra o venta con un aldeano 1, hasta 20 al día.
- Matar con arco o tridente también da XP. Los monstruos de generadores, huevos o comandos no dan XP; los minerales colocados por jugadores o rotos sin la herramienta adecuada, tampoco.
- La curva de niveles crece con el cuadrado del nivel: los primeros niveles cuestan casi lo mismo y los últimos mucho más. Llegar a nivel 50 cuesta 76.050 de XP en lugar de 35.625.
- Nuevo archivo `config/medieval_rpg/xp_sources.json` y nuevo campo opcional `quadratic_xp_per_level` en `progression.json`.

## Roles y rutina de los aldeanos

- Los aldeanos de las aldeas del mod ya no buscan trabajo como los vanilla. Ningún vecino se queda con un bloque de trabajo libre y ningún trabajador pierde su oficio por no tener cerca su bloque. Los vecinos que habían cogido una profesión en un mundo existente vuelven a ser vecinos al cargarse.
- El ayuntamiento y el almacén tienen un trabajador con oficio fijo: cartógrafo en el ayuntamiento y peletero en el almacén. Ya no se apropian de los bloques de trabajo de otros.
- Un trabajador puede casarse con un vecino. Los hijos viven en la casa del vecino y nacen como aprendices del oficio del trabajador. Los hijos de dos vecinos heredan el aprendizaje de un padre si lo tiene.
- Cuando muere un trabajador, su puesto pasa a un aprendiz adulto de ese oficio, que se muda al edificio con su cama y su profesión. Si no hay aprendiz, lo ocupa un vecino adulto sin oficio. Es el único caso en que alguien cambia de rol.
- Los vecinos pasan el día en su casa y alrededor de ella en lugar de deambular por la plaza. Cada día unos cuantos salen a hacer un recado al mercado, la herrería o la posada y vuelven a casa: los curiosos más a menudo, los reservados menos.
- Se acabaron las reuniones vanilla en la campana. Los aldeanos cotillean y hacen amistad sobre todo con su familia; con el resto, solo de vez en cuando.

## Atributos que hacen algo

- Los nueve atributos tienen efecto. Destreza da críticos reales y daño de flechas. Sabiduría protege del daño mágico (pociones, brujas, evocadores, Wither, aliento de dragón, Warden). Carisma mejora los precios con los aldeanos. Suerte sube la suerte de Minecraft y el crítico. Agilidad añade velocidad de ataque y caídas sin daño. Resistencia añade resistencia al empuje y Vitalidad, regeneración de vida.
- Todas las bonificaciones son números fijos y sin tope. Cada punto vale el 100 % hasta el 10.º y después rinde algo menos, nunca por debajo del 25 %. Fuerza da +1 de daño con 10 puntos.
- Las penalizaciones de raza se siguen notando desde el principio.
- El libro del personaje muestra 19 estadísticas en dos columnas. Al pasar el ratón por un atributo o una estadística aparece qué hace. Maná, estamina y daño mágico aparecen marcados como «sin uso todavía».
- Nuevo `DISEÑO_PROGRESION.md` con las decisiones de atributos, XP, aldeanos, profesiones, maná, estamina y habilidades.

## Interfaz medieval de madera y pergamino

- Todas las pantallas del mod comparten un estilo nuevo: marco de roble con remaches de hierro, interior de pergamino, cinta carmesí con el título, botones de madera tallada, separadores dorados y barras de hierro con relleno dorado. El estilo se eligió entre tres maquetas (madera y pergamino, piedra y heráldica, códice iluminado).
- Pantallas rediseñadas: carta de personaje, libro del personaje (atributos y estadísticas), comercio con los PNJ, bolsa de monedas, árbol genealógico y pergamino de Renacimiento.
- La carta de personaje tiene flechas ‹ › para recorrer razas y clases en los dos sentidos, y la vista previa muestra cada atributo con una barra.
- El libro del personaje muestra la XP con una barra y resalta en carmesí los puntos pendientes.
- La tienda muestra los importes con los iconos de las monedas de oro, plata y cobre, marca la pestaña activa con un ribete dorado y, si hay más artículos de los que caben, se desplaza con la rueda del ratón.
- La bolsa muestra el saldo con los iconos de las monedas y permite elegir la moneda en los dos sentidos.
- El HUD de nivel usa un marco de madera con barra de XP, y las ranuras de bolsa y de espalda del inventario tienen un aro de hierro con remaches.
- Los tooltips de las pantallas del mod son de cuero oscuro con ribete dorado.

## Menos muros de tierra en ladera

- Cada parcela se asienta a la altura media de su terreno, en vez de a la del punto más alto. Así se rellena y se recorta a partes iguales y los terraplenes son mucho más bajos.
- Solo se acepta una parcela si su suelo puede unirse con pendientes de un bloque a las calles y parcelas que tiene a menos de 6 bloques. En las colinas escarpadas de prueba, los escalones de dos bloques o más bajan de unos 390 a entre 75 y 105 por aldea, con los mismos 49 edificios.
- Los pocos desniveles que no se pueden salvar se revisten de piedra (ladrillo de piedra, musgoso y adoquín), como muros de contención de terrazas, en vez de quedar como tierra a la vista.

## Terreno en pendiente alrededor de los edificios

- Los edificios en ladera ya no quedan sobre un bloque cuadrado de tierra ni metidos en un corte vertical: el terreno de alrededor baja o sube en escalones de un bloque hasta 8 bloques de distancia, cubierto de césped. Si el corte deja un árbol sin pie, se quita también su tronco.

## Senderos de tierra sin losas de piedra

- Las subidas de un bloque en los senderos de tierra ya no llevan una losa de adoquín: el sendero sube un bloque entero. En el tramo empedrado se mantiene la losa del mismo pavimento.

## Edificios tudor y suizos

- Las aldeas nuevas usan edificios de Towns and Towers. Hay casas tudor de entramado blanco y tejado de ladrillo y chalés suizos con balcones de flores. Cada oficio usa un edificio de uno de los dos estilos: herrería, biblioteca del gremio, templo como ayuntamiento, mercado, posada, cuartel, almacén y granja.
- Towns and Towers (con Cristel Lib) pasa a ser dependencia obligatoria.
- Las casas de una sola cama reciben una segunda cama para el otro residente.

## Caminos en terreno montañoso

- Los caminos penalizan mucho más las subidas y bordean las laderas. La calzada se asienta a la altura media de su entorno en vez de la más alta: en terreno escarpado de prueba, los tramos con más de 3 bloques de corte o relleno bajan casi a la mitad.
- Los lados de los caminos bajan o suben en rampa 1:1 hasta 4 bloques, sin paredes verticales de tierra o piedra. Cada subida de un bloque lleva una losa como medio escalón.
- Nuevo pavimento: empedrado rústico (adoquín, adoquín musgoso, grava y andesita) en el centro y sendero de tierra (camino de tierra, tierra gruesa, grava y tierra enraizada) en las afueras, mezclados entre los 38 y los 62 bloques de la plaza.

## Aldea más natural

- Calles nuevas: 3 o 4 calles principales que serpentean desde la plaza y de 4 a 7 callejones que nacen de ellas, con trazado en ocho direcciones en vez de una estrella de 12 radios rectos.
- Los edificios públicos (ayuntamiento, taberna, mercado, gremio, almacén) rodean la plaza, la herrería y el cuartel quedan a media distancia y las granjas en las afueras. Las casas se agrupan hacia el centro y algunas tienen un jardín lateral.
- Decoración de CTOV: farolas a lo largo de las calles, un pozo o una fuente junto a la plaza, y parterres, bancos u hogueras en los jardines.
- Corrige las escaleras de ladrillo de pizarra profunda hundidas bajo el suelo delante de la herrería, el gremio y el ayuntamiento: esos edificios se apoyan ahora sobre el terreno como sus plantillas esperan.

## Edificios más completos

- Las aldeas nuevas incluyen hasta tres casas señoriales de CTOV (`house/big_2`), la plantilla de vivienda más amueblada: dos plantas, tres camas, cocina y almacén. Si no caben, se usa la casa normal de la misma variante.
- Los bloques de mods que no están instalados se sustituyen por equivalentes vanilla en lugar de quedar como huecos: cajas del almacén por barriles, la mesa de reparto por una mesa de trabajo, el banco de armas del cuartel por una mesa de herrería y el barril de la taberna por uno vanilla.
- Los trabajadores tienen cama en su edificio cuando hay sitio: la de la plantilla en la taberna y una nueva junto a una pared en la herrería, el gremio, el ayuntamiento y el almacén. De noche duermen ahí.

## Tiendas reconocibles y trabajadores en su edificio

- Cada edificio de servicio de una aldea nueva tiene en la entrada un cartel luminoso con su nombre y un estandarte con un color y un emblema propios.
- Los trabajadores (herrero, granjero, sastre, tabernero, maestro del gremio, ayuntamiento y almacén) viven en la parcela de su edificio y no salen de ella, ni de día ni de noche. Los guardias siguen patrullando.

## Fase 11 — Mercancías exclusivas y accesorios

- Cada comerciante vende objetos propios del mod sin receta de fabricación. El herrero vende la piedra de afilar y el kit de reparación. El granjero vende semillas de trigo mejoradas y la ración de campaña. El sastre vende la capa de viajero. El maestro del gremio vende el pergamino de renacimiento por 10 platas, y el tabernero vende el estofado contundente y el hidromiel.
- Los comerciantes fabrican en su puesto con los materiales que compran, según las recetas `production` de `trade.json` (esquema 2). Un `trade.json` de la versión 1 se guarda como `trade.v1.json` y se regenera.
- Hay una ranura de espalda propia en el inventario. Si Curios está instalado, la capa usa su ranura `back`. Curios no es obligatorio.

## Fase 11 — Comercio inicial

- Tiendas de herrero, granjero y sastre con inventario real, capital persistente y catálogo configurable en `trade.json`.
- Pagos atómicos desde la bolsa equipada y las monedas físicas, con cambio automático. Pantalla de comercio con compra y venta.
- El sastre del mercado vende la bolsa de monedas y la fabrica con cuero e hilo. El protocolo de red pasa a la versión 10.

## Verificación de las fases 3–6

- GameTests reproducibles de escala racial, Pergamino de Renacimiento, bolsa de monedas y maestrías, con una plantilla de plataforma propia. Se ejecutan con `./gradlew runGameTestServer` y no se incluyen en el JAR.
- Los manejadores de servidor del pergamino y de la bolsa pasan a métodos públicos para poder probarlos sin red.

## Fase 8 — Aldea orgánica

- Si las calles iniciales no dejan sitio para todas las parcelas, la aldea traza calles nuevas hacia el terreno libre. Las laderas costeras que antes se descartaban ahora admiten la aldea completa.

## Fase 10 — Oficios y seguridad

- Granja con cosecha y resiembra autorizadas, herrería que consume insumos y guarda herramientas, y guardia del cuartel con patrulla y defensa del distrito.

## Fase 9 — Vida de los NPC

- Horario infantil con juego, visitas familiares y sueño adelantado. Los residentes pueden consumir pan de su inventario para recuperar salud.

- Hogares, genealogía paginada y relaciones persistentes entre residentes y jugadores.
- Nacimientos con alimento y cama libre, crecimiento, envejecimiento y rutinas básicas con actualizaciones acotadas.

## Fase 8

- El spawn es el primer sitio de construcción. Cuando hace falta una ubicación alternativa, el sondeo de alturas filtra sitios con mucha agua antes de cargar sus chunks.

- Casas y vías sobre la superficie natural. El perímetro tiene en cuenta el terreno y la nieve del lado exterior. La búsqueda empieza cerca del spawn y reutiliza las muestras de altura.

- En terrenos irregulares se adapta la aldea completa a terrazas y se amplía la búsqueda si fallan los emplazamientos cercanos.

- La preparación de la aldea inicial avanza después del arranque del servidor. La creación del personaje puede abrirse durante la búsqueda de terreno normal y espera a la plaza antes de la primera aparición.

- Calles de pizarra profunda, subidas de ladrillos y losas, y acceso de cuatro bloques al cuartel.
- Las viviendas se elevan un bloque y reciben senderos oscuros de pizarra profunda con losas de acceso.
- Las viviendas y los servicios usan un único conjunto de taiga de CTOV. El ayuntamiento y el gremio tienen planos distintos.
- Tres variantes residenciales alpinas de CTOV con entradas a ras de suelo. Se desactivó la generación de aldeas vanilla.
- Caminos de tres bloques de ancho con andesita, diorita y grava, entradas con peldaños y orientación de puertas invertida.
- Aldea inicial construida con plantillas NBT de CTOV y accesos alineados con la altura de cada parcela.
- Parcelas rectangulares ajustadas al tamaño y la orientación de cada estructura.
- Las 39 viviendas iniciales usan el molde del mundo CASAS, con parcelas más amplias y entradas rotadas hacia sus senderos.
- Viviendas con fachadas, dimensiones y orientaciones variadas, accesos con puertas y callejones con bordes irregulares. Se retiraron los carteles generados.
- Parcelas adaptadas al relieve, caminos de tierra y grava, tejados inclinados, fachadas variadas y faroles.
- Generación automática de una aldea inicial en mundos nuevos, con 49 parcelas, servicios, casas, granjas, acceso al terreno y población RPG.
- Guardado del asentamiento y uso de su plaza al crear un personaje nuevo.

## Fases 6 y 7 — Inicio

- Añadida XP de minería, tala, espadas y hachas con afinidades raciales.
- Añadida ficha creativa de aldeano RPG con identidad adulta e infantil, diálogos, modelo humanoide, skins HTTPS opcionales y caché.

## Fase 5

- Añadidas monedas de cobre, plata y oro y bolsa de saldo individual, con depósito y retirada desde el inventario.

## Fase 4

- Añadido el Pergamino de Renacimiento con confirmación visual, devolución de atributos y consumo validado por el servidor.

## En desarrollo — Fase 3

- Añadido catálogo JSON de razas y clases con multiplicadores, dimensiones de referencia y afinidades enanas. Disponibles mediante `/rpg character options`.
- Añadida creación única y persistente de personaje mediante comandos.
- La pantalla de creación se abre durante la conexión y aplica la escala y los atributos antes de incorporar al personaje al mundo.
- Añadida la estructura JSON de habilidades de clase y su vista previa en el creador.

## Fase 2

- Añadidos nivel y XP RPG independientes, curva configurable, recompensas de combate y comando administrativo de XP.
- Añadidos nueve atributos con distribución manual, previsualización, protección contra solicitudes repetidas y persistencia en el perfil.
- Añadidos libro del personaje, HUD RPG y traducciones. El protocolo de red pasa a la versión 2.

## Fase 1

- Restaurado el wrapper oficial de Gradle 8.8 y ajustados los metadatos a la familia objetivo de Minecraft y NeoForge.
- Añadidos perfil de jugador persistente, sincronización dirigida y comandos de diagnóstico y recarga.
- Añadida configuración JSON con validación, traducciones en inglés y español y comprobaciones automatizadas de fundamentos.
- Añadidas la documentación de desarrollo y la lista de seguimiento de las 14 fases.
