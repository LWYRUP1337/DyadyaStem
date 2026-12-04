import { MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import './LoopTimeline.css'

interface LoopTimelineProps {
  duration: number
  start: number
  end: number
  onChange: (start: number, end: number) => void
}

export default function LoopTimeline({
  duration,
  start,
  end,
  onChange,
}: LoopTimelineProps) {
  const startPercent = (start / duration) * 100
  const endPercent = (end / duration) * 100

  return (
    <div className="loop-timeline">
      <div className="loop-timeline__line" />
      <div
        className="loop-timeline__selection"
        style={{ left: `${startPercent}%`, width: `${endPercent - startPercent}%` }}
      />
      <span className="loop-timeline__label" style={{ left: `${startPercent}%` }}>
        A
      </span>
      <span className="loop-timeline__label" style={{ left: `${endPercent}%` }}>
        B
      </span>
      <input
        className="loop-timeline__range loop-timeline__range--start"
        type="range"
        aria-label="Точка A"
        min={0}
        max={duration}
        step={0.01}
        value={start}
        onChange={(event) =>
          onChange(Math.min(Number(event.target.value), end - MIN_LOOP_DURATION), end)
        }
      />
      <input
        className="loop-timeline__range loop-timeline__range--end"
        type="range"
        aria-label="Точка B"
        min={0}
        max={duration}
        step={0.01}
        value={end}
        onChange={(event) =>
          onChange(start, Math.max(Number(event.target.value), start + MIN_LOOP_DURATION))
        }
      />
    </div>
  )
}
