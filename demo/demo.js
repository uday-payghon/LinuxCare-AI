'use strict'

const fixtures = {
  CPU: [16, 21, 19, 41, 30, 27, 44, 63, 47, 31, 28, 34],
  Memory: [50, 51, 49, 55, 53, 58, 56, 59, 61, 62, 62, 63],
  Disk: [79, 79, 79, 80, 80, 80, 81, 81, 81, 82, 82, 82],
  Swap: [0, 1, 2, 2, 3, 3, 1, 2, 2, 4, 3, 4],
}
const canvas = document.querySelector('#chart')
const nav = [...document.querySelectorAll('nav button')]
const metrics = [...document.querySelectorAll('[data-metric]')]

function draw(metric) {
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  const { width, height } = canvas
  const top = 8
  const bottom = height - 8
  ctx.clearRect(0, 0, width, height)
  ctx.strokeStyle = '#405047'
  for (let step = 0; step <= 4; step++) {
    const y = top + (bottom - top) * step / 4
    ctx.beginPath()
    ctx.moveTo(0, y)
    ctx.lineTo(width, y)
    ctx.stroke()
  }
  ctx.beginPath()
  ctx.strokeStyle = '#b5f491'
  ctx.lineWidth = 3
  fixtures[metric].forEach((value, index) => {
    const x = index * width / (fixtures[metric].length - 1)
    const y = bottom - (bottom - top) * value / 100
    if (index === 0) ctx.moveTo(x, y)
    else ctx.lineTo(x, y)
  })
  ctx.stroke()
  canvas.setAttribute('aria-label', `Simulated ${metric} trend over 15 minutes`)
  document.querySelector('#chart-caption').textContent = `${metric} utilization over 15 minutes`
}

function select(view) {
  nav.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.view === view)))
  document.querySelectorAll('.view').forEach(section => { section.hidden = section.id !== view })
}

metrics.forEach(button => button.addEventListener('click', () => {
  metrics.forEach(item => item.setAttribute('aria-pressed', String(item === button)))
  draw(button.dataset.metric)
}))
nav.forEach(button => button.addEventListener('click', () => select(button.dataset.view)))
document.querySelector('#show-guidance').addEventListener('click', () => {
  select('assistant')
  nav.find(button => button.dataset.view === 'assistant').focus()
})
draw('CPU')
