import * as THREE from 'three'
import { TessellateModifier } from 'three/addons/modifiers/TessellateModifier.js'
import { bodyZ, C, mat, mesh, R, rad, X, Y } from './owl3d.js'

// What the owl wears on each occasion: the same things as the flat drawing's, in 3D, at the same places (X and Y take
// the drawing's coordinates). For each outfit:
//   head    on the head, moving with it (hats, masks, sunglasses)
//   body    on the body
//   beside  around the owl, still when it moves (snowflakes, confetti, things standing next to it)
//   reading instead of `body` on the reading owl, where the body's would cover its book

const RED = '#C62828', CROWN = '#E0B430', PURPLE = '#7B3FB5', PINK = '#E04A8A', PETAL = '#F29AB8', GREEN = '#2FA36B'
const BLUE = '#2F6DB5', SUN = '#F2B705', SNOW = '#7DB6DE', EGG = '#F6C4D4', YELLOW = '#F2C230', VEIN = '#7A3F12'
const FLAG_GREEN = '#046A38', FLAG_RED = '#DA291C', CANDLE = '#F0D9A6', FLAME = '#F28C28', GLOW = '#FFD873'

// ---------- materials ----------

const cloth = (color) => mat(color, { roughness: 0.85, clearcoat: 0, sheen: 0.3, sheenRoughness: 0.5, sheenColor: new THREE.Color(color) })
const gold = () => mat('#EDBE34', { metalness: 0.45, roughness: 0.3, clearcoat: 0.6 })
const jewel = (color) => mat(color, { roughness: 0.1, clearcoat: 1, clearcoatRoughness: 0.05 })
/** Bright by itself: sparks, the sun, a flame. */
const bright = (color, strength = 0.35) => mat(color, { emissive: new THREE.Color(color), emissiveIntensity: strength })
/** Coloured point by point: see [paint]. */
const painted = (o) => mat('#ffffff', { vertexColors: true, clearcoat: 0, roughness: 0.85, ...o })

// ---------- shapes ----------

const v3 = (points) => points.map(([x, y, z]) => new THREE.Vector3(x, y, z))
const at = (o, x, y, z) => { o.position.set(x, y, z); return o }
const group = (parent, x = 0, y = 0, z = 0) => { const g = at(new THREE.Group(), x, y, z); parent.add(g); return g }
const ball = (parent, x, y, z, r, m) => at(mesh(new THREE.SphereGeometry(r, 40, 28), m, parent), x, y, z)
const tube = (parent, points, r, m, closed = false) =>
  mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(v3(points), closed), points.length * 16, r, 14, closed), m, parent)
/** A straight rod with round ends, from (x1, y1) to (x2, y2). */
function rod(parent, [x1, y1, z1], [x2, y2, z2], r, m) {
  const a = new THREE.Vector3(x1, y1, z1), b = new THREE.Vector3(x2, y2, z2)
  const o = mesh(new THREE.CapsuleGeometry(r, a.distanceTo(b), 6, 14), m, parent)
  o.position.copy(a).add(b).multiplyScalar(0.5)
  o.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), b.sub(a).normalize())
  return o
}
const lathe = (parent, points, m, segments = 64) => mesh(new THREE.LatheGeometry(points.map(([r, y]) => new THREE.Vector2(r, y)), segments), m, parent)

/** A closed outline of curves: [start, [c1x, c1y, c2x, c2y, x, y], ...]. */
function outline([sx, sy], ...curves) {
  const s = new THREE.Shape()
  s.moveTo(sx, sy)
  for (const c of curves) s.bezierCurveTo(...c)
  return s
}
/** A flat shape with some thickness and soft edges. */
const plate = (shape, depth, bevel) => new THREE.ExtrudeGeometry(shape, { depth, curveSegments: 24, bevelEnabled: true, bevelSize: bevel, bevelThickness: bevel, bevelSegments: 4 })
/** Moves every point of [geo] by [f]: bends a flat shape. */
function bend(geo, f, finer = 0.09) {
  const g = finer ? new TessellateModifier(finer, 6).modify(geo) : geo
  const p = g.attributes.position
  for (let i = 0; i < p.count; i++) p.setXYZ(i, ...f(p.getX(i), p.getY(i), p.getZ(i)))
  g.computeVertexNormals()
  return g
}
/** Gives every point of [geo] the colour [f] says. */
function paint(geo, f) {
  const p = geo.attributes.position, col = new Float32Array(p.count * 3), c = new THREE.Color()
  for (let i = 0; i < p.count; i++) { c.set(f(p.getX(i), p.getY(i), p.getZ(i), i)); col.set([c.r, c.g, c.b], i * 3) }
  geo.setAttribute('color', new THREE.BufferAttribute(col, 3))
  return geo
}

/**
 * A soft band around the body, at height y(side, front): side is -1 at the left of the picture and 1 at its right.
 * [hug] 1 lies flat on the body, less is rounder; [sides] below 1 tucks it in under the reading owl's wings.
 */
function wrap(parent, { y, half, thick, colour, hug = 0.35, sides = 1, m = {} }) {
  const around = 720, over = 48
  const pos = [], col = [], idx = [], c = new THREE.Color()
  for (let i = 0; i <= around; i++) {
    const a = (i / around) * Math.PI * 2, side = Math.sin(a), front = Math.cos(a)
    for (let j = 0; j <= over; j++) {
      const b = (j / over) * Math.PI * 2
      const middle = y(side, front), yy = middle + half * Math.sin(b), on = middle + hug * half * Math.sin(b)
      const r = Math.sqrt(Math.max(0.02, 1 - (on / R.y) ** 2)), out = 1 + (thick * Math.max(-0.2, Math.cos(b)) + 0.12 * (front > 0 ? 1 : 0.3)) / R.x
      pos.push(side * R.x * r * out * sides, yy, front * R.z * r * out)
      c.set(colour(side * R.x * r, front, Math.sin(b), a))
      col.push(c.r, c.g, c.b)
    }
  }
  const row = over + 1
  for (let i = 0; i < around; i++) for (let j = 0; j < over; j++) {
    const a = i * row + j, b = a + row
    idx.push(a, b, a + 1, b, b + 1, a + 1)
  }
  const g = new THREE.BufferGeometry()
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3))
  g.setAttribute('color', new THREE.Float32BufferAttribute(col, 3))
  g.setIndex(idx)
  g.computeVertexNormals()
  return mesh(g, painted({ side: THREE.DoubleSide, ...m }), parent)
}

/** A tapering, bending cone of cloth: [points] are its middle, [radii] its thickness at each. */
function sweep(parent, points, radii, m) {
  const curve = new THREE.CatmullRomCurve3(v3(points)), long = 120, over = 72
  const { normals, binormals } = curve.computeFrenetFrames(long, false)
  const pos = [], idx = []
  for (let i = 0; i <= long; i++) {
    const t = i / long, p = curve.getPoint(t), k = t * (radii.length - 1), n = Math.min(radii.length - 2, Math.floor(k))
    const f = k - n, s = f * f * (3 - 2 * f), r = radii[n] + (radii[n + 1] - radii[n]) * (0.5 * f + 0.5 * s)
    for (let j = 0; j <= over; j++) {
      const a = (j / over) * Math.PI * 2
      const v = normals[i].clone().multiplyScalar(Math.cos(a) * r).addScaledVector(binormals[i], Math.sin(a) * r).add(p)
      pos.push(v.x, v.y, v.z)
    }
  }
  for (let i = 0; i < long; i++) for (let j = 0; j < over; j++) {
    const a = i * (over + 1) + j, b = a + over + 1
    idx.push(a, a + 1, b, b, a + 1, b + 1)
  }
  const g = new THREE.BufferGeometry()
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3))
  g.setIndex(idx)
  g.computeVertexNormals()
  m.side = THREE.DoubleSide
  return mesh(g, m, parent)
}

const hideEars = (parts) => { for (const e of parts.ears) e.mesh.visible = false }

// ---------- things ----------

function flower(parent, x, y, z, s, colour) {
  const g = group(parent, x, y, z)
  for (let i = 0; i < 5; i++) {
    const a = rad(72 * i)
    const petal = ball(g, Math.sin(a) * 0.25 * s, Math.cos(a) * 0.25 * s, 0, 0.21 * s, mat(colour, { roughness: 0.6 }))
    petal.scale.z = 0.4
    petal.rotation.set(-Math.cos(a) * 0.35, Math.sin(a) * 0.35, 0)
  }
  ball(g, 0, 0, 0.07 * s, 0.15 * s, mat(YELLOW, { roughness: 0.7 })).scale.z = 0.7
  return g
}

function star(parent, x, y, z, r, m) {
  const s = new THREE.Shape()
  for (let i = 0; i < 10; i++) {
    const a = rad(90 + 36 * i), rr = i % 2 ? r * 0.48 : r
    s[i ? 'lineTo' : 'moveTo'](Math.cos(a) * rr, Math.sin(a) * rr)
  }
  s.closePath()
  return at(mesh(plate(s, 0.03, 0.03), m, parent), x, y, z)
}

/** A pointed leaf with its vein, curling a little; [deg] turns it clockwise. */
function leaf(parent, x, y, z, deg, s, colour) {
  const g = group(parent, x, y, z)
  g.rotation.z = -rad(deg)
  g.scale.setScalar(s)
  const curl = (px, py, pz) => [px, py, pz - 0.5 * px * px - 0.18 * py * py]
  const shape = outline([0, 0.6], [0.34, 0.4, 0.4, -0.06, 0, -0.6], [-0.4, -0.06, -0.34, 0.4, 0, 0.6])
  mesh(bend(plate(shape, 0.03, 0.025), curl), mat(colour, { roughness: 0.6 }), g)
  const vein = (points, r) => tube(g, points.map(([a, b]) => curl(a, b, 0.055)), r, mat(VEIN, { roughness: 0.7 }))
  vein([[0, 0.5], [0, 0.1], [0, -0.3], [0, -0.78]], 0.024)
  for (const side of [-1, 1]) for (const b of [0.22, -0.02, -0.26]) vein([[0, b - 0.1], [side * 0.09, b], [side * 0.18, b + 0.08]], 0.013)
}

function snowflake(parent, x, y, s) {
  const g = group(parent, x, y, 0.1)
  g.scale.setScalar(s)
  const m = mat(SNOW, { roughness: 0.25, clearcoat: 1 })
  for (let i = 0; i < 6; i++) {
    const arm = group(g)
    arm.rotation.z = rad(60 * i)
    rod(arm, [0, 0, 0], [0, 0.25, 0], 0.03, m)
    for (const side of [-1, 1]) rod(arm, [0, 0.14, 0], [side * 0.075, 0.215, 0], 0.022, m)
  }
  g.rotation.set(0.15, -0.25, 0.1)
}

const confetto = (parent, x, y, size, deg, colour) => {
  const o = at(mesh(new THREE.BoxGeometry(size, size, 0.04), mat(colour), parent), X(x), Y(y), 0.3)
  o.rotation.set(0.5, 0.4, -rad(deg))
}
const dot = (parent, x, y, r, colour) => ball(parent, X(x), Y(y), 0.3, r, mat(colour))

/** Rays out from a middle, each with a spark between: a burst seen from the front. */
function firework(parent, x, y, r, colour) {
  const g = group(parent, X(x), Y(y), 0)
  const m = bright(colour)
  for (let i = 0; i < 12; i++) {
    const a = rad(30 * i), b = rad(30 * i + 15), k = i % 2 ? 0.12 : -0.12
    rod(g, [Math.cos(a) * r * 0.36, Math.sin(a) * r * 0.36, 0], [Math.cos(a) * r, Math.sin(a) * r, k], 0.03, m)
    ball(g, Math.cos(b) * (r + 0.08), Math.sin(b) * (r + 0.08), -k, 0.048, m)
  }
}

/** A ring of gold with [points] around it, its front lower than its back shows. */
function crownRing(parent, r, low, high, points) {
  const n = points * 24, pos = [], idx = [], m = gold()
  for (let i = 0; i <= n; i++) {
    const a = (i / n) * Math.PI * 2, wave = points ? Math.abs(((i / 24) % 1) * 2 - 1) : 1
    const top = points ? low + (high - low) * (0.42 + 0.58 * wave ** 1.3) : high
    const flare = 1 + 0.12 * ((top - low) / Math.max(0.01, high - low))
    for (const [rr, y] of [[r, low], [r * flare, top], [r * flare - 0.05, top], [r - 0.05, low]]) pos.push(Math.sin(a) * rr, y, Math.cos(a) * rr)
  }
  for (let i = 0; i < n; i++) for (let j = 0; j < 4; j++) {
    const a = i * 4 + j, b = i * 4 + ((j + 1) % 4)
    idx.push(a, a + 4, b, b, a + 4, b + 4)
  }
  let g = new THREE.BufferGeometry()
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3))
  g.setIndex(idx)
  g = g.toNonIndexed()
  g.computeVertexNormals()
  m.side = THREE.DoubleSide
  mesh(g, m, parent)
  for (let i = 0; i < points; i++) {
    const a = (i / points) * Math.PI * 2
    ball(parent, Math.sin(a) * r * 1.12, high + 0.05, Math.cos(a) * r * 1.12, 0.09, gold())
  }
}

/** The egg, [r] wide, painted with a zigzag and dots. */
function egg(parent, x, y, z, r) {
  const geo = new THREE.SphereGeometry(1, 320, 240)
  geo.rotateY(-Math.PI / 2)
  paint(geo, (px, py) => {
    const zig = Math.abs(((((px + 2) * 1.6) % 1) + 1) % 1 * 2 - 1) * 0.2
    if (Math.abs(py - 0.02 - zig) < 0.075) return PURPLE
    if (Math.abs(py - 0.62) < 0.05) return GREEN
    for (const [dx, dy, colour] of [[-0.45, -0.42, GREEN], [0, -0.5, YELLOW], [0.45, -0.42, GREEN]]) if (Math.hypot(px - dx, py - dy) < 0.11) return colour
    return EGG
  })
  bend(geo, (px, py, pz) => { const k = r * (1 - 0.13 * py); return [px * k, py * r * 1.22, pz * k] }, 0)
  const o = at(mesh(geo, painted({ roughness: 0.35, clearcoat: 0.6 }), parent), x, y, z)
  o.rotation.x = -0.12
}

/** A scarf's hanging end, straight down the front from (x, y). */
function scarfEnd(parent, x, y, long, colour, stripe) {
  const g = group(parent, x, y, bodyZ(x, y) + 0.22)
  g.rotation.set(0.1, 0.2, 0.1)
  const geo = plate(outline([-0.2, 0], [-0.07, 0, 0.07, 0, 0.2, 0], [0.22, -long * 0.3, 0.22, -long * 0.7, 0.23, -long], [0.08, -long, -0.08, -long, -0.23, -long], [-0.22, -long * 0.7, -0.22, -long * 0.3, -0.2, 0]), 0.05, 0.03)
  mesh(geo, cloth(colour), g)
  at(mesh(new THREE.BoxGeometry(0.48, 0.1, 0.13), cloth(stripe), g), 0, -long * 0.66, 0.025)
  for (const a of [-0.17, -0.06, 0.06, 0.17]) rod(g, [a, -long, 0.03], [a, -long - 0.1, 0.03], 0.025, cloth(colour))
}
const striped = (every) => (x, front, b, a) => ((((a / (Math.PI * 2)) * every) % 1 + 1) % 1 < 0.22 ? C.eye : BLUE)

/** Portugal's scarf: green to the left of the gold sphere, red to its right. */
function flagScarf(parent, y, sag, half, sides) {
  const height = (side, front) => y - sag * front
  wrap(parent, { y: height, half, sides, thick: 0.15, colour: (x) => (x < -0.36 ? FLAG_GREEN : FLAG_RED) })
  const yy = y - sag * 0.92, z = bodyZ(-0.36, yy)
  const g = group(parent, -0.38, yy, z + 0.21)
  g.rotation.set(0.42, -0.25, 0)
  const m = gold(), r = half * 0.72
  mesh(new THREE.TorusGeometry(r, 0.032, 14, 48), m, g)
  const across = mesh(new THREE.TorusGeometry(r * 0.97, 0.024, 12, 48), m, g); across.rotation.x = Math.PI / 2 - 0.2; across.scale.z = 0.5
  const down = mesh(new THREE.TorusGeometry(r * 0.97, 0.024, 12, 48), m, g); down.rotation.y = Math.PI / 2 - 0.3; down.scale.x = 0.5
}

/** The republic's sash, falling from the left to the right. */
const sash = (parent, y, slope, half, sides) =>
  wrap(parent, { y: (side) => y - slope * side, half, sides, hug: 0.8, thick: 0.07, colour: (x, front, b) => (b > 0 ? FLAG_GREEN : FLAG_RED), m: { roughness: 0.55 } })

// ---------- the outfits ----------

/** The mask's outline and its place on the face. */
const onFace = (x, y, z) => [x, y, bodyZ(x * 0.82, y * 0.82) + 0.13 + z]

export const OUTFITS = {
  christmas: {
    head(p, parts) {
      hideEars(parts)
      sweep(p, [[0, 1.2, 0], [-0.04, 1.72, -0.02], [0.12, 2.12, -0.02], [0.62, 2.3, 0.02], [1.12, 2.12, 0.08], [1.42, 1.74, 0.16]], [1.1, 0.98, 0.7, 0.42, 0.24, 0.1], cloth(RED))
      const brim = mesh(new THREE.TorusGeometry(1.04, 0.2, 32, 120), cloth(C.eye), p)
      brim.rotation.x = Math.PI / 2 + 0.06
      brim.scale.set(1.04, 0.98, 1)
      brim.position.set(0, 1.34, 0.02)
      ball(p, 1.46, 1.56, 0.2, 0.27, cloth(C.eye))
    },
  },
  'three-kings': {
    head(p) {
      const g = group(p, 0, 1.38, 0.2)
      g.rotation.x = 0.1
      crownRing(g, 0.84, 0, 0.94, 8)
      const band = mesh(new THREE.TorusGeometry(0.85, 0.05, 16, 96), gold(), g)
      band.rotation.x = Math.PI / 2
      for (const [a, r, colour] of [[0, 0.12, RED], [-34, 0.085, BLUE], [34, 0.085, GREEN], [-66, 0.085, RED], [66, 0.085, RED]]) {
        ball(g, Math.sin(rad(a)) * 0.88, 0.22, Math.cos(rad(a)) * 0.88, r, jewel(colour))
      }
    },
  },
  carnival: {
    head(p, parts) {
      for (const o of [...parts.glasses, ...parts.arms]) o.visible = false
      const s = outline([X(108), Y(228)], [X(108), Y(166), X(170), Y(156), 0, Y(194)], [X(342), Y(156), X(404), Y(166), X(404), Y(228)],
        [X(404), Y(290), X(330), Y(302), 0, Y(262)], [X(182), Y(302), X(108), Y(290), X(108), Y(228)])
      const edge = (points) => tube(p, points.map((q) => onFace(q.x, q.y, 0.07)), 0.035, gold(), true)
      edge(s.getPoints(10).slice(0, -1))
      for (const x of [196, 316]) {
        const hole = new THREE.Path()
        hole.absarc(X(x), Y(228), 0.46, 0, Math.PI * 2, true)
        s.holes.push(hole)
        edge(hole.getPoints(24).slice(0, -1))
      }
      mesh(bend(plate(s, 0.03, 0.02), onFace), mat(PURPLE, { roughness: 0.45, clearcoat: 0.6 }), p)
      for (const [x, y, w, h, deg, colour] of [[1.5, 1.36, 0.2, 0.66, 28, GREEN], [1.72, 0.96, 0.17, 0.56, 50, PINK]]) {
        const f = group(p, x, y, 0.5)
        f.rotation.z = -rad(deg)
        ball(f, 0, 0, 0, 1, cloth(colour)).scale.set(w, h, 0.07)
        rod(f, [0, -h * 1.12, 0.05], [0, h * 0.7, 0.07], 0.018, mat(C.eye))
      }
    },
    beside(p) {
      confetto(p, 68, 88, 0.17, 20, PINK); confetto(p, 452, 330, 0.17, -15, YELLOW); dot(p, 72, 384, 0.09, BLUE)
      confetto(p, 96, 446, 0.15, 35, GREEN)
    },
  },
  easter: {
    body(p) { egg(p, 0, -1.12, 1.24, 0.6) },
    // Beside the book.
    reading(p) { egg(p, 2.0, -1.4, 1.1, 0.36) },
    beside(p) { flower(p, -1.74, -1.44, 0.7, 0.85, PETAL) },
  },
  winter: {
    body(p) {
      wrap(p, { y: (side, front) => -0.86 - 0.17 * front, half: 0.23, thick: 0.17, colour: striped(16) })
      scarfEnd(p, 0.78, -0.95, 0.72, BLUE, C.eye)
    },
    reading(p) {
      wrap(p, { y: (side, front) => -0.46 - 0.13 * front, half: 0.17, thick: 0.15, colour: striped(16), sides: 0.92 })
      scarfEnd(p, 0.74, -0.58, 0.42, BLUE, C.eye)
    },
    beside(p) { snowflake(p, X(66), Y(90), 1.25); snowflake(p, X(452), Y(180), 1.1); snowflake(p, X(56), Y(300), 0.95); snowflake(p, X(458), Y(410), 1.15) },
  },
  spring: {
    head(p) {
      flower(p, X(158), Y(112), 0.62, 1, PETAL).rotation.set(-0.15, -0.25, 0)
      flower(p, X(352), Y(118), 0.6, 0.75, C.eye).rotation.set(-0.15, 0.25, 0)
      for (const [x, y, deg] of [[-1.36, 1.34, 55], [-0.62, 1.44, -60], [1.24, 1.36, -50]]) {
        const l = ball(p, x, y, 0.5, 1, mat(GREEN, { roughness: 0.6 }))
        l.scale.set(0.11, 0.25, 0.05)
        l.rotation.z = rad(deg)
      }
    },
    beside(p) {
      const g = group(p, 1.92, -0.12, 0.7)
      g.rotation.set(0.1, -0.35, -0.2)
      for (const side of [-1, 1]) for (const [x, y, w, h, deg] of [[0.17, 0.1, 0.16, 0.24, 35], [0.13, -0.14, 0.12, 0.16, 130]]) {
        const wing = ball(g, side * x, y, 0, 1, mat(YELLOW, { roughness: 0.5 }))
        wing.scale.set(w, h, 0.025)
        wing.rotation.set(0, -side * 0.35, -side * rad(deg))
      }
      ball(g, 0, 0, 0.02, 1, mat(C.ink)).scale.set(0.04, 0.2, 0.045)
      for (const side of [-1, 1]) tube(g, [[0, 0.16, 0.03], [side * 0.05, 0.27, 0.05], [side * 0.12, 0.33, 0.05]], 0.011, mat(C.ink))
    },
  },
  summer: {
    head(p, parts) {
      for (const o of parts.glasses) o.visible = false
      for (const o of parts.arms) o.material = mat(RED, { roughness: 0.3, clearcoat: 1 })
      for (const { group: eye } of parts.eyes) {
        const lens = ball(eye, 0, 0, 0.16, 0.61, mat('#17171c', { roughness: 0.12, clearcoat: 1, clearcoatRoughness: 0.04 }))
        lens.scale.z = 0.25
        mesh(new THREE.TorusGeometry(0.62, 0.075, 32, 96), mat(RED, { roughness: 0.25, clearcoat: 1 }), eye).position.z = 0.16
        rod(eye, [-0.36, 0.08, 0.29], [-0.1, 0.34, 0.29], 0.03, new THREE.MeshBasicMaterial({ color: '#b9bcc4' })).castShadow = false
      }
      const z = bodyZ(0, 0.52)
      tube(p, [[-0.1, 0.56, z + 0.12], [0, 0.63, z + 0.19], [0.1, 0.56, z + 0.12]], 0.055, mat(RED, { roughness: 0.25, clearcoat: 1 }))
    },
    beside(p) {
      const g = group(p, X(444), Y(74), 0)
      ball(g, 0, 0, 0, 0.34, bright(SUN))
      for (let i = 0; i < 8; i++) { const a = rad(45 * i); rod(g, [Math.cos(a) * 0.46, Math.sin(a) * 0.46, 0], [Math.cos(a) * 0.6, Math.sin(a) * 0.6, 0], 0.045, bright(SUN)) }
    },
  },
  autumn: {
    head(p) { leaf(p, 0.02, 1.82, 0.72, -35, 0.9, '#E07020') },
    beside(p) { leaf(p, X(446), Y(300), 0.4, 40, 0.62, '#C0392B'); leaf(p, X(66), Y(396), 0.4, -30, 0.54, '#E0A030') },
  },
  'new-year': {
    head(p) {
      const g = group(p, 0.04, 1.55, 0.16)
      g.rotation.set(0.12, 0, -0.06)
      g.scale.setScalar(0.92)
      lathe(g, [[0, 1.12], [0.03, 1.1], [0.54, 0.04], [0.54, 0]], mat(PURPLE, { roughness: 0.5 }))
      const band = mesh(new THREE.TorusGeometry(0.55, 0.075, 20, 80), bright(SUN, 0.15), g)
      band.rotation.x = Math.PI / 2
      band.position.y = 0.05
      ball(g, 0, 1.14, 0, 0.16, bright(SUN, 0.15))
      for (const [y, a, r, colour] of [[0.32, -25, 0.075, SUN], [0.36, 32, 0.07, PINK], [0.62, 6, 0.065, SUN], [0.78, -30, 0.045, PINK]]) {
        const k = 0.54 * (1.1 - y) / 1.06
        ball(g, Math.sin(rad(a)) * k, y, Math.cos(rad(a)) * k, r, mat(colour))
      }
    },
    beside(p) {
      firework(p, 80, 92, 0.52, PINK); firework(p, 436, 84, 0.48, SUN); firework(p, 464, 304, 0.3, BLUE)
      confetto(p, 64, 338, 0.15, 40, GREEN); dot(p, 58, 232, 0.08, YELLOW); confetto(p, 446, 424, 0.17, 10, PURPLE)
    },
  },
  'freedom-day': {
    beside(parent) {
      const p = group(parent, 1.6, 0, 0)
      const stem = mat(GREEN, { roughness: 0.6 })
      tube(p, [[-0.26, -1.0, 0.62], [-0.14, -0.4, 0.72], [-0.02, 0.25, 0.72], [0.12, 0.86, 0.66]], 0.042, stem)
      const l = ball(p, 0.1, 0.02, 0.74, 1, stem)
      l.scale.set(0.08, 0.32, 0.04)
      l.rotation.z = -0.65
      // The head: ruffled petals in rings, opening out of a green cup.
      const g = group(p, 0.14, 0.96, 0.66)
      g.rotation.set(0.62, 0, -0.12)
      lathe(g, [[0.03, -0.16], [0.13, -0.08], [0.16, 0.1], [0.14, 0.18]], stem)
      for (let k = 0; k < 6; k++) {
        const wide = 0.52 - k * 0.075, rise = 0.12 + k * 0.045
        const ring = new THREE.RingGeometry(0.02, 1, 160, 14)
        bend(ring, (x, y) => {
          const t = Math.hypot(x, y), a = Math.atan2(y, x) + k
          const r = wide * t * (1 + 0.07 * Math.sin(a * 9) * t)
          return [Math.cos(a) * r, rise + 0.16 * Math.sqrt(t) + t * t * 0.05 * Math.sin(a * 17 + k * 2) + k * 0.02, Math.sin(a) * r]
        }, 0)
        mesh(ring, mat(k % 2 ? '#B71F1F' : '#D63030', { roughness: 0.7, clearcoat: 0, side: THREE.DoubleSide }), g)
      }
    },
  },
  'workers-day': {
    head(p, parts) {
      hideEars(parts)
      const g = group(p, 0, 1.24, 0.02)
      g.rotation.x = -0.05
      const shell = () => mat('#F2BC00', { roughness: 0.5, clearcoat: 0.35 })
      const dome = mesh(new THREE.SphereGeometry(1, 96, 48, 0, Math.PI * 2, 0, Math.PI / 2), shell(), g)
      dome.scale.set(1.1, 0.98, 1.04)
      const brim = mesh(new THREE.TorusGeometry(1.12, 0.07, 20, 120), shell(), g)
      brim.rotation.x = Math.PI / 2
      brim.scale.set(1.04, 1.02, 1)
      // The peak, longer at the front.
      const peak = mesh(new THREE.CylinderGeometry(1.2, 1.22, 0.07, 96), shell(), g)
      peak.scale.set(1, 1, 1.02)
      peak.position.set(0, 0, 0.14)
      for (const x of [-0.42, 0, 0.42]) {
        const wide = Math.sqrt(1 - (x / 1.1) ** 2)
        const ridge = mesh(new THREE.TorusGeometry(1, x ? 0.045 : 0.07, 16, 96, Math.PI), mat('#D99A10', { roughness: 0.35, clearcoat: 0.6 }), g)
        ridge.rotation.y = Math.PI / 2
        ridge.scale.set(1.04 * wide, 0.98 * wide, 1)
        ridge.position.x = x
      }
    },
    beside(p) {
      const g = group(p, X(410), Y(456), 0.75)
      g.rotation.z = -rad(12)
      mesh(new THREE.CapsuleGeometry(0.09, 1.85, 8, 24), mat('#C68642', { roughness: 0.6 }), g).position.y = 0.95
      const steel = () => mat('#6E7681', { metalness: 0.6, roughness: 0.35 })
      const head = mesh(new THREE.CylinderGeometry(0.19, 0.19, 0.46, 40), steel(), g)
      head.rotation.z = Math.PI / 2
      head.position.set(0.17, 1.98, 0)
      const claw = outline([0.02, 0.17], [-0.2, 0.17, -0.42, 0.1, -0.52, -0.12], [-0.4, -0.02, -0.2, -0.12, 0.02, -0.15], [0.02, -0.05, 0.02, 0.05, 0.02, 0.17])
      at(mesh(plate(claw, 0.14, 0.03), steel(), g), 0, 1.98, -0.07)
    },
  },
  'corpus-christi': {
    beside(p) {
      const g = group(p, X(440), 0, 0.7)
      const m = gold()
      const top = group(g, 0, Y(196), 0)
      for (let i = 0; i < 24; i++) { const a = rad(15 * i), r = i % 2 ? 0.46 : 0.58; rod(top, [Math.cos(a) * 0.3, Math.sin(a) * 0.3, 0], [Math.cos(a) * r, Math.sin(a) * r, 0], i % 2 ? 0.02 : 0.028, m) }
      const disc = mesh(new THREE.CylinderGeometry(0.31, 0.31, 0.1, 64), m, top); disc.rotation.x = Math.PI / 2
      mesh(new THREE.TorusGeometry(0.24, 0.035, 16, 64), gold(), top).position.z = 0.06
      const host = mesh(new THREE.CylinderGeometry(0.22, 0.22, 0.04, 64), mat(C.eye, { roughness: 0.8, clearcoat: 0 }), top); host.rotation.x = Math.PI / 2; host.position.z = 0.05
      const cross = mat('#A8801A', { metalness: 0.4, roughness: 0.4 })
      rod(top, [0, -0.12, 0.08], [0, 0.12, 0.08], 0.018, cross); rod(top, [-0.09, 0.03, 0.08], [0.09, 0.03, 0.08], 0.018, cross)
      lathe(g, [[0, Y(424)], [0.32, Y(424)], [0.33, Y(416)], [0.27, Y(408)], [0.14, Y(396)], [0.065, Y(376)], [0.055, Y(334)], [0.08, Y(328)], [0.15, Y(312)], [0.08, Y(296)], [0.055, Y(290)], [0.055, Y(238)], [0.09, Y(226)]], m)
    },
  },
  'portugal-day': {
    body(p) { flagScarf(p, -0.86, 0.17, 0.24) },
    reading(p) { flagScarf(p, -0.46, 0.13, 0.18, 0.92) },
  },
  assumption: {
    head(p) {
      for (const a of [30, 50, 70, 90, 110, 130, 150]) {
        const s = star(p, Math.cos(rad(a)) * 1.5, 0.98 + Math.sin(rad(a)) * 1.5, 0.15, 0.2, gold())
        s.rotation.y = Math.cos(rad(a)) * 0.35
      }
    },
  },
  'republic-day': {
    body(p) { sash(p, -0.72, 0.36, 0.2) },
    reading(p) { sash(p, -0.5, 0.26, 0.16, 0.93) },
  },
  'all-saints': {
    beside(p) {
      const g = group(p, X(434), 0, 0.8)
      const wax = mat(CANDLE, { roughness: 0.5, clearcoat: 0.3 })
      lathe(g, [[0, Y(476)], [0.18, Y(476)], [0.2, Y(472)], [0.2, Y(366)], [0.17, Y(361)], [0.06, Y(364)], [0, Y(364)]], wax)
      for (const [a, long] of [[-40, 0.3], [15, 0.18], [55, 0.42]]) {
        const x = Math.sin(rad(a)) * 0.19, z = Math.cos(rad(a)) * 0.19
        rod(g, [x, Y(366), z], [x, Y(366) - long, z], 0.035, wax)
      }
      rod(g, [0, Y(366), 0], [0, Y(350), 0], 0.016, mat(C.ink))
      const flame = (r, low, high, z, colour) => {
        const pts = Array.from({ length: 40 }, (_, i) => { const t = i / 39; return [r * Math.sin(Math.PI * Math.pow(t, 0.62)) * (1 - 0.25 * t), low + (high - low) * t] })
        const f = lathe(g, pts, new THREE.MeshBasicMaterial({ color: colour }), 40)
        f.position.z = z
        f.castShadow = f.receiveShadow = false
      }
      flame(0.15, Y(356), Y(296), 0, FLAME)
      flame(0.085, Y(353), Y(318), 0.1, '#FFD23C')
      // Its light: a soft circle behind it.
      const cv = document.createElement('canvas')
      cv.width = cv.height = 128
      const c = cv.getContext('2d'), fade = c.createRadialGradient(64, 64, 6, 64, 64, 64)
      fade.addColorStop(0, `${GLOW}e6`); fade.addColorStop(0.45, `${GLOW}80`); fade.addColorStop(1, `${GLOW}00`)
      c.fillStyle = fade
      c.fillRect(0, 0, 128, 128)
      const texture = new THREE.CanvasTexture(cv)
      texture.colorSpace = THREE.SRGBColorSpace
      const glow = at(mesh(new THREE.PlaneGeometry(1.3, 1.3), new THREE.MeshBasicMaterial({ map: texture, transparent: true, depthWrite: false }), g), 0, Y(330), -0.1)
      glow.castShadow = glow.receiveShadow = false
    },
  },
  'restoration-day': {
    head(p) {
      const g = group(p, 0, 1.5, 0.12)
      g.rotation.x = 0.1
      const cap = mesh(new THREE.SphereGeometry(1, 64, 32, 0, Math.PI * 2, 0, Math.PI / 2), cloth(RED), g)
      cap.scale.set(0.42, 0.62, 0.42)
      cap.position.y = 0.16
      crownRing(g, 0.5, 0, 0.26, 10)
      for (const turn of [0, Math.PI / 2]) {
        const arch = mesh(new THREE.TorusGeometry(1, 0.075, 16, 64, Math.PI), gold(), g)
        arch.scale.set(0.47, 0.68, 0.47)
        arch.position.y = 0.16
        arch.rotation.y = turn
      }
      for (const [a, colour] of [[-32, RED], [0, BLUE], [32, GREEN]]) ball(g, Math.sin(rad(a)) * 0.51, 0.09, Math.cos(rad(a)) * 0.51, 0.065, jewel(colour))
      ball(g, 0, 0.88, 0, 0.08, gold())
      rod(g, [0, 0.9, 0], [0, 1.16, 0], 0.035, gold()); rod(g, [-0.09, 1.06, 0], [0.09, 1.06, 0], 0.035, gold())
    },
  },
  'immaculate-conception': {
    body(p) {
      // A cloak behind the owl and over its head, open at the front.
      const open = rad(76), w = { x: 1.8, z: 1.5 }, g = group(p, 0, 0.36, 0)
      // Round at the top; below the shoulders its sides fall straight to the hem.
      const fall = (x, y) => (y > 0 ? [x * w.x, y * 1.98] : [x * w.x * (1 - y * y + 0.0001) ** -0.4 * (1 - 0.07 * y), y * 1.72])
      const shell = new THREE.SphereGeometry(1, 160, 96, 0, Math.PI * 2, open, Math.PI - open)
      shell.rotateX(Math.PI / 2)
      const m = cloth(BLUE)
      m.side = THREE.DoubleSide
      mesh(bend(shell, (x, y, z) => [...fall(x, y), z * w.z * (y > 0 ? 1 : (1 - y * y + 0.0001) ** -0.3)], 0), m, g)
      const onRim = (a) => fall(Math.cos(rad(a)) * Math.sin(open), Math.sin(rad(a)) * Math.sin(open))
      const edge = w.z * Math.cos(open)
      tube(g, Array.from({ length: 66 }, (_, i) => [...onRim(-72 + i * 5), edge]), 0.085, cloth('#3F80CC'))
      for (const a of [0, 42, 90, 138, 180]) star(g, ...onRim(a), edge + 0.09, 0.15, gold())
    },
  },
}
