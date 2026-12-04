import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getProject } from '../../api/projects'
import { workspaceState } from '../../api/state'
import { AudioEngine, MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import LoopTimeline from '../../components/player/LoopTimeline'
import SpeedRampPopup from '../../components/player/SpeedRampPopup'
import Waveform from '../../components/player/Waveform'
import type { ProjectDetail, SpeedRampConfig } from '../../types'
import '../../components/common/ConfirmModal.css'
import './WorkspacePage.css'

export default function WorkspacePage() {
  const { id } = useParams()
  const engineRef = useRef<AudioEngine | null>(null)
  const stateRef = useRef<ReturnType<typeof workspaceState> | null>(null)
  const loopUpdateTimerRef = useRef<number | null>(null)
  const bpmRef = useRef<HTMLDialogElement>(null)
  const tempoRef = useRef(1)
  const [project, setProject] = useState<ProjectDetail | null>(null)
  const [peaks, setPeaks] = useState<Record<string, Float32Array>>({})
  const [duration, setDuration] = useState(0)
  const [position, setPosition] = useState(0)
  const [playing, setPlaying] = useState(false)
  const [loopEnabled, setLoopEnabled] = useState(false)
  const [loopStart, setLoopStart] = useState(0)
  const [loopEnd, setLoopEnd] = useState(1)
  const [tempo, setTempo] = useState(100)
  const [speedRamp, setSpeedRamp] = useState<SpeedRampConfig | null>(null)
  const [error, setError] = useState('')

  const syncTempo = (ratio: number) => {
    if (tempoRef.current === ratio) return
    tempoRef.current = ratio
    setTempo(ratio * 100)
    stateRef.current?.update({ tempo_ratio: ratio })
  }

  useEffect(() => {
    if (!id) return

    const engine = new AudioEngine()
    const settings = workspaceState(id)
    engineRef.current = engine
    stateRef.current = settings
    tempoRef.current = engine.tempo
    setProject(null)
    setDuration(0)
    setPosition(0)
    setPlaying(false)
    setLoopEnabled(false)
    setSpeedRamp(null)
    setError('')
    let cancelled = false

    async function load(projectId: string) {
      let loadedProject = await getProject(projectId)
      if (cancelled) return

      if (loadedProject.status !== 'ready') {
        setProject(loadedProject)
        return
      }

      try {
        await engine.loadTracks(loadedProject.tracks)
      } catch {
        if (cancelled) return
        loadedProject = await getProject(projectId)
        if (cancelled) return
        if (loadedProject.status !== 'ready') {
          setProject(loadedProject)
          return
        }
        await engine.loadTracks(loadedProject.tracks)
      }

      if (cancelled) return
      const state = await settings.load()
      if (cancelled) return
      void settings.flush()

      const tempoRatio = Math.min(8, Math.max(0.1, state.tempo_ratio))
      engine.setTempo(tempoRatio)
      engine.setSpeedRamp(state.speed_ramp_config)
      engine.setMasterVolume(state.master_volume)
      for (const track of loadedProject.tracks) {
        const mix = state.stem_volumes?.[track.stem_type]
        if (!mix) continue
        engine.setTrackVolume(track.id, mix.volume)
        engine.setMuted(track.id, mix.muted)
        engine.setSolo(track.id, mix.solo)
      }

      const start = state.loop_start
      const end = state.loop_end === null ? null : Math.min(state.loop_end, engine.duration)
      if (start !== null && end !== null && end - start >= MIN_LOOP_DURATION) {
        await engine.setLoop(start, end)
        if (cancelled) return
        setLoopStart(start)
        setLoopEnd(end)
        setLoopEnabled(true)
      } else {
        setLoopStart(0)
        setLoopEnd(Math.min(10, engine.duration))
      }

      setPeaks(
        Object.fromEntries(
          loadedProject.tracks.map((track) => [track.id, engine.getPeaks(track.id)]),
        ),
      )
      setDuration(engine.duration)
      tempoRef.current = tempoRatio
      setTempo(tempoRatio * 100)
      setSpeedRamp(state.speed_ramp_config)
      setProject(loadedProject)
    }

    void load(id).catch(() => {
      if (!cancelled) setError('Не удалось загрузить проект')
    })

    const flush = () => void settings.flush(true)
    const saveWhenHidden = () => {
      if (document.visibilityState === 'hidden') flush()
    }
    window.addEventListener('pagehide', flush)
    document.addEventListener('visibilitychange', saveWhenHidden)

    const positionTimer = window.setInterval(() => {
      const nextPosition = engine.getPosition()
      setPosition(nextPosition)
      syncTempo(engine.tempo)
      if (engine.duration > 0 && nextPosition >= engine.duration) setPlaying(false)
    }, 50)

    return () => {
      cancelled = true
      window.removeEventListener('pagehide', flush)
      document.removeEventListener('visibilitychange', saveWhenHidden)
      flush()
      window.clearInterval(positionTimer)
      if (loopUpdateTimerRef.current !== null) {
        window.clearTimeout(loopUpdateTimerRef.current)
      }
      engineRef.current = null
      stateRef.current = null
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
    const settings = stateRef.current
    if (!engine || !settings || duration < MIN_LOOP_DURATION) return

    if (loopEnabled) {
      if (loopUpdateTimerRef.current !== null) {
        window.clearTimeout(loopUpdateTimerRef.current)
        loopUpdateTimerRef.current = null
      }
      await engine.clearLoop()
      setLoopEnabled(false)
      if (settings.activeFragmentId === null) {
        settings.update({ loop_start: null, loop_end: null })
      }
    } else {
      await engine.setLoop(loopStart, loopEnd)
      setLoopEnabled(true)
      settings.update({ loop_start: loopStart, loop_end: loopEnd })
    }
  }

  const changeLoop = (start: number, end: number) => {
    if (end - start < MIN_LOOP_DURATION) return
    setLoopStart(start)
    setLoopEnd(end)

    if (!loopEnabled) return
    stateRef.current?.update({ loop_start: start, loop_end: end })
    if (loopUpdateTimerRef.current !== null) {
      window.clearTimeout(loopUpdateTimerRef.current)
    }
    loopUpdateTimerRef.current = window.setTimeout(() => {
      loopUpdateTimerRef.current = null
      void engineRef.current?.setLoop(start, end)
    }, 100)
  }

  const changeTempo = (percent: number) => {
    const engine = engineRef.current
    if (!engine) return
    engine.setTempo(percent / 100)
    syncTempo(engine.tempo)
  }

  const changeSpeedRamp = (config: SpeedRampConfig | null) => {
    engineRef.current?.setSpeedRamp(config)
    setSpeedRamp(config)
    stateRef.current?.update({ speed_ramp_config: config })
  }

  if (error) return <p className="workspace__message">{error}</p>
  if (!project) return <p className="workspace__message">Загрузка...</p>

  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 18
  const displayName = isNameTruncated ? nameCharacters.slice(0, 15).join('') + '...' : project.name
  const tempoPercent = Number(tempo.toFixed(2))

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
          className={tempoPercent === 100 ? 'workspace__button' : 'workspace__button workspace__button--active'}
          type="button"
          disabled={duration === 0}
          aria-haspopup="dialog"
          onClick={() => bpmRef.current?.showModal()}
        >
          BPM
        </button>
        <SpeedRampPopup
          config={speedRamp}
          disabled={duration < MIN_LOOP_DURATION}
          onChange={changeSpeedRamp}
        />
      </div>

      <dialog className="workspace__popup" ref={bpmRef} aria-label="BPM">
        <label>
          Скорость: {tempoPercent}%
          <input
            type="range"
            min={Math.min(70, Math.floor(tempo))}
            max={loopEnabled && speedRamp ? speedRamp.max_percent : Math.max(130, Math.ceil(tempo))}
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
