import { MouseEvent, useEffect, useRef } from 'react'
import './Waveform.css'

interface WaveformProps {
  peaks: Float32Array
  duration: number
  position: number
  onSeek: (position: number) => void
}

export default function Waveform({ peaks, duration, position, onSeek }: WaveformProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return

    const width = canvas.clientWidth
    const height = canvas.clientHeight
    const pixelRatio = window.devicePixelRatio || 1

    canvas.width = width * pixelRatio
    canvas.height = height * pixelRatio

    const context = canvas.getContext('2d')
    if (!context) return

    context.scale(pixelRatio, pixelRatio)
    context.fillStyle = '#718086'

    const barWidth = width / peaks.length
    peaks.forEach((peak, index) => {
      const barHeight = Math.max(1, peak * height)
      context.fillRect(
        index * barWidth,
        (height - barHeight) / 2,
        Math.max(1, barWidth * 0.7),
        barHeight,
      )
    })

    const progress = duration > 0 ? Math.min(Math.max(position / duration, 0), 1) : 0
    context.fillStyle = '#73fbc5'
    context.fillRect(progress * width, 0, 2, height)
  }, [duration, peaks, position])

  const handleClick = (event: MouseEvent<HTMLCanvasElement>) => {
    const bounds = event.currentTarget.getBoundingClientRect()
    const progress = (event.clientX - bounds.left) / bounds.width
    onSeek(progress * duration)
  }

  return (
    <canvas
      ref={canvasRef}
      className="waveform"
      aria-label="Волноформа дорожки"
      onClick={handleClick}
    />
  )
}
