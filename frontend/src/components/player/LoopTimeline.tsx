import { useEffect, useRef, useState, type PointerEvent } from 'react'
import { MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import './LoopTimeline.css'

const loopHandles = ['A', 'B'] as const
type LoopHandle = typeof loopHandles[number]
const rulerIntervals = [0.05, 0.1, 0.2, 0.5, 1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 900, 1800, 3600]

export function formatTime(seconds: number, fractionDigits = 0) {
  const scale = 10 ** fractionDigits
  const ticks = Math.floor(seconds * scale + 1e-7)
  const minutes = Math.floor(ticks / (60 * scale))
  const secondsText = ((ticks % (60 * scale)) / scale).toFixed(fractionDigits)
  return `${minutes}:${secondsText.padStart(fractionDigits ? fractionDigits + 3 : 2, '0')}`
}

interface LoopTimelineProps {
  duration: number
  viewStart: number
  viewDuration: number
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
  onSeek: (position: number) => void
  onPointerSeek: (position: number, resumePlayback: boolean) => void
  onZoom: (factor: number, anchorRatio: number) => void
  onPan: (viewFraction: number) => void
}

export default function LoopTimeline({
  duration, viewStart, viewDuration, position, dragPosition, onDragPositionChange, onScrubbingChange,
  playing, disabled, enabled, start, end, onChange, onSeek, onPointerSeek, onZoom, onPan,
}: LoopTimelineProps) {
  const timeline = useRef<HTMLDivElement>(null)
  const seekInput = useRef<HTMLInputElement>(null)
  const drag = useRef<{ pointer: number; offset: number; lastTime: number; moved: boolean; resumePlayback: boolean } | null>(null)
  const loopDrag = useRef<{ pointer: number; anchor: number; offset: number; isStart: boolean } | null>(null)
  const [startHandle, setStartHandle] = useState<LoopHandle>('A')
  const [rulerWidth, setRulerWidth] = useState(0)
  const displayedPosition = dragPosition ?? position
  const viewEnd = Math.min(duration, viewStart + viewDuration)
  const atTrackEnd = duration - viewEnd < 1e-7
  const zoomed = viewDuration < duration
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

  useEffect(() => {
    const element = timeline.current
    if (!element) return

    const handleWheel = (event: WheelEvent) => {
      const unit = event.deltaMode
      const zooming = event.ctrlKey || event.metaKey
      const horizontal = event.shiftKey || Math.abs(event.deltaX) > Math.abs(event.deltaY)
      if (!zooming && (!zoomed || !horizontal)) return

      event.preventDefault()
      if (drag.current || loopDrag.current) return
      const { left, width } = element.getBoundingClientRect()
      if (!width) return

      const pixelsPerUnit = [1, 16, width][unit] ?? 1
      if (zooming) {
        const delta = Math.min(240, Math.max(-240, event.deltaY * pixelsPerUnit))
        const anchor = Math.min(1, Math.max(0, (event.clientX - left) / width))
        onZoom(Math.exp(-delta / 240), anchor)
      } else {
        onPan((event.deltaX || event.deltaY) * pixelsPerUnit / width)
      }
    }

    element.addEventListener('wheel', handleWheel, { passive: false })
    return () => element.removeEventListener('wheel', handleWheel)
  }, [onZoom, onPan, zoomed])

  const flushSeek = () => {
    if (frame.current !== null) window.cancelAnimationFrame(frame.current)
    frame.current = null
    const time = pending.current
    pending.current = null
    const active = drag.current
    if (time !== null && active) onPointerSeek(time, active.resumePlayback)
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
    return viewStart + (clientX - rect.left) / rect.width * viewDuration
  }

  const clampToView = (time: number) => Math.min(viewEnd, Math.max(viewStart, time))

  const clampSeekTime = (time: number) => {
    const lower = enabled ? start : 0
    const upper = enabled ? end : duration
    return Math.min(upper, Math.max(lower, clampToView(time)))
  }

  const beginSeek = (event: PointerEvent<HTMLElement>, grabPlayhead = false) => {
    const input = seekInput.current
    if (!input || disabled || event.button !== 0 || drag.current) return
    event.preventDefault()
    input.focus({ preventScroll: true })
    input.setPointerCapture(event.pointerId)

    const pointerTime = timeAt(event.clientX)
    const time = clampSeekTime(grabPlayhead ? displayedPosition : pointerTime)
    const offset = grabPlayhead ? time - pointerTime : 0
    drag.current = { pointer: event.pointerId, offset, lastTime: time, moved: false, resumePlayback: playing }
    onDragPositionChange(time)
    onPointerSeek(time, playing)
  }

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

  const percent = (time: number) => `${(time - viewStart) / viewDuration * 100}%`
  const labelGap = Math.max(76, rulerWidth / 8)
  const idealStep = Math.max(zoomed ? 0 : 1, viewDuration * labelGap / Math.max(rulerWidth, 1))
  const labelStep = rulerIntervals.find((interval) => interval >= idealStep) ?? Math.ceil(idealStep / 3600) * 3600
  const labelPrecision = labelStep < 0.1 ? 2 : Number(labelStep < 1)
  const firstLabel = Math.floor(viewStart / labelStep) + 1
  const labelCount = Math.max(0, Math.ceil(viewEnd / labelStep) - firstLabel)
  const labels = Array.from({ length: labelCount }, (_, index) => (firstLabel + index) * labelStep).filter((time) => {
    const roomAtStart = (time - viewStart) / viewDuration * rulerWidth
    const roomAtEnd = rulerWidth - roomAtStart
    return roomAtStart >= (viewStart === 0 ? 64 : 31) && roomAtEnd >= (atTrackEnd ? 64 : 31)
  })
  if (viewStart === 0) labels.unshift(0)
  if (atTrackEnd) labels.push(duration)

  const selectionStart = Math.max(viewStart, start)
  const selectionEnd = Math.min(viewEnd, end)
  return (
    <div className="loop-timeline" ref={timeline}>
      <div className="loop-timeline__ruler" aria-hidden="true">
        {labels.map((time) => (
          <div
            key={time}
            className="loop-timeline__tick"
            data-edge={time === 0 ? 'start' : time === duration ? 'end' : undefined}
            style={{ left: percent(time) }}
          >
            <span>{formatTime(time, labelPrecision)}</span>
          </div>
        ))}
        {labels.slice(1).map((time, index) => (
          <div
            key={`midpoint-${time}`}
            className="loop-timeline__tick loop-timeline__tick--midpoint"
            style={{ left: percent((labels[index] + time) / 2) }}
          />
        ))}
      </div>
      <input
        ref={seekInput}
        className="loop-timeline__seek"
        type="range"
        aria-label="Перемотка"
        aria-valuetext={formatTime(displayedPosition, zoomed ? 2 : 0)}
        disabled={disabled}
        min={0}
        max={duration}
        step={0.01}
        value={displayedPosition}
        onPointerDown={(event) => beginSeek(event)}
        onPointerMove={(event) => {
          const active = drag.current
          if (!active || active.pointer !== event.pointerId || disabled) return
          const time = clampSeekTime(timeAt(event.clientX) + active.offset)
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
          {selectionEnd > selectionStart && (
            <div
              className="loop-timeline__selection"
              style={{ left: percent(selectionStart), right: `${(viewEnd - selectionEnd) / viewDuration * 100}%` }}
              data-start-visible={start >= viewStart}
              data-end-visible={end <= viewEnd}
            />
          )}
          {loopHandles.map((handle) => {
            const isStart = startHandle === handle
            const time = isStart ? start : end
            if (time < viewStart || time > viewEnd) return null
            const anchor = isStart ? end : start
            return (
              <input
                key={handle}
                className="loop-timeline__range"
                type="range"
                aria-label={`Точка ${handle}`}
                aria-valuetext={formatTime(time)}
                disabled={disabled}
                min={viewStart}
                max={viewEnd}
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
                  const time = clampToView(timeAt(event.clientX) + active.offset)
                  active.isStart = moveLoopHandle(handle, time, active.anchor, active.isStart)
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
      {displayedPosition >= viewStart && displayedPosition <= viewEnd && (
        <div
          className="loop-timeline__playhead"
          style={{ left: percent(displayedPosition) }}
          aria-hidden="true"
          onPointerDown={(event) => beginSeek(event, true)}
        />
      )}
    </div>
  )
}
