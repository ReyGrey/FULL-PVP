# RsMenu

Plugin de menús para Paper 1.21.11 que une **ArkMenu 1.0.0** y **CommandPanels 4.1.6** en un solo plugin.

- De **ArkMenu**: editor visual dentro del juego, MiniMessage, copias de seguridad, migración desde DeluxeMenus, formato YAML con `actions` / `left-actions` / `right-actions` y requisitos `clave: valor`.
- De **CommandPanels**: menús de tipo **diálogo** (Minecraft 1.21.6+), formularios de **Bedrock** (Floodgate), condiciones lógicas (`$AND`, `$OR`, `$NOT`, `$HASPERM`...), **datos por jugador** (`[data]`, `%rsmenu_data_x%`), requisitos que cobran (dinero, XP, objetos, datos), relleno `fill`, componentes de objeto (item-model, encantamientos, cuero, pociones, trims, banners, daño), objetos de HeadDatabase / ItemsAdder / Nexo, y acciones `[teleport]`, `[server]`, `[grant]`, `[chat]`, `[session]`, `[stopsound]`.

Cosas nuevas que no tenía ninguno de los dos:
- Importador de **CommandPanels** (ArkMenu lo tenía pendiente) además del de DeluxeMenus.
- El importador de DeluxeMenus ahora convierte shift-clic, clic central, `open_requirement`, `priority`, `hdb-`, `itemsadder-`, `nexo-`, `item_model`, `rgb`, `enchantments`...
- Formulario de Bedrock generado **automáticamente** desde el menú de inventario (`bedrock: auto`); en CommandPanels había que escribir otro panel aparte.
- Códigos de color clásicos (`&a`, `&#RRGGBB`) y MiniMessage a la vez en cualquier texto.
- Datos por jugador guardados por **UUID** (CommandPanels los guardaba por nombre), con guardado asíncrono y escritura atómica.
- Prioridad entre objetos del mismo slot (el de mayor `priority` que cumpla requisitos se muestra).
- Planificadores por jugador/región de Paper (preparado para Folia, pero **no** declarado ni probado en Folia).

## Diseño

Todo el plugin usa el diseño de `modalidades.yml` (repo `ReyGrey/Tareas`): el editor, el diálogo de edición de textos, los mensajes y los menús de ejemplo.

| Elemento | Formato |
|---|---|
| Título | `<dark_gray>  <st>  </st>ʚ Texto <dark_gray>ɞ<st>  </st> ` |
| Botón | `<gradient:#FFBB32:#FFD85A:#FFBB32> Texto </gradient>` (dorado), azul `#68AFFF:#99C9FF` para navegar, rojo `#FF6262:#FF9D9D` para cerrar/borrar, verde `#7EFF62:#9EFF9D` para guardar |
| Lore | cabecera `<dark_gray>  @ Drakion Network `, líneas `<#FFD85A> <st>  </st>ʚ <white>Etiqueta <#FFD85A>valor`, indicaciones `<#7294DE> <st>  </st>ʚ <white>Click para ir` |
| Opción grande | `<#color> <st>  </st>ʚ <white>Menú <gradient…><b>NOMBRE</b></gradient>` + `ℹ Acerca de la opción` |
| Mensajes | `<#7EFF62><b>[!]</b><#9EFF9D>` éxito · `<#FF6262><b>[!]</b><#FF9D9D>` error · `<#FFBB32><b>[!]</b><#FFD85A>` aviso · `<dark_gray>[<#29C9E9>RsMenu<dark_gray>] <white>` información |
| Iconos | cristal amarillo en los laterales, velas para las opciones principales, flecha para volver, puerta de abeto para cerrar, tu cabeza con tu información |
| Sonidos | `block.lever.click` al pulsar, `block.bamboo_wood_trapdoor.close` al abrir |

Los colores, la marca, los símbolos (`ʚ ɞ ℹ`), el cristal y los sonidos se cambian en la sección `design` de `config.yml`. `menus/modalidades.yml` es tu menú original convertido.

## Compilar

```bash
cd RsMenu
mvn package
# -> target/RsMenu-1.0.0.jar
```

Requiere Java 21+. Dependencias opcionales en tiempo de ejecución: PlaceholderAPI, Vault, Floodgate, HeadDatabase, ItemsAdder, Nexo.

## Comandos y permisos

| Comando | Permiso |
|---|---|
| `/rsmenu editor` | `rsmenu.editor` |
| `/rsmenu create <id>` · `edit <id>` · `delete <id>` | `rsmenu.create` · `rsmenu.edit` · `rsmenu.delete` |
| `/rsmenu open <id>` · `preview <id>` | `rsmenu.open.<id>` o `rsmenu.open.*` |
| `/rsmenu open <id> <jugador>` | `rsmenu.open.others` |
| `/rsmenu list` · `reload` | `rsmenu.editor` · `rsmenu.reload` |
| `/rsmenu migrate <deluxemenus\|commandpanels> [ruta]` · `confirm` · `cancel` | `rsmenu.migrate` |
| `/rsmenu data <get\|set\|overwrite\|math\|del\|clear\|list> <jugador> [clave] [valor] [-s]` | `rsmenu.data` |

`rsmenu.admin` (op por defecto) incluye todo. `rsmenu.bypass` salta el permiso y las condiciones de apertura.

## Formato de un menú (`plugins/RsMenu/menus/<id>.yml`)

```yaml
title: '<dark_gray>  <st>  </st>ʚ Mi Menú <dark_gray>ɞ<st>  </st> '   # MiniMessage o &códigos
rows: 3                     # 1-6
inventory-type: HOPPER      # opcional, en lugar de rows
open-command: mimenu
aliases: [mm]
permission: mi.permiso
conditions: "%player_name% $HASPERM vip.menu $OR %player_level% $ATLEAST 30"
open-requirements: ["take-money: 100"]
open-deny-actions: ["[message] <red>Necesitas 100 monedas."]
lock: true                  # bloquea el inventario del jugador mientras está abierto
open-sound: block.note_block.pling
update-ticks: 20            # repinta el menú (placeholders)
open-actions: []
close-actions: []
outside-actions: []         # clic fuera del inventario
bedrock: auto               # auto | off | <id de otro menú>
items:
  fondo:
    slot: fill              # rellena los huecos vacíos
    material: GRAY_STAINED_GLASS_PANE
    hide-tooltip: true
  boton:
    slots: [10, "12-14"]
    priority: 0
    material: DIAMOND_SWORD # o [head] nombre|base64 · [hdb] id · [itemsadder] id · [nexo] id · [mc] id[componentes]
    amount: 1
    name: "<aqua>Espada"
    lore: ["<gray>Línea 1"]
    glow: true
    hide-attributes: true
    custom-model-data: 1001
    item-model: mipack:espada
    tooltip-style: mipack:dorado
    enchantments: ["sharpness 5"]
    leather-color: "255,0,0"
    potion: STRONG_HEALING
    potion-color: "#FF00FF"
    armor-trim: gold coast
    banner: ["RED,stripe_top"]
    damage: 10              # -1 = irrompible
    page: 0                 # 0 = todas las páginas
    conditions: "%world% $EQUALS survival"
    view-requirements: ["permission: kit.ver"]
    click-requirements: ["take-xp: levels 5"]
    requirements-mode: AND  # o OR
    actions: []             # cualquier clic
    left-actions: []
    right-actions: []
    shift-left-actions: []  # vacío = usa left-actions
    shift-right-actions: []
    middle-actions: []
    deny-actions: []        # si fallan los click-requirements
```

### Requisitos (`view-requirements`, `click-requirements`, `open-requirements`)

`permission`, `world`, `gamemode`, `money`, `item: MATERIAL n`, `placeholder: %a% >= 10` (`== != >= <= > < contains`), `xp: levels|points n`, `level: n`, `data: clave n`, `expression: <condición lógica>`. Con `!` delante se niegan (`!permission: x`).

Requisitos que **cobran** si se cumplen: `take-money: n`, `take-xp: levels|points n`, `take-item: MATERIAL n`, `take-data: clave n`.

### Condiciones lógicas

Operadores: `$EQUALS $NOTEQUALS $ATLEAST $ATMOST $GREATER $LESS $CONTAINS $HASPERM`, unidos con `$AND`, `$OR`, `$NOT` y paréntesis. Los espacios separan tokens.

### Acciones

`[player]` `[console]` `[chat]` `[message]`/`[msg]` `[broadcast]` `[title] t;s[;in;stay;out]` `[actionbar]` `[sound] id [vol] [tono]` (o `volume= pitch= category=`) `[stopsound]` `[close]` `[open] id` `[back]`/`[previous]` `[refresh]` `[nextpage]` `[prevpage]` `[give]`/`[giveitem] MAT n` `[takeitem] MAT n` `[givemoney] n` `[takemoney] n` `[delay] ticks` `[teleport] x y z [world=] [yaw=] [pitch=]` `[server] nombre` `[grant] permiso comando` `[session] set|del clave [valor]` `[data] set|overwrite|math|del|clear clave [valor]`.

`[console]` y `[grant]` solo puede añadirlos desde el editor alguien con `rsmenu.admin`, y se pueden desactivar en `config.yml`.

### Placeholders propios

Funcionan sin PlaceholderAPI dentro de RsMenu y, con PlaceholderAPI, en cualquier plugin:
`%rsmenu_data_<clave>%`, `%rsmenu_data_<clave>,<jugador>%`, `%rsmenu_session_<clave>%`, `%rsmenu_random_<min>,<max>%`.
Integrados: `%player_name%`, `%ping%`, `%world%`, `%online%`, `%max_players%`.

## Menús de tipo diálogo

```yaml
type: dialog
title: "<gold>Cambiar apodo"
columns: 2
escapable: true
exit-button: false      # true = el último botón va abajo como botón de salida
items:
  texto:   { slot: 0, type: text, name: "<yellow>Hola", lore: ["<gray>..."] }
  apodo:   { slot: 1, type: input, name: "Apodo", initial: "%player_name%", max-length: 16 }
  ok:
    slot: 2
    type: button          # text | item | input | boolean | range | option | button
    name: "<green>Confirmar"
    actions: ["[message] Tu apodo: %rsmenu_session_apodo%"]
```

El `slot` solo indica el orden. Los valores de `input`, `boolean`, `range` y `option` se guardan al pulsar un botón y se leen con `%rsmenu_session_<id del objeto>%`. Los botones admiten `url`, `clipboard`, `tooltip` y `width`. Los diálogos se editan en YAML; el editor visual es para menús de inventario.

## Migración

1. `/rsmenu migrate commandpanels` (lee `plugins/CommandPanels/panels/`) o `/rsmenu migrate deluxemenus` (lee `plugins/DeluxeMenus/gui_menus/`). Se puede pasar otra ruta dentro del servidor.
2. Revisa el informe en `plugins/RsMenu/migration-reports/`.
3. `/rsmenu migrate confirm`. Los originales no se tocan y se copian a `backups/migration-<fecha>/`.

Limitaciones conocidas del importador de CommandPanels: paneles `floodgate` (se sustituyen por `bedrock: auto`), `animate`, `[itemaction]`, `[mmo]`, `stack`/`damage` con placeholders, `[item]` con `model=`/`custom=`/`source=`, requisitos distintos por tipo de clic y requisitos en `close`/`outside`. Todo aparece en el informe.

## Licencia y origen

RsMenu contiene código derivado de CommandPanels (RockyHawk, GPL-3.0, https://github.com/rockyhawk64/CommandPanels) y de ArkMenu 1.0.0 (ArkStudio), obtenidos descompilando los jars de este repositorio. Por la licencia de CommandPanels, RsMenu se distribuye bajo **GPL-3.0** (ver `LICENSE`).
