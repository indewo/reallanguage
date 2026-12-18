// Optional offline model checks. Run with Node 22, three@0.160.1 and gl@8.1.6.
// Uses a native GL context. Does not open a page, record media or contact an API.
const assert = require('node:assert/strict')
const test = require('node:test')
const T = require('three')
const createContext = require('gl')
const createGuide = require('./guide-avatar.js')

function rig(t, reduced = false) {
  const width = 640, height = 420
  const gl = createContext(width, height, { alpha: true, preserveDrawingBuffer: true })
  assert.ok(gl, 'A native OpenGL context is required')
  const canvas = {
    width, height, clientWidth: width / 2, clientHeight: height / 2,
    addEventListener() {}, removeEventListener() {},
  }
  const renderer = new T.WebGLRenderer({ canvas, context: gl, alpha: true })
  renderer.debug.onShaderError = (ctx, program) => assert.fail(ctx.getProgramInfoLog(program))
  t.after(() => gl.getExtension('STACKGL_destroy_context').destroy())
  let now = 0, tick, hidden = false
  const guide = createGuide(canvas, {
    T, renderer, reducedMotion: { matches: reduced }, clock: () => now,
    nextFrame: callback => { tick = callback }, hidden: () => hidden, pixelRatio: () => 2,
  })
  function advance(frames = 1) {
    for (let i = 0; i < frames; i++) {
      now += 40
      tick(now)
    }
    assert.equal(gl.getError(), gl.NO_ERROR)
  }
  function capture() {
    const image = Buffer.alloc(width * height * 4)
    gl.readPixels(0, 0, width, height, gl.RGBA, gl.UNSIGNED_BYTE, image)
    assert.ok(image.some(value => value > 0))
    return image
  }
  return { guide, advance, capture, hide: value => { hidden = value } }
}

function differentPixels(first, second) {
  let changed = 0
  for (let i = 0; i < first.length; i += 4) {
    if (Math.abs(first[i] - second[i]) > 15 || Math.abs(first[i+1] - second[i+1]) > 15) changed++
  }
  return changed
}

test('Switch hair and glasses during playback, then return to the same pose', t => {
  const { guide, advance, capture } = rig(t, true)
  guide.act('right')
  guide.speaking = true
  guide.level = .75
  advance(48)
  const loose = capture()
  guide.setLook('bun')
  advance()
  assert.ok(differentPixels(loose, capture()) > 3000)
  assert.equal(guide.speaking, true)
  assert.equal(guide.level, .75)
  guide.setLook('bob')
  advance()
  assert.ok(differentPixels(loose, capture()) < 20)
  guide.level = 0
  advance(10)
  const changed = differentPixels(loose, capture())
  assert.ok(changed > 50 && changed < 2000, 'Voice should animate the mouth without stretching the face')
})

test('Both looks animate on cues, pause when hidden and resume', t => {
  const { guide, advance, capture, hide } = rig(t)
  for (const look of ['bob', 'bun']) {
    guide.setLook(look)
    guide.act('intro')
    advance(16)
    let previous = capture()
    for (const cue of ['listen', 'hint', 'right', 'say', 'reveal', 'scene', 'wrong', 'yes', 'done', 'partial']) {
      guide.act(cue)
      guide.listening = cue === 'listen'
      guide.speaking = !guide.listening
      guide.level = guide.speaking ? .67 : 0
      advance(14)
      const current = capture()
      assert.ok(differentPixels(previous, current) > 1000, look + ' ' + cue)
      previous = current
    }
    const count = guide.frame
    hide(true)
    advance(5)
    assert.equal(guide.frame, count)
    hide(false)
    advance()
    assert.equal(guide.frame, count + 1)
  }
})
