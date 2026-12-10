import { useRef, useState } from 'react'
import { parseImportFile, downloadTemplate, type ImportRow } from '../../utils/xlsxImport'
import { createProjectFromUrl } from '../../api/projects'
import { HttpError } from '../../api/client'
import { createErrorText } from '../../utils/errors'

type RowState = { status: 'idle' | 'ok' | 'fail' | 'skipped'; message: string }

export default function XlsxImport({ onCreated }: { onCreated: () => void }) {
    const inputRef = useRef<HTMLInputElement>(null)
    const [rows, setRows] = useState<ImportRow[]>([])
    const [states, setStates] = useState<Record<number, RowState>>({})
    const [error, setError] = useState('')
    const [busy, setBusy] = useState(false)
    const [done, setDone] = useState(false)

    async function pick(f: File | undefined) {
        if (!f) return
        setError('')
        setStates({})
        setDone(false)
        try {
            setRows(await parseImportFile(f))
        } catch (e) {
            setRows([])
            setError(e instanceof Error ? e.message : 'Не удалось прочитать файл')
        }
    }

    async function run() {
        setBusy(true)
        let limit = false
        for (const row of rows) {
            if (row.error) continue
            if (limit) {
                setStates((s) => ({ ...s, [row.line]: { status: 'skipped', message: 'Не создано: слишком много проектов в обработке' } }))
                continue
            }
            try {
                await createProjectFromUrl(row.name, row.model, row.source_url, row.song_title)
                setStates((s) => ({ ...s, [row.line]: { status: 'ok', message: 'Создан' } }))
            } catch (e) {
                if (e instanceof HttpError && e.detail === 'too_many_processing') {
                    limit = true
                    setStates((s) => ({ ...s, [row.line]: { status: 'skipped', message: 'Не создано: слишком много проектов в обработке' } }))
                } else {
                    setStates((s) => ({ ...s, [row.line]: { status: 'fail', message: createErrorText(e) } }))
                }
            }
        }
        setBusy(false)
        setDone(true)
        onCreated()
    }

    function reset() {
        setRows([])
        setStates({})
        setError('')
        setDone(false)
        if (inputRef.current) inputRef.current.value = ''
    }

    const hasValid = rows.some((r) => !r.error)

    return (
        <div>
            <input ref={inputRef} type="file" accept=".xlsx" hidden onChange={(e) => pick(e.target.files?.[0])} />
            <div className="create__row">
                <button className="create__model" type="button" onClick={() => inputRef.current?.click()}>
                    Выбрать файл .xlsx
                </button>
                <button className="create__model" type="button" onClick={downloadTemplate}>
                    Скачать шаблон
                </button>
            </div>
            {error && <p className="create__error">{error}</p>}

            {rows.length > 0 && (

                <>
                    <table className="xlsx__table">
                        <thead>
                            <tr><th>Название</th><th>Песня</th><th>Модель</th><th>Ссылка</th><th>Статус</th></tr>
                        </thead>
                        <tbody>
                            {rows.map((r) => {
                                const st = states[r.line]
                                return (
                                    <tr key={r.line}>
                                        <td>{r.name}</td>
                                        <td>{r.song_title}</td>
                                        <td>{r.model}</td>
                                        <td className="xlsx__url">{r.source_url}</td>
                                        <td className={r.error || st?.status === 'fail' || st?.status === 'skipped' ? 'xlsx__bad' : ''}>
                                            {r.error || st?.message || 'Готово к созданию'}
                                        </td>
                                    </tr>
                                )
                            })}
                        </tbody>
                    </table>
                    <button className="create__submit" type="button" disabled={busy || done || !hasValid} onClick={run}>
                        {busy ? '...' : 'Создать проекты'}
                    </button>

                    {done && (
                        <button className="create__model" type="button" onClick={reset}>
                            Очистить
                        </button>
                    )}
                </>
            )}
        </div>
    )
}