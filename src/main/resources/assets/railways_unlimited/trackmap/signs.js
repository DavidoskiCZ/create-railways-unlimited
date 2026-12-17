// Railways Unlimited: speed signs on Create Track Map's map. Added to the end of the map's own script (its map, lmgr
// and xz are at hand); RU_LANG (texts by language) and RU_PLATES (condition plates as images) are given.
//
// The browser keeps the signs and the weather and time of day of each world, and works out what each sign says now
// itself. The signs come the same way as the map's signals, in its signal stream ("railwaysUnlimitedSigns" in each
// message, which the server sends also when only the signs changed), and are drawn with them. The weather and time
// of day come in the map's train messages ("railwaysUnlimitedSigns": "<signs token>|<dim>=<flags>;..."); when none
// came for 30 s the train data is asked for once. A sign at the point of a signal is drawn under the signal's icon
// (the map's own), not over it.

const ruLang = (() => {
  for (const language of navigator.languages || [navigator.language || "en"]) {
    const code = language.toLowerCase()
    if (code.startsWith("cs")) return RU_LANG.cs_cz
    if (code.startsWith("en")) return RU_LANG.en_us
  }
  return RU_LANG.en_us
})()

const ruText = (key, ...args) => {
  let text = ruLang[key] || RU_LANG.en_us[key] || key
  args.forEach((arg) => (text = text.replace("%s", arg)))
  return text
}

// sizes in pixels of the drawn sign: a board for each of its first rules, a plate under one with a condition, and
// beside the last board drawn "+N" for the rules left out (they are in the hover text)
const BOARD_W = 14, BOARD_H = 10, PLATE_H = 7, GAP = 1, MAX_H = 30, MAX_BOARDS = 2, MORE_W = 12
// zoom from which the whole sign is drawn (the map's zoom 0 is a pixel a block, each more doubles it); below a
// small square, smaller still further out
const FULL_ZOOM = 2, SQUARE_ZOOM = 1

map.createPane("ruSigns")
map.getPane("ruSigns").style.zIndex = 650

const style = document.createElement("style")
style.textContent =
  ".ru-sign-icon { background: none; border: none }" +
  ".ru-sign-icon svg { display: block; overflow: visible }" +
  ".ru-sign-square { box-sizing: border-box; width: 100%; height: 100%; background: #f5c518;" +
  " border: 1px solid #222 }" +
  ".ru-sign-tip { font-size: 12px; line-height: 1.35 }" +
  ".ru-sign-tip .ru-head { font-weight: bold }" +
  ".ru-sign-tip .ru-part { margin-top: 3px; color: #666 }"
document.head.appendChild(style)

// our layer, switched on and off with the map's own ones, one group per world
const ruOverlay = L.layerGroup([]).addTo(map)
ruOverlay.name = "ruSigns"
lmgr.contentLayers.ruSigns = ruOverlay
lmgr.layerConfigs.ruSigns = { minZoom: -Infinity, maxZoom: Infinity }
const ruDimension = lmgr.dimension.bind(lmgr)
lmgr.dimension = (name) => {
  const layers = ruDimension(name)
  if (!layers.ruSigns) {
    layers.ruSigns = L.layerGroup([])
    if (lmgr.currentDimension === name && map.hasLayer(ruOverlay)) map.addLayer(layers.ruSigns)
  }
  return layers
}
const ruLayerConfig = lmgr.setLayerConfig.bind(lmgr)
lmgr.setLayerConfig = (cfg) => {
  ruLayerConfig(cfg)
  lmgr.control.addOverlay(ruOverlay, ruText("layer"))
}

let ruSigns = []
// the map's signals (where their icons stand), from its signal data and stream
let ruSignals = []
let ruWorldText = null
let ruWorld = {}
let ruLastSeen = 0
let ruZoomLevel = null

// what a sign's rules say to a train now: the first rule with a condition that holds, else the first for always
const ruDecide = (rules, flags, passenger, diverging) => {
  let always = null
  for (const rule of rules) {
    if (rule.c === "ALWAYS") {
      if (!always) always = rule
      continue
    }
    const holds = {
      RAIN: flags.includes("r"),
      THUNDER: flags.includes("t"),
      DAY: !flags.includes("n"),
      NIGHT: flags.includes("n"),
      PASSENGER: passenger,
      FREIGHT: !passenger,
      DIVERGING: diverging,
    }[rule.c]
    if (holds) return rule
  }
  return always
}

const ruSays = (rule) =>
  !rule ? ruText("nothing") : rule.s === undefined ? ruText("cancel") : ruText("kmh", rule.s)

// what the sign says now, by kind of train: one line when all hear the same, else only the kinds that differ
const ruNowLines = (sign) => {
  const flags = ruWorld[sign.d] || ""
  const say = (passenger, diverging) => ruSays(ruDecide(sign.r, flags, passenger, diverging))
  const ps = say(true, false), pd = say(true, true), fs = say(false, false), fd = say(false, true)
  if (ps === pd && pd === fs && fs === fd) return [[ruText("all"), ps]]
  if (ps === pd && fs === fd) return [[ruText("passenger"), ps], [ruText("freight"), fs]]
  if (ps === fs && pd === fd) return [[ruText("straight"), ps], [ruText("diverging"), pd]]
  return [
    [ruText("passenger") + ", " + ruText("straight"), ps],
    [ruText("passenger") + ", " + ruText("diverging"), pd],
    [ruText("freight") + ", " + ruText("straight"), fs],
    [ruText("freight") + ", " + ruText("diverging"), fd],
  ]
}

const ruArrow = (dx, dz) => {
  const arrows = ["→", "↘", "↓", "↙", "←", "↖", "↑", "↗"]
  const angle = Math.atan2(dz, dx)
  return arrows[(Math.round(angle / (Math.PI / 4)) + 8) % 8]
}

const ruTooltip = (sign) => {
  const line = ([what, says]) => `<div>${what}: <b>${says}</b></div>`
  const rules = sign.r.length
    ? sign.r.map((rule) => line([ruText("condition." + rule.c.toLowerCase()), ruSays(rule)])).join("")
    : `<div>${ruText("no_rules")}</div>`
  return (
    `<div class="ru-head">${ruText("title")}, ${ruText("direction", ruArrow(sign.dx, sign.dz))}</div>` +
    `<div class="ru-part">${ruText("now")}</div>${ruNowLines(sign).map(line).join("")}` +
    `<div class="ru-part">${ruText("rules")}</div>${rules}`
  )
}

// the sign as it stands in the world (its first MAX_BOARDS rules), at most MAX_H high
const ruSignSvg = (sign) => {
  const parts = []
  let y = 0
  const rules = sign.r.length ? sign.r.slice(0, MAX_BOARDS) : [null]
  const more = sign.r.length - rules.length
  rules.forEach((rule, index) => {
    parts.push(`<rect x="0.5" y="${y + 0.5}" width="${BOARD_W - 1}" height="${BOARD_H - 1}" fill="#f5c518"` +
      ` stroke="#222" stroke-width="1"/>`)
    if (rule && rule.s !== undefined) {
      const text = String(rule.s)
      const size = text.length > 2 ? 6.8 : 8.5
      parts.push(`<text x="${BOARD_W / 2}" y="${y + BOARD_H / 2 + size * 0.36}" font-size="${size}"` +
        ` font-family="Arial, Helvetica, sans-serif" font-weight="bold" text-anchor="middle" fill="#111">` +
        `${text}</text>`)
    } else if (rule) {
      parts.push(`<line x1="3.5" y1="${y + BOARD_H - 2.5}" x2="${BOARD_W - 3.5}" y2="${y + 2.5}" stroke="#111"` +
        ` stroke-width="2"/>`)
    }
    if (more > 0 && index === rules.length - 1) {
      parts.push(`<rect x="${BOARD_W + 1}" y="${y + 1}" width="${MORE_W - 1}" height="${BOARD_H - 2}" rx="2"` +
        ` fill="#222"/><text x="${BOARD_W + 0.5 + MORE_W / 2}" y="${y + BOARD_H / 2 + 2.3}" font-size="6.5"` +
        ` font-family="Arial, Helvetica, sans-serif" font-weight="bold" text-anchor="middle" fill="#fff">` +
        `+${more}</text>`)
    }
    y += BOARD_H
    const plate = rule && RU_PLATES[rule.c]
    if (plate) {
      parts.push(`<image href="${plate}" x="0" y="${y}" width="${BOARD_W}" height="${PLATE_H}"` +
        ` preserveAspectRatio="none" style="image-rendering: pixelated"/>`)
      y += PLATE_H
    }
    y += GAP
  })
  const height = y - GAP
  const scale = Math.min(1, MAX_H / height)
  const width = BOARD_W + (more > 0 ? MORE_W : 0)
  const w = width * scale, h = height * scale
  return {
    html: `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"` +
      ` viewBox="0 0 ${width} ${height}">${parts.join("")}</svg>`,
    w,
    h,
  }
}

// beside the track on the side the sign stands, a few pixels away from it
const ruIcon = (sign, zoom) => {
  const drawn = zoom >= FULL_ZOOM
    ? ruSignSvg(sign)
    : { html: '<div class="ru-sign-square"></div>', w: zoom >= SQUARE_ZOOM ? 6 : 4, h: zoom >= SQUARE_ZOOM ? 6 : 4 }
  let nx = sign.sx - sign.x, nz = sign.sz - sign.z
  let length = Math.hypot(nx, nz)
  if (length < 0.3) {
    // the sign is on the track itself: to the right of the way it faces
    nx = -sign.dz
    nz = sign.dx
    length = Math.hypot(nx, nz) || 1
  }
  nx /= length
  nz /= length
  const under = ruUnderSignal(sign, nx, nz, drawn)
  if (under) {
    return L.divIcon({
      html: drawn.html,
      className: "ru-sign-icon",
      iconSize: [drawn.w, drawn.h],
      iconAnchor: [drawn.w / 2 - under.x, drawn.h / 2 - under.y],
    })
  }
  const away = (zoom >= FULL_ZOOM ? 4 : 2) + Math.abs(nx) * drawn.w / 2 + Math.abs(nz) * drawn.h / 2
  return L.divIcon({
    html: drawn.html,
    className: "ru-sign-icon",
    iconSize: [drawn.w, drawn.h],
    iconAnchor: [drawn.w / 2 - nx * away, drawn.h / 2 - nz * away],
  })
}

// the map draws a signal's icon (10 x 16 pixels) standing on the signal's point, rotated by its angle, 4 pixels to
// the side of it ("signals_on" in its config: right or left): where a sign on that side of the same point goes
// instead, centred under that icon, or null when no signal icon is there
const RU_SIGNAL_SIDE = 4, RU_SIGNAL_W = 10, RU_SIGNAL_GAP = 2
const ruUnderSignal = (sign, nx, nz, drawn) => {
  const side = typeof leftSide !== "undefined" && leftSide ? -1 : 1
  for (const sig of ruSignals) {
    if (sig.dimension !== sign.d || !sig.location) continue
    if (Math.hypot(sig.location.x - sign.x, sig.location.z - sign.z) > 0.75) continue
    for (const face of [sig.forward, sig.reverse]) {
      if (!face) continue
      const a = (face.angle * Math.PI) / 180
      // on the screen: "up" of the icon and the side it stands on (x right, y down, as x and z of the world)
      const ux = Math.sin(a), uy = -Math.cos(a)
      const sx = side * Math.cos(a), sy = side * Math.sin(a)
      if (sx * nx + sy * nz < 0.5) continue
      const across = RU_SIGNAL_SIDE + RU_SIGNAL_W / 2
      const along = RU_SIGNAL_GAP + (Math.abs(ux) * drawn.w + Math.abs(uy) * drawn.h) / 2
      return { x: sx * across - ux * along, y: sy * across - uy * along }
    }
  }
  return null
}

const ruLevel = (zoom) => (zoom >= FULL_ZOOM ? 2 : zoom >= SQUARE_ZOOM ? 1 : 0)

const ruDraw = () => {
  Object.values(lmgr.actualLayers).forEach((layers) => layers.ruSigns && layers.ruSigns.clearLayers())
  const zoom = map.getZoom()
  ruZoomLevel = ruLevel(zoom)
  ruSigns.forEach((sign) => {
    L.marker(xz(sign.x, sign.z), { icon: ruIcon(sign, zoom), pane: "ruSigns", keyboard: false })
      .bindTooltip(() => ruTooltip(sign), { className: "ru-sign-tip", direction: "top", opacity: 0.95 })
      .addTo(lmgr.layer(sign.d, "ruSigns"))
  })
}

map.on("zoomend", () => {
  if (ruLevel(map.getZoom()) !== ruZoomLevel) ruDraw()
})

const ruToken = (text) => {
  ruLastSeen = Date.now()
  const bar = text.indexOf("|")
  if (bar < 0) return
  const worldText = text.slice(bar + 1)
  if (worldText !== ruWorldText) {
    ruWorldText = worldText
    ruWorld = {}
    worldText.split(";").forEach((part) => {
      const at = part.lastIndexOf("=")
      if (at > 0) ruWorld[part.slice(0, at)] = part.slice(at + 1)
    })
  }
  // a change of weather or time needs nothing drawn anew: what the signs say is worked out on hover
}

// where the map's signal icons stand: when they move (a signal placed, broken), the signs are drawn again
let ruSignalsKey = ""
const ruSignalsSeen = (signals) => {
  ruSignals = signals
  ruSignalsKey = signals.map((sig) => [sig.dimension, sig.location && sig.location.x, sig.location && sig.location.z,
    sig.forward && sig.forward.angle, sig.reverse && sig.reverse.angle].join(",")).join(";")
}

// the map's signal data (a stream message or api/signals): the signs and signals in it, drawn when either moved
let ruSignsText = null
const ruSignalData = (data) => {
  if (!data) return
  const signsText = Array.isArray(data.railwaysUnlimitedSigns) ? JSON.stringify(data.railwaysUnlimitedSigns) : null
  const signalsBefore = ruSignalsKey
  if (Array.isArray(data.signals)) ruSignalsSeen(data.signals)
  let changed = ruSignalsKey !== signalsBefore
  if (signsText !== null && signsText !== ruSignsText) {
    ruSignsText = signsText
    ruSigns = data.railwaysUnlimitedSigns
    changed = true
  }
  if (changed) ruDraw()
}

let ruAsking = false
setInterval(() => {
  const data = window.railwaysUnlimitedData
  if (data && data.trainStatusStream && !data.railwaysUnlimitedSignsHooked) {
    data.trainStatusStream.addEventListener("message", (e) => {
      const found = /"railwaysUnlimitedSigns":"([^"]*)"/.exec(e.data)
      if (found) ruToken(found[1])
    })
    data.signalStatusStream.addEventListener("message", (e) => {
      try {
        ruSignalData(JSON.parse(e.data))
      } catch (err) {}
    })
    data.railwaysUnlimitedSignsHooked = true
    // the stream's first message may have come before we listened
    fetch("api/signals")
      .then((resp) => resp.json())
      .then((signalData) => {
        if (ruSignsText === null) ruSignalData(signalData)
      })
      .catch(() => {})
  }
  if (ruAsking || Date.now() - ruLastSeen < 30000) return
  ruAsking = true
  fetch("api/trains")
    .then((resp) => (resp.ok ? resp.text() : Promise.reject()))
    .then((text) => {
      const found = /"railwaysUnlimitedSigns":"([^"]*)"/.exec(text)
      if (found) ruToken(found[1])
      else ruLastSeen = Date.now()
    })
    .catch(() => (ruLastSeen = Date.now()))
    .finally(() => (ruAsking = false))
}, 1000)
