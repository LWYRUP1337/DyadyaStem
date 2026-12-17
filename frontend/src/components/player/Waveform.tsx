import { useEffect, useRef } from 'react'
import './Waveform.css'

export default function Waveform({ peaks }: { peaks: Float32Array }) {
  const canvasRef = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const canvas = canvasRef.current
    const context = canvas?.getContext('2d')
    if (!canvas || !context) return

    const observer = new ResizeObserver(([entry]) => {
      const { width, height } = entry.contentRect
      const ratio = window.devicePixelRatio
      canvas.width = width * ratio
      canvas.height = height * ratio
      context.scale(ratio, ratio)
      context.fillStyle = '#4b635a'

      const count = Math.min(peaks.length, Math.round(width / 13.6))
      for (let i = 0; i < count; i++) {
        const samples = peaks.subarray(i * peaks.length / count, (i + 1) * peaks.length / count)
        const average = samples.reduce((sum, peak) => sum + peak, 0) / samples.length
        const bar = Math.max(2, average * height * 0.76)
        const x = 12 + (i + 0.5) * (width - 24) / count
        context.beginPath()
        context.roundRect(x - 3, (height - bar) / 2, 6, bar, 2)
        context.fill()
      }
    })
    observer.observe(canvas)
    return () => observer.disconnect()
  }, [peaks])

  return <canvas ref={canvasRef} className="waveform" aria-label="Волноформа дорожки" />
}
