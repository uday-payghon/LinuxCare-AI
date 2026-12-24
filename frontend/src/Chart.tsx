import { useEffect, useRef } from 'react'
import type { Point } from './api'

export type MetricKey = 'cpu' | 'ram' | 'disk' | 'swap'

export function Chart({ points, metric, color, minutes }: {
  points: Point[]; metric: MetricKey; color: string; minutes: number
}) {
  const canvas = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    const element = canvas.current
    if (!element) return
    const draw = () => {
      const { width, height } = element.getBoundingClientRect()
      const scale = window.devicePixelRatio || 1
      element.width = Math.round(width * scale)
      element.height = Math.round(height * scale)
      const context = element.getContext('2d')
      if (!context) return
      context.setTransform(scale, 0, 0, scale, 0, 0)
      const left = 38
      const right = width - 6
      const top = 8
      const bottom = height - 18
      context.strokeStyle = '#2d3438'
      context.fillStyle = '#a2adb1'
      context.font = '10px monospace'
      for (const value of [0, 25, 50, 75, 100]) {
        const y = bottom - value / 100 * (bottom - top)
        context.beginPath()
        context.moveTo(left, y)
        context.lineTo(right, y)
        context.stroke()
        context.fillText(`${value}%`, 0, y + 3)
      }
      const end = Date.now()
      const start = end - minutes * 60_000
      let prior: number | undefined
      context.strokeStyle = color
      context.fillStyle = color
      context.lineWidth = 2
      context.beginPath()
      for (const point of points) {
        const value = point[metric]
        const time = new Date(point.time).valueOf()
        if (value === null || time < start || time > end) {
          prior = undefined
          continue
        }
        const x = left + (time - start) / (end - start) * (right - left)
        const y = bottom - Math.max(0, Math.min(100, value)) / 100 * (bottom - top)
        if (prior === undefined || time - prior > 30_000) {
          context.moveTo(x + 2, y)
          context.arc(x, y, 2, 0, 2 * Math.PI)
        } else {
          context.lineTo(x, y)
        }
        prior = time
      }
      context.stroke()
    }
    const observer = new ResizeObserver(draw)
    observer.observe(element)
    draw()
    return () => observer.disconnect()
  }, [points, metric, minutes, color])
  return <canvas ref={canvas} className="chart" role="img" aria-label={`${metric.toUpperCase()} utilization over the last ${minutes} minutes`} />
}
