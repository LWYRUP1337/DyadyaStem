import { useCallback, useEffect, useRef, useState, type CSSProperties } from 'react'
import { Link, useParams } from 'react-router-dom'
import { createFragment, getFragments, nextFragmentName } from '../../api/fragments'
import { getProject } from '../../api/projects'
import { DEFAULT_MASTER_VOLUME, workspaceState } from '../../api/state'
import pick from '../../assets/pick-mini-icon.svg'
import { AudioEngine, MIN_LOOP_DURATION, type WaveformPeaks } from '../../audio/AudioEngine'
import FragmentsSidebar from '../../components/fragments/FragmentsSidebar'
import LoopTimeline, { formatTime } from '../../components/player/LoopTimeline'
import PlayerIcon from '../../components/player/PlayerIcon'
import PlayerPopover from '../../components/player/PlayerPopover'
import Slider from '../../components/player/Slider'
import SpeedRampPopup from '../../components/player/SpeedRampPopup'
import Waveform from '../../components/player/Waveform'
import type { ProjectDetail, SpeedRampConfig, StemVolume, StemVolumes, Track, WorkspaceState } from '../../types'
import './WorkspacePage.css'

const defaultMix: StemVolume = { volume: 1, muted: false, solo: false }
const fullTimeline = { zoom: 1, start: 0 }
const MIN_TIMELINE_WINDOW = 1

const stemNames = {
  vocals: 'Вокал', drums: 'Барабаны', bass: 'Бас', other: 'Другое', guitar: 'Гитара', piano: 'Пианино',
}

function applyStemVolumes(engine: AudioEngine, tracks: Track[], volumes: StemVolumes | null) {
  for (const track of tracks) {
    const mix = volumes?.[track.stem_type] ?? defaultMix
    engine.setTrackVolume(track.id, mix.volume)
    engine.setMuted(track.id, mix.muted)
    engine.setSolo(track.id, mix.solo)
  }
}

function WorkspaceSkeleton({ trackCount }: { trackCount: number }) {
  return (
    <main className="workspace workspace-skeleton">
      <span className="workspace-skeleton__status" role="status">Загрузка проекта</span>
      <header className="workspace__heading">
        <Link className="workspace__back" to="/" aria-label="К проектам"><img src={pick} alt="" /></Link>
        <div className="workspace-skeleton__identity" aria-hidden="true">
          <span className="workspace-skeleton__block workspace-skeleton__title" />
          <span className="workspace-skeleton__block workspace-skeleton__meta" />
        </div>
        <span className="workspace-skeleton__block workspace-skeleton__shortcut" aria-hidden="true" />
      </header>
      <div className="workspace__tracks" aria-hidden="true">
        {Array.from({ length: trackCount }, (_, row) => (
          <div className="workspace__track" key={row}>
            <div className="workspace__mix">
              <span className="workspace-skeleton__block workspace-skeleton__mix-icon" />
              <span className="workspace-skeleton__block workspace-skeleton__mix-name" />
              <div className="workspace__mix-buttons">
                <span className="workspace-skeleton__block workspace-skeleton__mix-volume" />
                <span className="workspace-skeleton__block workspace-skeleton__mix-toggle" />
                <span className="workspace-skeleton__block workspace-skeleton__mix-toggle" />
              </div>
            </div>
            <span className="workspace-skeleton__block workspace-skeleton__wave" />
          </div>
        ))}
        <div className="workspace__tempo">
          <span className="workspace-skeleton__block workspace-skeleton__pill" />
          <span className="workspace-skeleton__block workspace-skeleton__pill" />
        </div>
        <span className="workspace__track-label workspace-skeleton__block workspace-skeleton__ruler-mark" />
        <div className="loop-timeline workspace-skeleton__ruler">
          <div className="workspace-skeleton__ruler-marks">
            {[0, 1, 2, 3, 4].map((mark) => (
              <span key={mark} className="workspace-skeleton__block workspace-skeleton__ruler-mark" />
            ))}
          </div>
        </div>
      </div>
      <div className="workspace__controls" aria-hidden="true">
        <div className="workspace__master">
          <span className="workspace-skeleton__block workspace-skeleton__volume-icon" />
          <span className="workspace-skeleton__block workspace-skeleton__volume" />
        </div>
        <div className="workspace__transport workspace-skeleton__transport">
          <span className="workspace-skeleton__block workspace-skeleton__skip" />
          <span className="workspace-skeleton__block workspace-skeleton__play" />
          <span className="workspace-skeleton__block workspace-skeleton__skip" />
          <span className="workspace__playback-time workspace-skeleton__block workspace-skeleton__time" />
        </div>
        <div className="workspace__tools">
          <span className="workspace-skeleton__block workspace-skeleton__loop" />
          <span className="workspace-skeleton__block workspace-skeleton__save" />
        </div>
      </div>
    </main>
  )
}

export default function WorkspacePage() {
  const { id } = useParams()
  const engineRef = useRef<AudioEngine | null>(null)
  const stateRef = useRef<ReturnType<typeof workspaceState> | null>(null)
  const loopUpdateTimerRef = useRef<number | null>(null)
  const tempoRef = useRef(1)
  const fragmentsTriggerRef = useRef<HTMLButtonElement>(null)
  const [project, setProject] = useState<ProjectDetail | null>(null)
  const [loadingTrackCount, setLoadingTrackCount] = useState(4)
  const [peaks, setPeaks] = useState<Record<string, WaveformPeaks>>({})
  const [duration, setDuration] = useState(0)
  const [timelineView, setTimelineView] = useState(fullTimeline)
  const [position, setPosition] = useState(0)
  const [dragPosition, setDragPosition] = useState<number | null>(null)
  const [playing, setPlaying] = useState(false)
  const [loopEnabled, setLoopEnabled] = useState(false)
  const [loopStart, setLoopStart] = useState(0)
  const [loopEnd, setLoopEnd] = useState(1)
  const [tempo, setTempo] = useState(100)
  const [speedRamp, setSpeedRamp] = useState<SpeedRampConfig | null>(null)
  const [masterVolume, setMasterVolume] = useState(DEFAULT_MASTER_VOLUME)
  const [stemVolumes, setStemVolumes] = useState<StemVolumes>({})
  const [activeId, setActiveId] = useState<string | null>(null)
  const [fragmentsOpen, setFragmentsOpen] = useState(false)
  const [fragmentRevision, setFragmentRevision] = useState(0)
  const [fragmentBusy, setFragmentBusy] = useState(false)
  const [fragmentError, setFragmentError] = useState('')
  const [error, setError] = useState('')

  const closeFragments = useCallback(() => setFragmentsOpen(false), [])
  const maxZoom = Math.max(1, duration / MIN_TIMELINE_WINDOW)

  const changeTimelineZoom = useCallback((factor: number, anchorRatio: number) => {
    setTimelineView((current) => {
      const zoom = Math.min(maxZoom, Math.max(1, current.zoom * factor))
      if (zoom === current.zoom) return current
      if (zoom === 1) return fullTimeline

      const currentDuration = duration / current.zoom
      const nextDuration = duration / zoom
      const start = Math.min(duration - nextDuration, Math.max(0, current.start + anchorRatio * (currentDuration - nextDuration)))
      return { zoom, start }
    })
  }, [duration, maxZoom])

  const panTimeline = useCallback((viewFraction: number) => {
    setTimelineView((current) => {
      const windowDuration = duration / current.zoom
      const start = Math.min(duration - windowDuration, Math.max(0, current.start + viewFraction * windowDuration))
      return current.start === start ? current : { ...current, start }
    })
  }, [duration])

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
    applyStemVolumes(engine, tracks, state.stem_volumes)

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
    setLoadingTrackCount(4)
    setDuration(0)
    setTimelineView(fullTimeline)
    setPosition(0)
    setDragPosition(null)
    setPlaying(false)
    setLoopEnabled(false)
    setSpeedRamp(null)
    setActiveId(null)
    setFragmentsOpen(false)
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
      setLoadingTrackCount(loadedProject.tracks.length)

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
        setLoadingTrackCount(loadedProject.tracks.length)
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

  const seek = async (nextPosition: number, { resumePlayback = false, clampToLoop = false } = {}) => {
    const engine = engineRef.current
    if (!engine || fragmentBusy) return

    const exitLoop = !clampToLoop && loopEnabled && (nextPosition < loopStart || nextPosition >= loopEnd)
    if ((exitLoop || clampToLoop) && loopUpdateTimerRef.current !== null) {
      window.clearTimeout(loopUpdateTimerRef.current)
      loopUpdateTimerRef.current = null
      if (clampToLoop) {
        await engine.setLoop(loopStart, loopEnd)
        if (engineRef.current !== engine) return
      }
    }
    if (exitLoop) {
      setLoopEnabled(false)
      const settings = stateRef.current
      if (settings?.activeFragmentId === null) settings.update({ loop_start: null, loop_end: null })
    }
    await engine.seek(nextPosition, { resumePlayback, exitLoop, clampToLoop })
    if (engineRef.current !== engine) return
    setPosition(engine.getPosition())
    setPlaying(engine.isPlaying)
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

  const resetTrackControls = () => {
    const engine = engineRef.current
    if (!project || !engine || !duration || fragmentBusy) return

    applyStemVolumes(engine, project.tracks, null)
    engine.setSpeedRamp(null)
    engine.setTempo(1)
    tempoRef.current = 1
    setStemVolumes({})
    setSpeedRamp(null)
    setTempo(100)
    stateRef.current?.update({ stem_volumes: null, speed_ramp_config: null, tempo_ratio: 1 })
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
      setFragmentsOpen(true)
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
  if (!project) return <WorkspaceSkeleton trackCount={loadingTrackCount} />

  const nameCharacters = Array.from(project.name)
  const isNameTruncated = nameCharacters.length > 18
  const displayName = isNameTruncated ? nameCharacters.slice(0, 15).join('') + '...' : project.name
  const tempoPercent = Number(tempo.toFixed(2))
  const tempoMaximum = loopEnabled && speedRamp ? speedRamp.max_percent : 200
  const disabled = fragmentBusy || duration === 0
  const hasSolo = project.tracks.some((track) => stemVolumes[track.stem_type]?.solo)
  const hasTrackChanges = tempoPercent !== 100 || speedRamp !== null
    || project.tracks.some((track) => {
      const mix = stemVolumes[track.stem_type] ?? defaultMix
      return mix.volume !== defaultMix.volume || mix.muted || mix.solo
    })
  const viewStart = timelineView.start
  const viewDuration = duration / timelineView.zoom
  const viewEnd = Math.min(duration, viewStart + viewDuration)
  const timelinePrecision = timelineView.zoom > 1 ? 2 : 0
  const loopClip = loopEnabled && viewDuration > 0 && loopEnd > viewStart && loopStart < viewEnd
    ? `inset(0 ${Math.max(0, (viewEnd - loopEnd) / viewDuration) * 100}% 0 ${Math.max(0, (loopStart - viewStart) / viewDuration) * 100}%)`
    : undefined

  const zoomAroundPlayhead = (factor: number) => {
    const playheadRatio = (position - viewStart) / viewDuration
    changeTimelineZoom(factor, playheadRatio >= 0 && playheadRatio <= 1 ? playheadRatio : 0.5)
  }

  return (
    <main className={loopEnabled ? 'workspace workspace--loop' : 'workspace'}>
      <header className="workspace__heading">
        <Link className="workspace__back" to="/" aria-label="К проектам"><img src={pick} alt="" /></Link>
        <div className="workspace__identity">
          <h1 className="workspace__title tooltip-anchor" aria-label={isNameTruncated ? project.name : undefined}>
            <span className="workspace__title-preview" tabIndex={isNameTruncated ? 0 : undefined}>{displayName}</span>
            {isNameTruncated && <span className="app-tooltip" aria-hidden="true">{project.name}</span>}
          </h1>
          <p className="workspace__meta">{project.tracks.length} {project.tracks.length === 4 ? 'стема' : 'стемов'} · {formatTime(duration)}</p>
        </div>
        <button
          ref={fragmentsTriggerRef}
          type="button"
          className="workspace__jump"
          aria-expanded={fragmentsOpen}
          disabled={disabled}
          onClick={() => setFragmentsOpen(!fragmentsOpen)}
        >
          Фрагменты
        </button>
      </header>

      <section className="workspace__tracks" aria-label="Дорожки">
        {project.tracks.map((track) => {
          const mix = stemVolumes[track.stem_type] ?? defaultMix
          const muted = mix.muted || (hasSolo && !mix.solo)
          const icon = track.stem_type === 'other' && project.tracks.length === 4 ? 'guitar' : track.stem_type
          return (
            <div className="workspace__track" key={track.id} data-muted={muted}>
              <div className="workspace__mix">
                <PlayerIcon name={icon} size={22} />
                <span>{stemNames[track.stem_type]}</span>
                <div className="workspace__mix-buttons">
                  <Slider
                    label={`Громкость ${track.stem_type}`}
                    value={mix.volume}
                    disabled={fragmentBusy}
                    onChange={(volume) => changeStemMix(track, { volume })}
                  />
                  <button
                    type="button"
                    aria-label={`Solo ${track.stem_type}`}
                    title="Соло"
                    aria-pressed={mix.solo}
                    disabled={fragmentBusy}
                    onClick={() => changeStemMix(track, { solo: !mix.solo })}
                  >
                    S
                  </button>
                  <button
                    type="button"
                    aria-label={`Mute ${track.stem_type}`}
                    title={mix.muted ? 'Включить звук' : 'Выключить звук'}
                    aria-pressed={mix.muted}
                    disabled={fragmentBusy}
                    onClick={() => changeStemMix(track, { muted: !mix.muted })}
                  >
                    M
                  </button>
                </div>
              </div>
              {peaks[track.id] && (
                <Waveform peaks={peaks[track.id]} viewStart={viewStart} viewDuration={viewDuration} loopClip={loopClip} />
              )}
            </div>
          )
        })}
        <div className="workspace__tempo">
          <PlayerPopover
            label="BPM"
            trigger="bpm"
            active={tempoPercent !== 100}
            disabled={disabled}
            onReset={() => changeTempo(100)}
          >
            <label>
              Скорость воспроизведения
              <Slider
                label="Скорость воспроизведения"
                min={Math.min(50, Math.floor(tempoPercent))}
                max={Math.max(tempoMaximum, Math.ceil(tempoPercent))}
                step={1}
                value={tempo}
                onChange={changeTempo}
              />
              {tempoPercent}%
            </label>
          </PlayerPopover>
          <SpeedRampPopup
            config={speedRamp}
            disabled={fragmentBusy || duration < MIN_LOOP_DURATION}
            onChange={changeSpeedRamp}
          />
        </div>
        {duration > 0 && (
          <div className="workspace__timeline-tools">
            {timelineView.zoom > 1 && (
              <input
                className="workspace__timeline-pan"
                type="range"
                min={0}
                max={duration - viewDuration}
                step="any"
                value={viewStart}
                aria-label="Прокрутка дорожек"
                aria-valuetext={`${formatTime(viewStart, timelinePrecision)} – ${formatTime(viewEnd, timelinePrecision)}`}
                style={{ '--visible-share': `${100 / timelineView.zoom}%` } as CSSProperties}
                onChange={(event) => {
                  const start = event.currentTarget.valueAsNumber
                  setTimelineView((current) => ({ ...current, start }))
                }}
              />
            )}
            <div className="workspace__timeline-zoom" role="group" aria-label="Масштаб дорожек">
              <button type="button" aria-label="Уменьшить масштаб" title="Уменьшить масштаб (Ctrl или ⌘ + колесо)" disabled={timelineView.zoom === 1} onClick={() => zoomAroundPlayhead(0.5)}>−</button>
              <button type="button" disabled={timelineView.zoom === 1} onClick={() => setTimelineView(fullTimeline)}>Весь трек</button>
              <button type="button" aria-label="Увеличить масштаб" title="Увеличить масштаб (Ctrl или ⌘ + колесо)" disabled={timelineView.zoom >= maxZoom} onClick={() => zoomAroundPlayhead(2)}>+</button>
            </div>
          </div>
        )}
        <div className="workspace__track-label">
          <span aria-hidden="true">Дорожки</span>
          {hasTrackChanges && (
            <button
              className="workspace__track-reset"
              type="button"
              aria-label="Сбросить настройки дорожек"
              title="Сбросить настройки дорожек"
              disabled={disabled}
              onClick={resetTrackControls}
            >
              <PlayerIcon name="reset" size={17} />
            </button>
          )}
        </div>
        {duration > 0 && (
          <LoopTimeline
            duration={duration}
            viewStart={viewStart}
            viewDuration={viewDuration}
            position={position}
            dragPosition={dragPosition}
            onDragPositionChange={setDragPosition}
            onScrubbingChange={(enabled) => engineRef.current?.setScrubbing(enabled)}
            playing={playing}
            disabled={disabled}
            enabled={loopEnabled}
            start={loopStart}
            end={loopEnd}
            onChange={changeLoop}
            onSeek={seek}
            onPointerSeek={(time, resumePlayback) => void seek(time, { resumePlayback, clampToLoop: true })}
            onZoom={changeTimelineZoom}
            onPan={panTimeline}
          />
        )}
      </section>

      <div className="workspace__controls">
        <label className="workspace__master" title="Общая громкость">
          <PlayerIcon name="volume" size={24} />
          <Slider
            label="Общая громкость"
            value={masterVolume}
            disabled={disabled}
            onChange={changeMasterVolume}
          />
        </label>

        <div className="workspace__transport">
          <button
            type="button"
            aria-label="В начало"
            disabled={disabled}
            onClick={() => seek(loopEnabled ? loopStart : 0)}
          >
            <PlayerIcon name="skip" size={36} />
          </button>
          <button
            type="button"
            aria-label={playing ? 'Пауза' : 'Воспроизвести'}
            disabled={disabled}
            onClick={togglePlayback}
          >
            <PlayerIcon name={playing ? 'pause' : 'play'} size={56} />
          </button>
          <button
            type="button"
            aria-label="В конец"
            disabled={disabled}
            onClick={() => seek(loopEnabled ? loopEnd - 0.02 : duration)}
          >
            <PlayerIcon name="skip" size={36} />
          </button>
          <div className="workspace__playback-time">
            <strong>{formatTime(dragPosition ?? position, timelinePrecision)}</strong> / {formatTime(duration, timelinePrecision)}
          </div>
        </div>

        <div className="workspace__tools">
          <button
            className="workspace__loop"
            type="button"
            aria-label={loopEnabled ? 'Выключить луп' : 'Включить луп'}
            aria-pressed={loopEnabled}
            disabled={fragmentBusy || duration < MIN_LOOP_DURATION}
            onClick={toggleLoop}
          >
            {loopEnabled && <span>{formatTime(loopStart)} - {formatTime(loopEnd)}</span>}
            <PlayerIcon name="loop" size={32} />
          </button>
          <button
            className="workspace__save"
            type="button"
            disabled={fragmentBusy || !loopEnabled}
            onClick={saveFragment}
          >
            Сохранить фрагмент
          </button>
        </div>
      </div>

      {fragmentError && <p className="workspace__error" role="alert">{fragmentError}</p>}
      {fragmentsOpen && duration > 0 && (
        <FragmentsSidebar
          projectId={project.id}
          activeId={activeId}
          refreshKey={fragmentRevision}
          busy={fragmentBusy}
          onOpen={(fragmentId) => void openFragment(fragmentId)}
          onClose={closeFragments}
          triggerRef={fragmentsTriggerRef}
          onDeleted={(fragmentId) => {
            if (stateRef.current?.activeFragmentId === fragmentId) void openFragment(null, true)
          }}
        />
      )}
    </main>
  )
}
