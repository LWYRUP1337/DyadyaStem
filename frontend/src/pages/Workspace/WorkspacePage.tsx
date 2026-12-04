import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { createFragment, getFragments, nextFragmentName } from '../../api/fragments'
import { getProject } from '../../api/projects'
import { workspaceState } from '../../api/state'
import { AudioEngine, MIN_LOOP_DURATION } from '../../audio/AudioEngine'
import FragmentsSidebar from '../../components/fragments/FragmentsSidebar'
import LoopTimeline from '../../components/player/LoopTimeline'
import SpeedRampPopup from '../../components/player/SpeedRampPopup'
import Waveform from '../../components/player/Waveform'
import type { ProjectDetail, SpeedRampConfig, StemVolume, StemVolumes, Track, WorkspaceState } from '../../types'
import '../../components/common/ConfirmModal.css'
import './WorkspacePage.css'

const defaultMix: StemVolume = { volume: 1, muted: false, solo: false }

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
  const [masterVolume, setMasterVolume] = useState(1)
  const [stemVolumes, setStemVolumes] = useState<StemVolumes>({})
  const [activeId, setActiveId] = useState<string | null>(null)
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [fragmentRevision, setFragmentRevision] = useState(0)
  const [fragmentBusy, setFragmentBusy] = useState(false)
  const [fragmentError, setFragmentError] = useState('')
  const [error, setError] = useState('')

  const syncTempo = (ratio: number) => {
    if (tempoRef.current === ratio) return
    tempoRef.current = ratio
    setTempo(ratio * 100)
    stateRef.current?.update({ tempo_ratio: ratio })
  }

  const applyState = async (engine: AudioEngine, tracks: Track[], state: WorkspaceState) => {
    await engine.clearLoop()
    if (engineRef.current !== engine) return

    const ratio = Math.min(8, Math.max(0.1, state.tempo_ratio))
    engine.setTempo(ratio)
    engine.setSpeedRamp(state.speed_ramp_config)
    engine.setMasterVolume(state.master_volume)
    for (const track of tracks) {
      const mix = state.stem_volumes?.[track.stem_type] ?? defaultMix
      engine.setTrackVolume(track.id, mix.volume)
      engine.setMuted(track.id, mix.muted)
      engine.setSolo(track.id, mix.solo)
    }

    const start = state.loop_start
    const end = state.loop_end === null ? null : Math.min(state.loop_end, engine.duration)
    const loop = start !== null && end !== null && end - start >= MIN_LOOP_DURATION
    if (loop) await engine.setLoop(start, end)
    await engine.seek(loop ? start : 0)
    if (engineRef.current !== engine) return

    setLoopStart(loop ? start : 0)
    setLoopEnd(loop ? end : Math.min(10, engine.duration))
    setLoopEnabled(loop)
    setPosition(engine.getPosition())
    tempoRef.current = ratio
    setTempo(ratio * 100)
    setSpeedRamp(state.speed_ramp_config)
    setMasterVolume(state.master_volume)
    setStemVolumes(state.stem_volumes ?? {})
    setActiveId(state.active_fragment_id)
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
    setActiveId(null)
    setSidebarOpen(false)
    setFragmentBusy(false)
    setFragmentError('')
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

      await applyState(engine, loadedProject.tracks, state)
      if (cancelled) return

      setPeaks(
        Object.fromEntries(
          loadedProject.tracks.map((track) => [track.id, engine.getPeaks(track.id)]),
        ),
      )
      setDuration(engine.duration)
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
      setPlaying(engine.isPlaying)
    }, 50)

    return () => {
      cancelled = true
      window.removeEventListener('pagehide', flush)
      document.removeEventListener('visibilitychange', saveWhenHidden)
      flush()
      window.clearInterval(positionTimer)
      if (loopUpdateTimerRef.current !== null) {
        window.clearTimeout(loopUpdateTimerRef.current)
        loopUpdateTimerRef.current = null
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
      if (engineRef.current === engine) setPlaying(engine.isPlaying)
    }
  }

  const seek = async (nextPosition: number) => {
    const engine = engineRef.current
    if (!engine || fragmentBusy) return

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
    if (fragmentBusy || end - start < MIN_LOOP_DURATION) return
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

  const changeMasterVolume = (volume: number) => {
    engineRef.current?.setMasterVolume(volume)
    setMasterVolume(volume)
    stateRef.current?.update({ master_volume: volume })
  }

  const changeStemMix = (track: Track, change: Partial<StemVolume>) => {
    const engine = engineRef.current
    if (!engine) return
    const mix = { ...(stemVolumes[track.stem_type] ?? defaultMix), ...change }
    const next = { ...stemVolumes, [track.stem_type]: mix }
    if (change.volume !== undefined) engine.setTrackVolume(track.id, mix.volume)
    if (change.muted !== undefined) engine.setMuted(track.id, mix.muted)
    if (change.solo !== undefined) engine.setSolo(track.id, mix.solo)
    setStemVolumes(next)
    stateRef.current?.update({ stem_volumes: next })
  }

  const saveFragment = async () => {
    const engine = engineRef.current
    if (!project || !engine || !loopEnabled || fragmentBusy) return
    setFragmentBusy(true)
    setFragmentError('')
    const snapshot = {
      loop_start: loopStart,
      loop_end: loopEnd,
      master_volume: masterVolume,
      tempo_ratio: engine.tempo,
      stem_volumes: stemVolumes,
      speed_ramp_config: speedRamp,
    }

    try {
      const fragments = await getFragments(project.id)
      if (engineRef.current !== engine) return
      const name = nextFragmentName(fragments.map((fragment) => fragment.name))
      await createFragment(project.id, { ...snapshot, name })
      if (engineRef.current !== engine) return
      setSidebarOpen(true)
      setFragmentRevision((revision) => revision + 1)
    } catch {
      if (engineRef.current === engine) setFragmentError('Не удалось сохранить фрагмент')
    } finally {
      if (engineRef.current === engine) setFragmentBusy(false)
    }
  }

  const openFragment = async (fragmentId: string | null, deleted = false) => {
    const engine = engineRef.current
    const settings = stateRef.current
    if (!project || !engine || !settings || fragmentBusy || fragmentId === settings.activeFragmentId) return
    setFragmentBusy(true)
    setFragmentError('')
    if (loopUpdateTimerRef.current !== null) {
      window.clearTimeout(loopUpdateTimerRef.current)
      loopUpdateTimerRef.current = null
    }
    engine.pause()
    setPlaying(false)
    if (deleted) tempoRef.current = engine.tempo
    else syncTempo(engine.tempo)

    try {
      const state = await settings.activate(fragmentId, deleted)
      if (engineRef.current !== engine) return
      await applyState(engine, project.tracks, state)
      if (engineRef.current === engine) setFragmentRevision((revision) => revision + 1)
    } catch {
      if (engineRef.current === engine) setFragmentError('Не удалось переключить фрагмент')
    } finally {
      if (engineRef.current === engine) setFragmentBusy(false)
    }
  }

  if (error) return <p className="workspace__message">{error}</p>
  if (!project) return <p className="workspace__message">Загрузка...</p>

  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 18
  const displayName = isNameTruncated ? nameCharacters.slice(0, 15).join('') + '...' : project.name
  const tempoPercent = Number(tempo.toFixed(2))

  return (
    <main className={sidebarOpen ? 'workspace workspace--sidebar' : 'workspace'}>
      <div className="workspace__body">
        <div className="workspace__heading">
          <h1 className="workspace__title" aria-label={isNameTruncated ? project.name : undefined}>
            {isNameTruncated ? (
              <span className="workspace__title-label tooltip-anchor">
                <span className="workspace__title-preview" tabIndex={0}>{displayName}</span>
                <span className="app-tooltip" aria-hidden="true">{project.name}</span>
              </span>
            ) : project.name}
          </h1>
          <button
            className="workspace__button"
            type="button"
            aria-expanded={sidebarOpen}
            disabled={duration === 0 || fragmentBusy}
            onClick={() => setSidebarOpen(!sidebarOpen)}
          >
            Фрагменты
          </button>
        </div>

        <label className="workspace__master">
          Общая громкость
          <input
            type="range"
            min={0}
            max={1}
            step={0.01}
            value={masterVolume}
            disabled={fragmentBusy || duration === 0}
            onChange={(event) => changeMasterVolume(event.currentTarget.valueAsNumber)}
          />
        </label>

        <div className="workspace__tracks">
          {project.tracks.map((track) => {
            const mix = stemVolumes[track.stem_type] ?? defaultMix
            return (
              <div className="workspace__track" key={track.id}>
                <div className="workspace__mix">
                  <span className="workspace__track-name">{track.stem_type}</span>
                  <div className="workspace__mix-buttons">
                    <button
                      type="button"
                      aria-label={`Mute ${track.stem_type}`}
                      aria-pressed={mix.muted}
                      disabled={fragmentBusy}
                      onClick={() => changeStemMix(track, { muted: !mix.muted })}
                    >
                      Mute
                    </button>
                    <button
                      type="button"
                      aria-label={`Solo ${track.stem_type}`}
                      aria-pressed={mix.solo}
                      disabled={fragmentBusy}
                      onClick={() => changeStemMix(track, { solo: !mix.solo })}
                    >
                      Solo
                    </button>
                  </div>
                  <input
                    type="range"
                    aria-label={`Громкость ${track.stem_type}`}
                    min={0}
                    max={1}
                    step={0.01}
                    value={mix.volume}
                    disabled={fragmentBusy}
                    onChange={(event) => changeStemMix(track, { volume: event.currentTarget.valueAsNumber })}
                  />
                </div>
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
            )
          })}
        </div>

        {loopEnabled && (
          <div className="workspace__loop">
            <span className="workspace__loop-range">{loopStart.toFixed(2)}–{loopEnd.toFixed(2)} с</span>
            <LoopTimeline
              duration={duration}
              start={loopStart}
              end={loopEnd}
              onChange={changeLoop}
            />
            <button
              className="workspace__button workspace__loop-save"
              type="button"
              disabled={fragmentBusy}
              onClick={saveFragment}
            >
              Сохранить фрагмент
            </button>
          </div>
        )}

        <div className="workspace__controls">
          <button className="workspace__button" type="button" disabled={fragmentBusy || duration === 0} onClick={togglePlayback}>
            {playing ? 'Пауза' : 'Воспроизвести'}
          </button>
          <button className="workspace__button" type="button" disabled={fragmentBusy || duration < MIN_LOOP_DURATION} onClick={toggleLoop}>
            {loopEnabled ? 'Выключить луп' : 'Включить луп'}
          </button>
          <button
            className={tempoPercent === 100 ? 'workspace__button' : 'workspace__button workspace__button--active'}
            type="button"
            disabled={fragmentBusy || duration === 0}
            aria-haspopup="dialog"
            onClick={() => bpmRef.current?.showModal()}
          >
            BPM
          </button>
          <SpeedRampPopup
            config={speedRamp}
            disabled={fragmentBusy || duration < MIN_LOOP_DURATION}
            onChange={changeSpeedRamp}
          />
        </div>
        {fragmentError && <p className="workspace__error" role="alert">{fragmentError}</p>}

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
      </div>
      {sidebarOpen && (
        <div className="workspace__sidebar">
          <FragmentsSidebar
            projectId={project.id}
            activeId={activeId}
            refreshKey={fragmentRevision}
            busy={fragmentBusy}
            onOpen={(fragmentId) => void openFragment(fragmentId)}
            onClose={() => setSidebarOpen(false)}
            onDeleted={(fragmentId) => {
              if (stateRef.current?.activeFragmentId === fragmentId) void openFragment(null, true)
            }}
          />
        </div>
      )}
    </main>
  )
}
