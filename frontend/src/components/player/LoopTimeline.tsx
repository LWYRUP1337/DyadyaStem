import { useEffect, useRef, useState } from 'react'
import { MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import './LoopTimeline.css'

const loopHandles = ['A', 'B'] as const
type LoopHandle = typeof loopHandles[number]
const rulerIntervals = [1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 900, 1800, 3600]

export function formatTime(seconds: number) {
  return `${Math.floor(seconds / 60)}:${String(Math.floor(seconds % 60)).padStart(2, '0')}`
}

interface LoopTimelineProps {
  duration: number
  position: number
  dragPosition: number | null
  onDragPositionChange: (position: number | null) => void
  onScrubbingChange: (enabled: boolean) => void
  playing: boolean
  disabled: boolean
  enabled: boolean
  start: number
  end: number
  onChange: (start: number, end: number) => void
  onSeek: (position: number, resumePlayback?: boolean) => void
}

export default function LoopTimeline({
  duration, position, dragPosition, onDragPositionChange, onScrubbingChange,
  playing, disabled, enabled, start, end, onChange, onSeek,
}: LoopTimelineProps) {
  const timeline = useRef<HTMLDivElement>(null)
  const drag = useRef<{ pointer: number; lastTime: number; moved: boolean; resumePlayback: boolean } | null>(null)
  const loopDrag = useRef<{ pointer: number; anchor: number; offset: number; isStart: boolean } | null>(null)
  const [startHandle, setStartHandle] = useState<LoopHandle>('A')
  const [rulerWidth, setRulerWidth] = useState(0)
  const displayedPosition = dragPosition ?? position
  const pending = useRef<number | null>(null)
  const frame = useRef<number | null>(null)

  useEffect(() => () => {
    if (frame.current !== null) window.cancelAnimationFrame(frame.current)
  }, [])

  useEffect(() => {
    const element = timeline.current
    if (!element) return
    const observer = new ResizeObserver(([entry]) => setRulerWidth(entry.contentRect.width))
    observer.observe(element)
    return () => observer.disconnect()
  }, [])

  const flushSeek = () => {
    if (frame.current !== null) window.cancelAnimationFrame(frame.current)
    frame.current = null
    const time = pending.current
    pending.current = null
    if (time !== null) onSeek(time, drag.current?.resumePlayback)
  }

  const finishDrag = (pointer: number) => {
    const active = drag.current
    if (!active || active.pointer !== pointer) return
    flushSeek()
    if (active.moved) onScrubbingChange(false)
    drag.current = null
    onDragPositionChange(null)
  }

  const timeAt = (clientX: number) => {
    const rect = timeline.current!.getBoundingClientRect()
    return (clientX - rect.left) / rect.width * duration
  }

  const seekTimeAt = (clientX: number) => Math.min(duration, Math.max(0, timeAt(clientX)))

  const moveLoopHandle = (handle: LoopHandle, time: number, anchor: number, isStart: boolean) => {
    const latestStart = anchor - MIN_LOOP_DURATION
    let earliestEnd = anchor + MIN_LOOP_DURATION
    // Keep a full second even if adding one rounded down at this magnitude.
    if (earliestEnd - anchor < MIN_LOOP_DURATION) earliestEnd += earliestEnd * Number.EPSILON

    if (isStart && time >= earliestEnd && earliestEnd <= duration) isStart = false
    else if (!isStart && time <= latestStart && latestStart >= 0) isStart = true

    setStartHandle(isStart ? handle : handle === 'A' ? 'B' : 'A')
    const nextStart = isStart ? Math.max(0, Math.min(time, latestStart)) : anchor
    const nextEnd = isStart ? anchor : Math.min(duration, Math.max(time, earliestEnd))
    if (nextStart !== start || nextEnd !== end) onChange(nextStart, nextEnd)
    return isStart
  }

  const percent = (time: number) => `${time / duration * 100}%`
  const labelGap = Math.max(94, rulerWidth / 5)
  const idealStep = duration * labelGap / Math.max(rulerWidth, 1)
  const labelStep = rulerIntervals.find((interval) => interval >= idealStep) ?? Math.ceil(idealStep / 3600) * 3600
  const subdivisions = 4
  const tickStep = labelStep / subdivisions
  return (
    <div className="loop-timeline" ref={timeline}>
      <div className="loop-timeline__ruler" aria-hidden="true">
        <span className="loop-timeline__start-label">0:00</span>
        {Array.from({ length: Math.ceil(duration / tickStep) - 1 }, (_, index) => {
          const tick = index + 1
          const time = tick * tickStep
          const major = tick % subdivisions === 0
          const roomAtEnd = (duration - time) / duration * rulerWidth
          if (roomAtEnd < 8) return null
          return (
            <div key={time} className={major ? 'loop-timeline__tick loop-timeline__tick--major' : 'loop-timeline__tick'} style={{ left: percent(time) }}>
              {major && roomAtEnd >= 72 && <span>{formatTime(time)}</span>}
            </div>
          )
        })}
        <span className="loop-timeline__end-label">{formatTime(duration)}</span>
      </div>
      <input
        className="loop-timeline__seek"
        type="range"
        aria-label="Перемотка"
        aria-valuetext={formatTime(displayedPosition)}
        disabled={disabled}
        min={0}
        max={duration}
        step={0.01}
        value={displayedPosition}
        onPointerDown={(event) => {
          if (event.button !== 0 || drag.current) return
          event.preventDefault()
          event.currentTarget.focus({ preventScroll: true })
          event.currentTarget.setPointerCapture(event.pointerId)
          const time = seekTimeAt(event.clientX)
          drag.current = { pointer: event.pointerId, lastTime: time, moved: false, resumePlayback: playing }
          onDragPositionChange(time)
          onSeek(time, playing)
        }}
        onPointerMove={(event) => {
          const active = drag.current
          if (!active || active.pointer !== event.pointerId || disabled) return
          const time = seekTimeAt(event.clientX)
          if (active.lastTime === time) return
          if (!active.moved) {
            active.moved = true
            onScrubbingChange(true)
          }
          active.lastTime = time
          onDragPositionChange(time)
          pending.current = time
          if (frame.current === null) frame.current = window.requestAnimationFrame(flushSeek)
        }}
        onPointerUp={(event) => finishDrag(event.pointerId)}
        onPointerCancel={(event) => finishDrag(event.pointerId)}
        onLostPointerCapture={(event) => finishDrag(event.pointerId)}
        onBlur={() => {
          if (drag.current) finishDrag(drag.current.pointer)
        }}
        onChange={(event) => {
          if (!drag.current) onSeek(event.currentTarget.valueAsNumber)
        }}
      />
      {enabled && (
        <>
          <div
            className="loop-timeline__selection"
            style={{ left: percent(start), width: percent(end - start) }}
          />
          {loopHandles.map((handle) => {
            const isStart = startHandle === handle
            const time = isStart ? start : end
            const anchor = isStart ? end : start
            return (
              <input
                key={handle}
                className="loop-timeline__range"
                type="range"
                aria-label={`Точка ${handle}`}
                aria-valuetext={formatTime(time)}
                disabled={disabled}
                min={0}
                max={duration}
                step={0.01}
                value={time}
                onPointerDown={(event) => {
                  if (event.button !== 0 || loopDrag.current) return
                  event.preventDefault()
                  event.currentTarget.focus({ preventScroll: true })
                  event.currentTarget.setPointerCapture(event.pointerId)
                  loopDrag.current = { pointer: event.pointerId, anchor, offset: time - timeAt(event.clientX), isStart }
                }}
                onPointerMove={(event) => {
                  const active = loopDrag.current
                  if (!active || active.pointer !== event.pointerId || disabled) return
                  active.isStart = moveLoopHandle(handle, timeAt(event.clientX) + active.offset, active.anchor, active.isStart)
                }}
                onLostPointerCapture={(event) => {
                  if (loopDrag.current?.pointer === event.pointerId) loopDrag.current = null
                }}
                onChange={(event) => {
                  if (!loopDrag.current) moveLoopHandle(handle, event.currentTarget.valueAsNumber, anchor, isStart)
                }}
              />
            )
          })}
        </>
      )}
      <div className="loop-timeline__playhead" style={{ left: percent(displayedPosition) }} />
    </div>
  )
}
