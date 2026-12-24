import * as THREE from 'three'
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js'
import { OUTFITS } from './outfits.js'

// The owl, Libravio's mascot, in 3D. scripts/draw-owl.py makes every picture from it, and clips.js its movements; nothing here ships in an app.
// Same shapes and colours as the flat drawing, art/owl/owl.py: 100 drawing units = 1, centre (256, 280), y up.
export const C = { brown: '#8B5A44', dark: '#7A5C2E', cream: '#F4E3C8', eye: '#FFFAF0', ink: '#1E1B16', gold: '#C99A2E', paper: '#FBF7F0', teal: '#1F5F5B' }
export const X = (x) => (x - 256) / 100
export const Y = (y) => (280 - y) / 100
export const R = { x: 1.6, y: 1.7, z: 1.38 } // the body
/** How far forward the body reaches at (x, y). */
export const bodyZ = (x, y) => R.z * Math.sqrt(Math.max(0, 1 - (x / R.x) ** 2 - (y / R.y) ** 2))
export const mat = (color, o = {}) => new THREE.MeshPhysicalMaterial({ color, roughness: 0.55, clearcoat: 0.25, clearcoatRoughness: 0.45, ...o })
/** 0 up to [a], 1 from [b] on, and an even curve in between. */
export const smooth = (a, b, v) => { const t = Math.min(1, Math.max(0, (v - a) / (b - a))); return t * t * (3 - 2 * t) }

export function mesh(geo, m, parent) {
  const o = new THREE.Mesh(geo, m)
  o.castShadow = o.receiveShadow = true
  parent.add(o)
  return o
}

// The body's shape is slow to work out and always the same: kept for the next owl.
let bodyShape
function bodyGeometry() {
  if (bodyShape) return bodyShape
  const g = new THREE.SphereGeometry(1, 640, 420)
  g.rotateY(-Math.PI / 2)
  const p = g.attributes.position
  const col = new Float32Array(p.count * 3)
  const brown = new THREE.Color('#7f4f3a'), cream = new THREE.Color(C.cream), c = new THREE.Color()
  for (let i = 0; i < p.count; i++) {
    const nx = p.getX(i), ny = p.getY(i), nz = p.getZ(i)
    const x = nx * R.x, y = ny * R.y
    // The belly: the drawing's cream circle, on the front only, and a little puffed up.
    const d = Math.hypot(x, y - Y(340))
    const front = nz > 0 ? 1 : 0
    const puff = front * (1 - smooth(0.86, 1.0, d)) * 0.07
    c.copy(brown).lerp(cream, front * (1 - smooth(0.955, 0.985, d)))
    col.set([c.r, c.g, c.b], i * 3)
    p.setXYZ(i, x + nx * puff, y + ny * puff, nz * (R.z + puff))
  }
  g.setAttribute('color', new THREE.BufferAttribute(col, 3))
  g.computeVertexNormals()
  return (bodyShape = g)
}

function body(owl) {
  mesh(bodyGeometry(), mat('#ffffff', { vertexColors: true, roughness: 0.62, sheen: 0.15, sheenRoughness: 0.6, sheenColor: new THREE.Color('#f4e3c8') }), owl)
}

function ear(head, owl, side) {
  // A soft cone: a rounded tip, widening into the head.
  const pts = []
  for (let i = 60; i >= 0; i--) { const t = (i / 60) ** 2; pts.push(new THREE.Vector2(0.56 * Math.pow(t, 0.62), 1.12 * (1 - t))) }
  const e = mesh(new THREE.LatheGeometry(pts, 48), mat('#4a3518', { roughness: 0.75, clearcoat: 0.1 }), head)
  e.scale.z = 0.7
  e.position.set(side * 0.74, 0.83, 0.1)
  e.rotation.z = -side * 0.12
  owl.userData.ears.push({ mesh: e, side, z: e.rotation.z })
}

function eye(head, owl, x) {
  const g = new THREE.Group()
  const px = X(x), py = Y(228)
  g.position.set(px, py, bodyZ(px, py) - 0.02)
  g.rotation.set(-0.1, Math.sign(px) * 0.16, 0)
  head.add(g)
  const white = mesh(new THREE.SphereGeometry(0.56, 64, 48), mat(C.eye, { roughness: 0.2, clearcoat: 0.8, clearcoatRoughness: 0.1 }), g)
  white.scale.z = 0.36
  const rim = mesh(new THREE.TorusGeometry(0.58, 0.066, 32, 96), mat(C.ink, { roughness: 0.25, clearcoat: 1, clearcoatRoughness: 0.12 }), g)
  rim.position.z = 0.13
  // The glasses' arm, back along the head.
  const side = Math.sign(px)
  const curve = new THREE.CatmullRomCurve3([[0.6, 0.06, 0.08], [0.76, 0.08, -0.32], [0.98, 0.09, -0.7], [1.03, 0.06, -1.15]].map(([a, b, c]) => new THREE.Vector3(side * a, b, c)))
  owl.userData.arms.push(mesh(new THREE.TubeGeometry(curve, 40, 0.042, 16), mat(C.ink, { roughness: 0.3, clearcoat: 1 }), g))
  owl.userData.glasses.push(rim)
  const pupil = mesh(new THREE.SphereGeometry(0.235, 48, 32), mat(C.ink, { roughness: 0.08, clearcoat: 1, clearcoatRoughness: 0.03 }), g)
  pupil.scale.z = 0.45
  pupil.position.set(0.08, -0.08, 0.155)
  const shine = mesh(new THREE.SphereGeometry(0.07, 24, 16), new THREE.MeshBasicMaterial({ color: '#ffffff' }), g)
  shine.scale.z = 0.4
  shine.position.set(0.155, 0.01, 0.245)
  shine.castShadow = false
  // Eyelids: two half shells waiting behind the eye; a blink turns them to the front, where their edges meet.
  const lids = [1, -1].map((up) => {
    const flat = new THREE.Group()
    flat.scale.z = 0.54
    g.add(flat)
    const lid = new THREE.Group()
    flat.add(lid)
    mesh(new THREE.SphereGeometry(0.565, 64, 32, 0, Math.PI * 2, up > 0 ? 0 : Math.PI / 2, Math.PI / 2), mat('#7f4f3a', { roughness: 0.62 }), lid)
    if (up > 0) mesh(new THREE.TorusGeometry(0.566, 0.022, 12, 96), mat(C.ink, { roughness: 0.4 }), lid).rotation.x = Math.PI / 2
    return { lid, up }
  })
  owl.userData.eyes.push({ group: g, lids, look: [pupil, shine], at: [pupil.position.clone(), shine.position.clone()] })
}

export const rad = THREE.MathUtils.degToRad

/** Puts the owl in a pose: turned, tilted, [lift]ed off the ground, [squash]ed (1 = as it is), [shut] eyes 0 to 1. */
export function pose(owl, { yaw = 0, tilt = 0, nod = 0, lift = 0, squash = 1, shut = 0, look = 0, ears = 0 }) {
  owl.rotation.set(rad(nod), rad(yaw), rad(tilt))
  const wide = 1 / Math.sqrt(squash)
  owl.scale.set(wide, squash, wide)
  owl.position.y = lift - R.y * (1 - squash)
  for (const e of owl.userData.ears) e.mesh.rotation.z = e.z - e.side * rad(ears)
  for (const e of owl.userData.eyes) {
    // Open, both lids are behind the eye (-90 degrees); shut, they meet a little below its middle.
    for (const { lid, up } of e.lids) lid.rotation.x = up > 0 ? rad(-90 + 112 * shut) : rad(90 - 68 * shut)
    e.look.forEach((o, i) => { o.position.x = e.at[i].x + look * 0.07 })
  }
}

// The book's right-hand page seen from its foot, from the spine to the outer edge; the left one mirrors it.
const PAGE = [[0, 0.1], [0.14, 0.34], [0.6, 0.3], [1.27, 0.17]]
const PAGE_LONG = 0.94

/** The page that turns: a sheet as large as the book's own, hidden until [turnPage]. */
function loosePage(g) {
  const sheet = mesh(new THREE.PlaneGeometry(1, PAGE_LONG, 32, 1), mat(C.paper, { roughness: 0.85, clearcoat: 0, side: THREE.DoubleSide }), g)
  sheet.geometry.rotateX(-Math.PI / 2)
  sheet.visible = false
  return sheet
}

/** Turns a page of the reading owl's book: [t] from 0, flat on the right, to 1, flat on the left; null hides it. */
export function turnPage(root, t) {
  const sheet = root.userData.page
  sheet.visible = t !== null
  if (t === null) return
  const p = sheet.geometry.attributes.position
  const n = sheet.geometry.parameters.widthSegments
  const flat = new THREE.CubicBezierCurve(...PAGE.map(([x, y]) => new THREE.Vector2(x, y))).getSpacedPoints(n)
  let x = 0, y = PAGE[0][1] + 0.02
  for (let i = 0; i <= n; i++) {
    if (i > 0) {
      const step = flat[i].clone().sub(flat[i - 1])
      const right = Math.atan2(step.y, step.x)
      // The outer edge is behind the spine, most of all halfway: that bends the page.
      const s = Math.min(1, Math.max(0, t + 0.2 * Math.sin(Math.PI * t) * (1 - 2 * i / n)))
      const angle = right + (Math.PI - 2 * right) * s
      x += step.length() * Math.cos(angle)
      y += step.length() * Math.sin(angle)
    }
    for (const row of [0, n + 1]) p.setXY(row + i, x, y)
  }
  p.needsUpdate = true
  sheet.geometry.computeVertexNormals()
}

/** The open book the reading owl holds: covers, and two blocks of curved pages, tilted to face the reader. */
function book(parent) {
  const g = new THREE.Group()
  const along = (shape, long, m, bevel) => {
    const geo = new THREE.ExtrudeGeometry(shape, { depth: long, curveSegments: 40, bevelEnabled: bevel > 0, bevelSize: bevel, bevelThickness: bevel, bevelSegments: 4 })
    geo.translate(0, 0, -long / 2)
    return mesh(geo, m, g)
  }
  for (const side of [-1, 1]) {
    // Seen from the page's foot: the pages rise from the spine, then fall to the outer edge.
    const pages = new THREE.Shape()
    pages.moveTo(0, 0)
    pages.lineTo(...PAGE[0])
    pages.bezierCurveTo(...PAGE.slice(1).flatMap(([x, y]) => [side * x, y]))
    pages.lineTo(side * 1.29, 0.04)
    pages.lineTo(0, 0)
    along(pages, PAGE_LONG, mat(side < 0 ? C.paper : '#F1EBE1', { roughness: 0.85, clearcoat: 0 }), 0.012)
    const cover = new THREE.Shape()
    cover.moveTo(0, -0.07)
    cover.lineTo(side * 1.38, -0.02)
    cover.lineTo(side * 1.38, 0.04)
    cover.lineTo(0, 0)
    along(cover, 1.08, mat('#1f4a3f', { roughness: 0.6, clearcoat: 0.1 }), 0.02)
  }
  g.position.set(0, Y(406), 1.7)
  g.rotation.x = rad(44)
  g.scale.setScalar(0.95)
  parent.add(g)
  return loosePage(g)
}

/** A wing, from the shoulder down to the book's edge. */
function wing(owl, side) {
  const w = mesh(new THREE.SphereGeometry(1, 64, 48), mat('#6f4431', { roughness: 0.65, clearcoat: 0.1 }), owl)
  w.scale.set(0.3, 0.78, 0.42)
  w.position.set(side * 1.42, -0.72, 0.86)
  w.rotation.set(-0.75, 0, side * 0.12)
}

/**
 * The owl, plain or dressed in [outfit]; the [reading] owl is a little smaller and holds its book. What it wears on
 * its head is part of the head; what floats beside it is not part of the owl, so it stays still when the owl moves.
 */
export function makeOwl({ reading = false, outfit = null } = {}) {
  const root = new THREE.Group()
  const place = new THREE.Group()
  const owl = new THREE.Group()
  const head = new THREE.Group()
  root.add(place)
  place.add(owl)
  owl.add(head)
  // The parts an outfit may hide or colour: its ears under a hat, its glasses behind a mask.
  owl.userData = { ears: [], eyes: [], glasses: [], arms: [] }
  root.userData.owl = owl
  body(owl)
  ear(head, owl, -1); ear(head, owl, 1)
  eye(head, owl, 196); eye(head, owl, 316)
  const z = bodyZ(0, Y(228))
  const bridge = new THREE.CatmullRomCurve3([[-0.1, 0.05, 0.1], [0, 0.1, 0.17], [0.1, 0.05, 0.1]].map(([a, b, c]) => new THREE.Vector3(a, Y(228) + b, z + c)))
  owl.userData.glasses.push(mesh(new THREE.TubeGeometry(bridge, 24, 0.05, 20), mat(C.ink, { roughness: 0.25, clearcoat: 1 }), head))
  // The beak: rounded, pointing out and down.
  const pts = []
  for (let i = 40; i >= 0; i--) { const t = (i / 40) ** 2; pts.push(new THREE.Vector2(0.22 * Math.pow(t, 0.56), 0.42 * (1 - t))) }
  const beak = mesh(new THREE.LatheGeometry(pts, 40), mat(C.gold, { roughness: 0.35, clearcoat: 0.6 }), head)
  beak.position.set(0, Y(287), bodyZ(0, Y(287)))
  beak.rotation.x = Math.PI * 0.76
  owl.userData.beak = beak
  if (reading) {
    // As READING_OWL in owl.py: at 0.9 of its size, its centre at y 262.
    place.scale.setScalar(0.9)
    place.position.y = Y(262)
    wing(owl, -1); wing(owl, 1)
    root.userData.page = book(root)
  }
  if (outfit) {
    const wears = OUTFITS[outfit]
    if (!wears) throw new Error(`no outfit called ${outfit}`)
    wears.head?.(head, owl.userData)
    if (reading && wears.reading) wears.reading(owl)
    else wears.body?.(owl)
    if (wears.beside) {
      const beside = new THREE.Group()
      place.add(beside)
      wears.beside(beside)
      // The reading owl's wings and book take more room: what stands beside it moves out.
      if (reading) for (const o of beside.children) o.position.x += Math.sign(o.position.x) * 0.24
    }
  }
  pose(owl, {})
  return root
}

let renderer, environment
function stage(size) {
  if (!renderer) {
    renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true })
    renderer.setPixelRatio(1)
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = THREE.PCFSoftShadowMap
    renderer.toneMapping = THREE.NeutralToneMapping
    renderer.toneMappingExposure = 1.08
    environment = new THREE.PMREMGenerator(renderer).fromScene(new RoomEnvironment(), 0.04).texture
  }
  renderer.setSize(size, size, false)
  const scene = new THREE.Scene()
  scene.environment = environment
  scene.environmentIntensity = 0.7
  const key = new THREE.DirectionalLight('#fff3e2', 2.4)
  key.position.set(-3.2, 5, 6)
  key.castShadow = true
  key.shadow.mapSize.set(1024, 1024)
  key.shadow.radius = 5
  key.shadow.bias = -0.0008
  key.shadow.normalBias = 0.05
  key.shadow.intensity = 0.7
  Object.assign(key.shadow.camera, { left: -3, right: 3, top: 3, bottom: -3 })
  const rim = new THREE.DirectionalLight('#bfe6ff', 1.6)
  rim.position.set(4, 3, -4)
  scene.add(key, rim)
  const camera = new THREE.PerspectiveCamera(22, 1, 0.1, 50)
  camera.position.set(0, VIEW.y, VIEW.dist)
  camera.lookAt(0, VIEW.y, 0)
  return { scene, camera, key }
}

// The picture's frame: the drawing's 512 units, and a little more, because what is in front looks larger.
const VIEW = { y: 0.24, dist: 13.9 }

/** Where the owl is in a drawn picture, in shares of its size: its centre, its reach from there, its gap to the border in px. */
export function measure(g, size, cx = 0.5, cy = 0.5) {
  const { data } = g.getImageData(0, 0, size, size)
  let left = size, right = -1, top = size, bottom = -1, reach = 0
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    if (data[(y * size + x) * 4 + 3] < 8) continue
    left = Math.min(left, x); right = Math.max(right, x); top = Math.min(top, y); bottom = Math.max(bottom, y)
    reach = Math.max(reach, Math.hypot(x + 0.5 - cx * size, y + 0.5 - cy * size))
  }
  return {
    cx: (left + right + 1) / 2 / size, cy: (top + bottom + 1) / 2 / size, reach: reach / size,
    edge: Math.min(left, top, size - 1 - right, size - 1 - bottom),
  }
}

// How far the owl reaches from the icon's centre: a little inside what launchers may crop (pictures.py, SAFE_REACH).
const ICON_REACH = { adaptive: 32 / 108, maskable: 0.388 }

/** An owl on its stage: [draw] draws it as it is now on the canvas behind [g], [size] px wide. [close] when done. */
export function show({ owl, outfit, size }) {
  const { scene, camera, key } = stage(size * 2)
  const model = makeOwl({ reading: owl === 'reading', outfit })
  scene.add(model)
  const out = document.createElement('canvas')
  out.width = out.height = size
  const g = out.getContext('2d', { willReadFrequently: true })
  g.imageSmoothingQuality = 'high'
  const draw = () => {
    renderer.render(scene, camera)
    g.clearRect(0, 0, size, size)
    g.drawImage(renderer.domElement, 0, 0, size, size)
  }
  const close = () => {
    model.traverse((o) => { if (o.geometry !== bodyShape) o.geometry?.dispose(); o.material?.dispose() })
    key.shadow.map?.dispose()
  }
  return { model, camera, g, draw, close }
}

/** The canvas behind [g] as a WebP file. */
export const webp = (g, quality) => new Promise((done) => g.canvas.toBlob(done, 'image/webp', quality))

/** One picture (pictures.py says what each field means): its bytes, and where the owl is in it. */
export async function picture({ owl, outfit, size, kind }) {
  const { camera, g, draw, close } = show({ owl, outfit, size })
  draw()
  let at = measure(g, size)
  if (kind !== 'clear') {
    // Icons: the owl in the middle, as large as its place allows.
    const { cx, cy } = at
    camera.zoom = kind === 'teal' ? 1.09 : ICON_REACH[kind] / measure(g, size, cx, cy).reach
    const s = size * 2
    camera.setViewOffset(s, s, (cx - 0.5) * s * camera.zoom, (cy - 0.5) * s * camera.zoom, s, s)
    camera.updateProjectionMatrix()
    draw()
    at = measure(g, size)
  }
  close()
  const where = { reach: at.reach, edge: at.edge }
  if (kind === 'clear' || kind === 'adaptive') return { blob: await webp(g, 0.92), ...where }
  g.globalCompositeOperation = 'destination-over'
  g.fillStyle = C.teal
  g.fillRect(0, 0, size, size)
  const { data } = g.getImageData(0, 0, size, size)
  const rgb = new Uint8Array(size * size * 3)
  for (let i = 0; i < size * size; i++) rgb.set(data.subarray(i * 4, i * 4 + 3), i * 3)
  return { blob: new Blob([rgb]), ...where }
}
