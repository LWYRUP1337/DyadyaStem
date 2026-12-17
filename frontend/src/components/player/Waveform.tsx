import { useEffect, useRef } from 'react'
import './Waveform.css'

export default function Waveform({ peaks, loopClip }: { peaks: Float32Array; loopClip?: string }) {
  const rootRef = useRef<HTMLDivElement>(null)
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const selectionRef = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const root = rootRef.current
    const canvas = canvasRef.current
    const selection = selectionRef.current
    const context = canvas?.getContext('2d')
    const selectionContext = selection?.getContext('2d')
    if (!root || !canvas || !context || !selection || !selectionContext) return

    const observer = new ResizeObserver(([entry]) => {
      const { width, height } = entry.contentRect
      const ratio = window.devicePixelRatio
      canvas.width = Math.round(width * ratio)
      canvas.height = Math.round(height * ratio)
      selection.width = canvas.width
      selection.height = canvas.height
      if (!canvas.width || !canvas.height) return
      context.scale(canvas.width / width, canvas.height / height)

      if (!peaks.length) return

      const count = Math.min(peaks.length, Math.max(1, Math.round(width / 3)))
      const step = width / count
      const barWidth = step * 0.65
      context.fillStyle = '#929292'
      for (let column = 0; column < count; column++) {
        const start = Math.floor(column * peaks.length / count)
        const end = Math.floor((column + 1) * peaks.length / count)
        let peak = 0
        for (let index = start; index < end; index++) peak = Math.max(peak, peaks[index])

        const barHeight = peak * height * 0.72
        if (barHeight < 1) continue
        const x = (column + 0.5) * step - barWidth / 2
        context.fillRect(x, (height - barHeight) / 2, barWidth, barHeight)
      }

      // Reuse the wave pixels so dragging the loop only changes the CSS clip.
      selectionContext.drawImage(canvas, 0, 0)
      selectionContext.globalCompositeOperation = 'source-in'
      selectionContext.fillStyle = '#8cc9b4'
      selectionContext.fillRect(0, 0, selection.width, selection.height)
    })
    observer.observe(root)
    return () => observer.disconnect()
  }, [peaks])

  return (
    <div className="waveform" ref={rootRef}>
      <canvas ref={canvasRef} aria-label="Волновая форма дорожки" />
      <canvas ref={selectionRef} aria-hidden="true" hidden={!loopClip} style={{ clipPath: loopClip }} />
    </div>
  )
}
