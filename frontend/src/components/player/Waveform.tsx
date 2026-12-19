import { memo, useEffect, useRef } from 'react'
import type { WaveformPeaks } from '../../audio/AudioEngine'
import './Waveform.css'

interface Props {
  peaks: WaveformPeaks
  viewStart: number
  viewDuration: number
  loopClip?: string
}

export default memo(function Waveform({ peaks, viewStart, viewDuration, loopClip }: Props) {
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
      if (!canvas.width || !canvas.height || !peaks.values.length || viewDuration <= 0) return
      context.scale(canvas.width / width, canvas.height / height)

      const count = Math.max(1, Math.round(width / 3))
      const step = width / count
      const barWidth = step * 0.65
      const peaksPerBar = viewDuration / count / peaks.secondsPerPeak
      const firstPeak = viewStart / peaks.secondsPerPeak
      context.fillStyle = '#929292'
      for (let column = 0; column < count; column++) {
        const start = Math.floor(firstPeak + column * peaksPerBar)
        const end = Math.min(peaks.values.length, Math.ceil(firstPeak + (column + 1) * peaksPerBar))
        let peak = 0
        for (let index = start; index < end; index++) peak = Math.max(peak, peaks.values[index])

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
  }, [peaks, viewStart, viewDuration])

  return (
    <div className="waveform" ref={rootRef}>
      <canvas ref={canvasRef} aria-label="Волновая форма дорожки" />
      <canvas ref={selectionRef} aria-hidden="true" hidden={!loopClip} style={{ clipPath: loopClip }} />
    </div>
  )
})
