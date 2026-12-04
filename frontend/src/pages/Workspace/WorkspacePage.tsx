import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getProject } from '../../api/projects'
import { AudioEngine } from '../../audio/AudioEngine'
import LoopTimeline from '../../components/player/LoopTimeline'
import Waveform from '../../components/player/Waveform'
import type { ProjectDetail } from '../../types'
import '../../components/common/ConfirmModal.css'
import './WorkspacePage.css'

export default function WorkspacePage() {
  const { id } = useParams()
  const engineRef = useRef<AudioEngine | null>(null)
  const loopUpdateTimerRef = useRef<number | null>(null)
  const bpmRef = useRef<HTMLDialogElement>(null)
  const [project, setProject] = useState<ProjectDetail | null>(null)
  const [peaks, setPeaks] = useState<Record<string, Float32Array>>({})
  const [duration, setDuration] = useState(0)
  const [position, setPosition] = useState(0)
  const [playing, setPlaying] = useState(false)
  const [loopEnabled, setLoopEnabled] = useState(false)
  const [loopStart, setLoopStart] = useState(0)
  const [loopEnd, setLoopEnd] = useState(1)
  const [tempo, setTempo] = useState(100)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!id) return

    const engine = new AudioEngine()
    engineRef.current = engine
    setTempo(100)
    let cancelled = false

    getProject(id)
      .then(async (loadedProject) => {
        if (cancelled) return

        setProject(loadedProject)
        await engine.loadTracks(
          loadedProject.tracks.map((track) => ({ id: track.id, url: track.url })),
        )

        if (cancelled) return

        setPeaks(
          Object.fromEntries(
            loadedProject.tracks.map((track) => [track.id, engine.getPeaks(track.id)]),
          ),
        )
        setDuration(engine.duration)
        setLoopEnd(Math.min(10, engine.duration))
      })
      .catch(() => {
        if (!cancelled) setError('Не удалось загрузить дорожки')
      })

    const positionTimer = window.setInterval(() => {
      const nextPosition = engine.getPosition()
      setPosition(nextPosition)
      if (engine.duration > 0 && nextPosition >= engine.duration) setPlaying(false)
    }, 50)

    return () => {
      cancelled = true
      window.clearInterval(positionTimer)
      if (loopUpdateTimerRef.current !== null) {
        window.clearTimeout(loopUpdateTimerRef.current)
      }
      engineRef.current = null
      void engine.destroy()
    }
  }, [id])

  const togglePlayback = async () => {
    const engine = engineRef.current
    if (!engine || engine.duration === 0) return

    if (playing) {
      engine.pause()
      setPlaying(false)
    } else {
      await engine.play()
      setPlaying(true)
    }
  }

  const seek = async (nextPosition: number) => {
    const engine = engineRef.current
    if (!engine) return

    await engine.seek(nextPosition)
    setPosition(engine.getPosition())
  }

  const toggleLoop = async () => {
    const engine = engineRef.current
    if (!engine || duration < 1) return

    if (loopEnabled) {
      if (loopUpdateTimerRef.current !== null) {
        window.clearTimeout(loopUpdateTimerRef.current)
        loopUpdateTimerRef.current = null
      }
      await engine.clearLoop()
      setLoopEnabled(false)
    } else {
      await engine.setLoop(loopStart, loopEnd)
      setLoopEnabled(true)
    }
  }

  const changeLoop = (start: number, end: number) => {
    setLoopStart(start)
    setLoopEnd(end)

    if (!loopEnabled) return
    if (loopUpdateTimerRef.current !== null) {
      window.clearTimeout(loopUpdateTimerRef.current)
    }
    loopUpdateTimerRef.current = window.setTimeout(() => {
      loopUpdateTimerRef.current = null
      void engineRef.current?.setLoop(start, end)
    }, 100)
  }

  const changeTempo = (percent: number) => {
    engineRef.current?.setTempo(percent / 100)
    setTempo(percent)
  }

  if (error) return <p className="workspace__message">{error}</p>
  if (!project) return <p className="workspace__message">Загрузка...</p>

  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 18
  const displayName = isNameTruncated ? nameCharacters.slice(0, 15).join('') + '...' : project.name

  return (
    <main className="workspace">
      <h1 className="workspace__title" aria-label={isNameTruncated ? project.name : undefined}>
        {isNameTruncated ? (
          <span className="workspace__title-label tooltip-anchor">
            <span className="workspace__title-preview" tabIndex={0}>{displayName}</span>
            <span className="app-tooltip" aria-hidden="true">{project.name}</span>
          </span>
        ) : project.name}
      </h1>

      <div className="workspace__tracks">
        {project.tracks.map((track) => (
          <div className="workspace__track" key={track.id}>
            <span className="workspace__track-name">{track.stem_type}</span>
            {peaks[track.id] ? (
              <Waveform
                peaks={peaks[track.id]}
                duration={duration}
                position={position}
                onSeek={seek}
              />
            ) : (
              <span>Загрузка...</span>
            )}
          </div>
        ))}
      </div>

      {loopEnabled && (
        <div className="workspace__loop">
          <span>
            {loopStart.toFixed(2)}–{loopEnd.toFixed(2)} с
          </span>
          <LoopTimeline
            duration={duration}
            start={loopStart}
            end={loopEnd}
            onChange={changeLoop}
          />
        </div>
      )}

      <div className="workspace__controls">
        <button className="workspace__button" type="button" onClick={togglePlayback}>
          {playing ? 'Пауза' : 'Воспроизвести'}
        </button>
        <button className="workspace__button" type="button" onClick={toggleLoop}>
          {loopEnabled ? 'Выключить луп' : 'Включить луп'}
        </button>
        <button
          className="workspace__button"
          type="button"
          disabled={duration === 0}
          aria-haspopup="dialog"
          onClick={() => bpmRef.current?.showModal()}
        >
          BPM
        </button>
      </div>

      <dialog className="workspace__bpm" ref={bpmRef} aria-label="BPM">
        <label>
          Скорость: {tempo}%
          <input
            type="range"
            min={70}
            max={130}
            value={tempo}
            onChange={(event) => changeTempo(event.currentTarget.valueAsNumber)}
          />
        </label>
        <div className="modal__actions">
          <button className="modal__btn" type="button" onClick={() => changeTempo(100)}>
            Сброс
          </button>
          <button className="modal__btn" type="button" onClick={() => bpmRef.current?.close()}>
            Закрыть
          </button>
        </div>
      </dialog>
    </main>
  )
}
