import { useId, useRef, useState, type DragEvent } from 'react'
import type { ProjectModel } from '../../types'
import { createProject } from '../../api/projects'
import { createErrorText } from '../../utils/errors'
import './CreateProject.css'
import XlsxImport from './XlsxImport'

const MAX_SIZE_MB = 25
const MAX_DURATION_SEC = 600
const MEDIA_EXTENSIONS = ['.mp3', '.wav', '.flac', '.m4a', '.ogg', '.mp4']

const MODEL_HINTS: Record<ProjectModel, string> = {
  htdemucs: '4 дорожки: вокал, барабаны, бас, другое',
  htdemucs_6s: '6 дорожек: ещё гитара и пианино. Обработка дольше',
}

function getDuration(file: File): Promise<number | null> {
  return new Promise((resolve) => {
    const url = URL.createObjectURL(file)
    const audio = new Audio()
    const done = (value: number | null) => {
      URL.revokeObjectURL(url)
      resolve(value)
    }
    audio.addEventListener('loadedmetadata', () => {
      done(Number.isFinite(audio.duration) ? audio.duration : null)
    })
    audio.addEventListener('error', () => done(null))
    audio.src = url
  })
}

function validateFile(file: File): string {
  const name = file.name.toLowerCase()
  if (!MEDIA_EXTENSIONS.some((extension) => name.endsWith(extension))) {
    return 'Поддерживаемые форматы: MP3, WAV, FLAC, M4A, OGG и MP4'
  }
  if (file.size > MAX_SIZE_MB * 1024 * 1024) return `Файл больше ${MAX_SIZE_MB} МБ`
  return ''
}

export default function CreateProject({ onCreated }: { onCreated: () => void }) {
  const modelHintId = useId()
  const inputRef = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [error, setError] = useState('')
  const [dragging, setDragging] = useState(false)
  const [name, setName] = useState('Untitled1')
  const [model, setModel] = useState<ProjectModel>('htdemucs')
  const [submitting, setSubmitting] = useState(false)
  const [tab, setTab] = useState<'file' | 'xlsx'>('file')

  async function pickFile(f: File | undefined) {
    if (!f) return
    let err = validateFile(f)
    if (!err && f.name.toLowerCase().endsWith('.mp3')) {
      const duration = await getDuration(f)
      if (duration !== null && duration > MAX_DURATION_SEC) {
        err = 'Трек длиннее 10 минут'
      }
    }
    setError(err)
    setFile(err ? null : f)
  }

  function onDrop(e: DragEvent) {
    e.preventDefault()
    setDragging(false)
    pickFile(e.dataTransfer.files[0])
  }

  async function handleSubmit() {
    if (!file) return
    setSubmitting(true)
    setError('')
    try {
      await createProject(file, name.trim(), model)
      setFile(null)
      setName('Untitled1')
      onCreated()
    } catch (err) {
      setError(createErrorText(err))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="create">
      <div className="create__backdrop" aria-hidden="true" />
      <div className="create__text">
        <h1 className="create__title">Создание нового проекта</h1>
        <p className="create__subtitle">
          Загрузите <span>трек</span>, разделите его на <span>дорожки</span>
          <br />и начните <span>практиковаться</span>
        </p>
      </div>

      <div className="create__panel">
        <div className="create__tabs">
          <button
            className={`create__tab ${tab === 'file' ? 'create__tab--active' : ''}`}
            type="button"
            onClick={() => setTab('file')}
          >
            Импорт файла
          </button>
          <button
            className={`create__tab ${tab === 'xlsx' ? 'create__tab--active' : ''}`}
            type="button"
            onClick={() => setTab('xlsx')}
          >
            Импорт из xlsx
          </button>
        </div>

        {tab === 'file' ? (
          <>
            <div
              className={`create__drop ${dragging ? 'create__drop--active' : ''}`}
              onClick={() => inputRef.current?.click()}
              onDragOver={(e) => {
                e.preventDefault()
                setDragging(true)
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={onDrop}
            >
              <input
                ref={inputRef}
                type="file"
                accept={MEDIA_EXTENSIONS.join(',')}
                hidden
                onChange={(e) => pickFile(e.target.files?.[0])}
              />
              <p className="create__drop-text">
                {file ? file.name : 'Перетащите или выберите MP3, WAV, FLAC, M4A, OGG или MP4'}
              </p>
            </div>
            {error && <p className="create__error">{error}</p>}

            <div className="create__row create__row--name">
              <label className="create__label">Имя проекта</label>
              <input
                className="create__name"
                value={name}
                maxLength={100}
                onChange={(e) => setName(e.target.value)}
              />
            </div>

            <div className="create__row">
              <label className="create__label">Выбор модели</label>
              <div className="create__models">
                {(['htdemucs', 'htdemucs_6s'] as ProjectModel[]).map((m) => (
                  <div key={m} className="tooltip-anchor">
                    <button
                      type="button"
                      aria-describedby={`${modelHintId}-${m}`}
                      className={`create__model ${model === m ? 'create__model--active' : ''}`}
                      onClick={() => setModel(m)}
                    >
                      {m}
                    </button>
                    <span id={`${modelHintId}-${m}`} className="app-tooltip" role="tooltip">
                      {MODEL_HINTS[m]}
                    </span>
                  </div>
                ))}
              </div>
              <button
                className="create__submit"
                type="button"
                disabled={!file || !name.trim() || submitting}
                onClick={handleSubmit}
              >
                {submitting ? '...' : 'Создать'}
              </button>
            </div>
          </>
        ) : (
          <XlsxImport onCreated={onCreated} />
        )}
      </div>
    </section>
  )
}
