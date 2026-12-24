import type { Usage } from './api'

export function percent(usage: Usage) {
  return usage.totalBytes > 0 ? usage.usedBytes * 100 / usage.totalBytes : 0
}

export function formatSize(bytes: number, units: 'binary' | 'decimal') {
  const base = units === 'binary' ? 1024 : 1000
  const labels = units === 'binary' ? ['B', 'KiB', 'MiB', 'GiB', 'TiB'] : ['B', 'KB', 'MB', 'GB', 'TB']
  let index = 0
  while (bytes >= base && index < labels.length - 1) {
    bytes /= base
    index += 1
  }
  return `${bytes.toFixed(index === 0 ? 0 : 1)} ${labels[index]}`
}

export function formatTime(date: string) {
  return new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', second: '2-digit' })
    .format(new Date(date))
}
