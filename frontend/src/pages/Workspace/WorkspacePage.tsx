import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getProject } from '../../api/projects'
import { AudioEngine } from '../../audio/AudioEngine'
import Waveform from '../../components/player/Waveform'
import type { ProjectDetail } from '../../types'
import './WorkspacePage.css'

export default function WorkspacePage() {
  const { id } = useParams()
  const engineRef = useRef<AudioEngine | null>(null)
  const [project, setProject] = useState<ProjectDetail | null>(null)
  const [peaks, setPeaks] = useState<Record<string, Float32Array>>({})
  const [duration, setDuration] = useState(0)
  const [position, setPosition] = useState(0)
  const [playing, setPlaying] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!id) return

    const engine = new AudioEngine()
    engineRef.current = engine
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

      <button className="workspace__play" type="button" onClick={togglePlayback}>
        {playing ? 'Пауза' : 'Воспроизвести'}
      </button>
    </main>
  )
}
