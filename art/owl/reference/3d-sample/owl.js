import * as THREE from 'three'
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'

// Same shapes and colours as art/owl/owl.py: 100 drawing units = 1, centre (256, 280), y up.
const C = { brown: '#8B5A44', dark: '#7A5C2E', cream: '#F4E3C8', eye: '#FFFAF0', ink: '#1E1B16', gold: '#C99A2E' }
const X = (x) => (x - 256) / 100
const Y = (y) => (280 - y) / 100
const R = { x: 1.6, y: 1.7, z: 1.38 } // the body
const bodyZ = (x, y) => R.z * Math.sqrt(Math.max(0, 1 - (x / R.x) ** 2 - (y / R.y) ** 2))
const mat = (color, o = {}) => new THREE.MeshPhysicalMaterial({ color, roughness: 0.55, clearcoat: 0.25, clearcoatRoughness: 0.45, ...o })
const smooth = (a, b, v) => { const t = Math.min(1, Math.max(0, (v - a) / (b - a))); return t * t * (3 - 2 * t) }

function mesh(geo, m, parent) {
  const o = new THREE.Mesh(geo, m)
  o.castShadow = o.receiveShadow = true
  parent.add(o)
  return o
}

function body(owl) {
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
  mesh(g, mat('#ffffff', { vertexColors: true, roughness: 0.62, sheen: 0.15, sheenRoughness: 0.6, sheenColor: new THREE.Color('#f4e3c8') }), owl)
}

function ear(owl, side) {
  // A soft cone: a rounded tip, widening into the head.
  const pts = []
  for (let i = 60; i >= 0; i--) { const t = (i / 60) ** 2; pts.push(new THREE.Vector2(0.56 * Math.pow(t, 0.62), 1.12 * (1 - t))) }
  const e = mesh(new THREE.LatheGeometry(pts, 48), mat('#4a3518', { roughness: 0.75, clearcoat: 0.1 }), owl)
  e.scale.z = 0.7
  e.position.set(side * 0.74, 0.83, 0.1)
  e.rotation.z = -side * 0.12
  owl.userData.ears.push({ mesh: e, side, z: e.rotation.z })
}

function eye(owl, x) {
  const g = new THREE.Group()
  const px = X(x), py = Y(228)
  g.position.set(px, py, bodyZ(px, py) - 0.02)
  g.rotation.set(-0.1, Math.sign(px) * 0.16, 0)
  owl.add(g)
  const white = mesh(new THREE.SphereGeometry(0.56, 64, 48), mat(C.eye, { roughness: 0.2, clearcoat: 0.8, clearcoatRoughness: 0.1 }), g)
  white.scale.z = 0.36
  mesh(new THREE.TorusGeometry(0.58, 0.066, 32, 96), mat(C.ink, { roughness: 0.25, clearcoat: 1, clearcoatRoughness: 0.12 }), g).position.z = 0.13
  // The glasses' arm, back along the head.
  const side = Math.sign(px)
  const curve = new THREE.CatmullRomCurve3([[0.6, 0.06, 0.08], [0.76, 0.08, -0.32], [0.98, 0.09, -0.7], [1.03, 0.06, -1.15]].map(([a, b, c]) => new THREE.Vector3(side * a, b, c)))
  mesh(new THREE.TubeGeometry(curve, 40, 0.042, 16), mat(C.ink, { roughness: 0.3, clearcoat: 1 }), g)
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
  owl.userData.eyes.push({ lids, look: [pupil, shine], at: [pupil.position.clone(), shine.position.clone()] })
}

const rad = THREE.MathUtils.degToRad

/** Puts the owl in a pose: turned, tilted, [lift]ed off the ground, [squash]ed (1 = as it is), [shut] eyes 0 to 1. */
function pose(owl, { yaw = 0, tilt = 0, nod = 0, lift = 0, squash = 1, shut = 0, look = 0, ears = 0 }) {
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

export function makeOwl() {
  const owl = new THREE.Group()
  owl.userData = { ears: [], eyes: [] }
  body(owl)
  ear(owl, -1); ear(owl, 1)
  eye(owl, 196); eye(owl, 316)
  const z = bodyZ(0, Y(228))
  const bridge = new THREE.CatmullRomCurve3([[-0.1, 0.05, 0.1], [0, 0.1, 0.17], [0.1, 0.05, 0.1]].map(([a, b, c]) => new THREE.Vector3(a, Y(228) + b, z + c)))
  mesh(new THREE.TubeGeometry(bridge, 24, 0.05, 20), mat(C.ink, { roughness: 0.25, clearcoat: 1 }), owl)
  // The beak: rounded, pointing out and down.
  const pts = []
  for (let i = 40; i >= 0; i--) { const t = (i / 40) ** 2; pts.push(new THREE.Vector2(0.22 * Math.pow(t, 0.56), 0.42 * (1 - t))) }
  const beak = mesh(new THREE.LatheGeometry(pts, 40), mat(C.gold, { roughness: 0.35, clearcoat: 0.6 }), owl)
  beak.position.set(0, Y(287), bodyZ(0, Y(287)) + 0.0)
  beak.rotation.x = Math.PI * 0.76
  pose(owl, {})
  return owl
}

function stage(renderer) {
  const scene = new THREE.Scene()
  scene.environment = new THREE.PMREMGenerator(renderer).fromScene(new RoomEnvironment(), 0.04).texture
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
  const owl = makeOwl()
  scene.add(owl)
  const camera = new THREE.PerspectiveCamera(22, 1, 0.1, 50)
  return { scene, owl, camera }
}

function setUp(size, canvas) {
  const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true, canvas })
  renderer.setPixelRatio(1)
  renderer.setSize(size, size, false)
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  renderer.toneMapping = THREE.NeutralToneMapping
  renderer.toneMappingExposure = 1.08
  return renderer
}

/** The owl turned by [yaw]/[pitch] (degrees) as a PNG, transparent around it; [dist] frames it. */
export function picture(size, yaw = 0, pitch = 0, dist = 13.2) {
  const r = setUp(size * 2)
  const { scene, owl, camera } = stage(r)
  owl.rotation.y = THREE.MathUtils.degToRad(yaw)
  const a = THREE.MathUtils.degToRad(pitch)
  camera.position.set(0, 0.1 + Math.sin(a) * dist, Math.cos(a) * dist)
  camera.lookAt(0, 0.1, 0)
  r.render(scene, camera)
  const out = document.createElement('canvas')
  out.width = out.height = size
  const g = out.getContext('2d')
  g.imageSmoothingQuality = 'high'
  g.drawImage(r.domElement, 0, 0, size, size)
  const url = out.toDataURL('image/png')
  r.dispose(); r.forceContextLoss()
  return url
}

// Each movement: its frames, and for each part of the pose the values at given frames (eased in between).
const CLIPS = {
  blink: { frames: 10, shut: [[0, 0], [3, 1], [5, 1], [9, 0]], squash: [[0, 1], [4, 0.985], [9, 1]] },
  turn: {
    frames: 44,
    yaw: [[0, 0], [9, -34], [19, -34], [31, 30], [36, 30], [43, 0]],
    tilt: [[0, 0], [9, 5], [19, 5], [31, -5], [36, -5], [43, 0]],
    look: [[0, 0], [6, -1], [19, -1], [25, 1], [36, 1], [43, 0]],
    shut: [[0, 0], [12, 0], [15, 1], [16, 1], [19, 0], [43, 0]],
  },
  hop: {
    frames: 34,
    lift: [[0, 0], [6, 0], [12, 0.38], [18, 0], [22, 0], [26, 0.17], [30, 0], [33, 0]],
    squash: [[0, 1], [5, 0.86], [9, 1.07], [14, 1.02], [18, 0.87], [22, 0.96], [26, 1.02], [30, 0.96], [33, 1]],
    shut: [[0, 0], [6, 0], [9, 1], [20, 1], [24, 0], [33, 0]],
    ears: [[0, 0], [5, 9], [10, -9], [18, 13], [24, -4], [30, 3], [33, 0]],
    tilt: [[0, 0], [6, 0], [12, 6], [18, 0], [26, -4], [30, 0], [33, 0]],
  },
}
const at = (keys, f) => {
  const i = keys.findIndex(([k]) => k >= f)
  if (i <= 0) return keys[0][1]
  const [a, va] = keys[i - 1], [b, vb] = keys[i]
  return va + (vb - va) * smooth(a, b, f)
}

/** A movement as one strip of pictures ([cols] across), transparent, as a WebP; and how many frames it has. */
export function clip(name, size, cols = 6) {
  const { frames, ...parts } = CLIPS[name]
  const r = setUp(size * 2)
  const { scene, owl, camera } = stage(r)
  camera.position.set(0, 0.1, 13.2)
  camera.lookAt(0, 0.1, 0)
  const out = document.createElement('canvas')
  out.width = cols * size
  out.height = Math.ceil(frames / cols) * size
  const g = out.getContext('2d')
  g.imageSmoothingQuality = 'high'
  for (let f = 0; f < frames; f++) {
    pose(owl, Object.fromEntries(Object.entries(parts).map(([k, keys]) => [k, at(keys, f)])))
    r.render(scene, camera)
    g.drawImage(r.domElement, (f % cols) * size, Math.floor(f / cols) * size, size, size)
  }
  const url = out.toDataURL('image/webp', 0.86)
  r.dispose(); r.forceContextLoss()
  return { url, frames }
}

/** A live owl in [canvas]: drag to turn it; it sways by itself until touched. */
export function live(canvas) {
  const r = setUp(canvas.width, canvas)
  const { scene, owl, camera } = stage(r)
  camera.position.set(0, 0.6, 13.2)
  const controls = new OrbitControls(camera, canvas)
  controls.target.set(0, 0.1, 0)
  controls.enableZoom = controls.enablePan = false
  let held = matchMedia('(prefers-reduced-motion: reduce)').matches
  controls.addEventListener('start', () => { held = true })
  r.setAnimationLoop((t) => { if (!held) owl.rotation.y = Math.sin(t / 1400) * 0.7; controls.update(); r.render(scene, camera) })
}
Object.assign(window, { owl3d: { picture, live, clip } })
