import { measure, pose, show, smooth, turnPage, webp } from './owl3d.js'

// The owl's movements: the pose of every frame. How they play, one step every 40 ms, is in art/owl/pictures.py (MOVES).
// The still picture is not a frame: every movement starts and ends on it.

const COLUMNS = 4
const QUALITY = 0.86

// The goal hop, from the sample the owner approved: for each part of the pose, its values at given moments.
const HOP_END = 33
const HOP = {
  lift: [[0, 0], [6, 0], [12, 0.38], [18, 0], [22, 0], [26, 0.17], [30, 0], [33, 0]],
  squash: [[0, 1], [5, 0.86], [9, 1.07], [14, 1.02], [18, 0.87], [22, 0.96], [26, 1.02], [30, 0.96], [33, 1]],
  shut: [[0, 0], [6, 0], [9, 1], [20, 1], [24, 0], [33, 0]],
  ears: [[0, 0], [5, 9], [10, -9], [18, 13], [24, -4], [30, 3], [33, 0]],
  tilt: [[0, 0], [6, 0], [12, 6], [18, 0], [26, -4], [30, 0], [33, 0]],
}
const at = (keys, moment) => {
  const i = Math.max(1, keys.findIndex(([m]) => m >= moment))
  const [a, before] = keys[i - 1], [b, after] = keys[i]
  return before + (after - before) * smooth(a, b, moment)
}

const upTo = (n, frame) => Array.from({ length: n }, (_, i) => frame(i + 1))

/** Closing the eyes, in three frames. Behind the summer owl's sunglasses nobody would see it: that owl nods. */
const blink = (outfit) => outfit === 'summer' ? [{ nod: 4 }, { nod: 9 }, { nod: 12 }] : [{ shut: 0.35 }, { shut: 0.8 }, { shut: 1 }]

// Each frame: a pose (owl3d.js, pose), or { page } for the page that is turning.
const FRAMES = {
  turn: (outfit) => [
    ...upTo(8, (n) => { const far = smooth(0, 8, n); return { yaw: -34 * far, tilt: 5 * far, look: -far } }),
    ...blink(outfit),
  ],
  page: (outfit) => [...upTo(10, (n) => ({ page: 0.05 + 0.9 * smooth(1, 10, n) })), ...blink(outfit)],
  hop: () => upTo(27, (n) => Object.fromEntries(Object.entries(HOP).map(([part, keys]) => [part, at(keys, n * HOP_END / 28)]))),
}

/** One movement (pictures.py says what each field means): its frames in one WebP, and the smallest gap to a frame's border. */
export async function clip({ owl, outfit, size, move, frames }) {
  const poses = FRAMES[move](outfit)
  if (poses.length !== frames) throw new Error(`${move} has ${poses.length} poses, not ${frames}`)
  const { model, g, draw, close } = show({ owl, outfit, size })
  const put = ({ page = null, ...rest }) => {
    const bird = model.userData.owl
    pose(bird, rest)
    // When the owl nods, the tip of the beak's shadow would show as a speck on its belly.
    bird.userData.beak.castShadow = !rest.nod
    if (model.userData.page) turnPage(model, page)
    draw()
    return g.getImageData(0, 0, size, size).data
  }
  draw()
  const still = g.getImageData(0, 0, size, size).data

  const grid = document.createElement('canvas')
  grid.width = COLUMNS * size
  grid.height = Math.ceil(frames / COLUMNS) * size
  const all = grid.getContext('2d')
  let edge = size
  poses.forEach((frame, i) => {
    const drawn = put(frame)
    if (drawn.every((v, k) => v === still[k])) throw new Error(`frame ${i + 1} of ${move} is the still owl`)
    edge = Math.min(edge, measure(g, size).edge)
    all.drawImage(g.canvas, (i % COLUMNS) * size, Math.floor(i / COLUMNS) * size)
  })
  // The apps go back to the still picture after the last frame: nothing may be left of the movement.
  if (put({}).some((v, k) => v !== still[k])) throw new Error(`${move} (${outfit ?? 'plain'}) does not end on the still owl`)
  close()
  return { blob: await webp(all, QUALITY), edge }
}
