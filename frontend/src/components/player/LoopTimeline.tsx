import { MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import './LoopTimeline.css'

export function formatTime(seconds: number) {
  return `${Math.floor(seconds / 60)}:${String(Math.floor(seconds % 60)).padStart(2, '0')}`
}

interface LoopTimelineProps {
  duration: number
  position: number
  enabled: boolean
  start: number
  end: number
  onChange: (start: number, end: number) => void
  onSeek: (position: number) => void
}

export default function LoopTimeline({
  duration, position, enabled, start, end, onChange, onSeek,
}: LoopTimelineProps) {
  const percent = (time: number) => `${time / duration * 100}%`
  return (
    <div className="loop-timeline">
      <div className="loop-timeline__ruler" aria-hidden="true">
        <span>0:00</span>
        <span>{formatTime(duration)}</span>
      </div>
      <input
        className="loop-timeline__seek"
        type="range"
        aria-label="Перемотка"
        aria-valuetext={formatTime(position)}
        min={0}
        max={duration}
        step={0.01}
        value={position}
        onChange={(event) => onSeek(event.currentTarget.valueAsNumber)}
      />
      {enabled && (
        <>
          <div
            className="loop-timeline__selection"
            style={{ left: percent(start), width: percent(end - start) }}
          />
          <input
            className="loop-timeline__range"
            type="range"
            aria-label="Точка A"
            min={0}
            max={duration}
            step={0.01}
            value={start}
            onChange={(event) => onChange(Math.min(event.currentTarget.valueAsNumber, end - MIN_LOOP_DURATION), end)}
          />
          <input
            className="loop-timeline__range"
            type="range"
            aria-label="Точка B"
            min={0}
            max={duration}
            step={0.01}
            value={end}
            onChange={(event) => onChange(start, Math.max(event.currentTarget.valueAsNumber, start + MIN_LOOP_DURATION))}
          />
        </>
      )}
      <div className="loop-timeline__playhead" style={{ left: percent(position) }} />
    </div>
  )
}
