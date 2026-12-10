import { getToken, HttpError, USE_MOCKS } from './client'
import ExcelJS from 'exceljs'

const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8000'
const XLSX = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

function fallbackName(): string {
  const d = new Date()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `dyadyastem_export_${mm}-${dd}-${d.getFullYear()}.xlsx`
}

function save(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

export async function exportXlsx(): Promise<void> {
  if (USE_MOCKS) {
    // мок: маленький файл с двумя листами в форме контракта
    const wb = new ExcelJS.Workbook()
    wb.addWorksheet('Проекты').addRow(['Название проекта', 'Название песни', 'Модель', 'Ссылка на mp3', 'Длительность', 'Статус', 'Создан'])
    wb.addWorksheet('Фрагменты').addRow(['Проект', 'Фрагмент', 'Начало', 'Конец', 'Текущий темп, %', 'Рекорд темпа, %', 'Открыт раз', 'Последняя практика', 'Speed Ramp'])
    const buf = await wb.xlsx.writeBuffer()
    save(new Blob([buf], { type: XLSX }), fallbackName())
    return
  }

  const token = getToken()
  const res = await fetch(`${API_URL}/export`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!res.ok) {
    let detail = 'internal_error'
    try {
      detail = (await res.json()).detail ?? detail
    } catch {
      /* тело не JSON */
    }
    throw new HttpError(res.status, detail)
  }

  const header = res.headers.get('Content-Disposition') ?? ''
  const match = /filename="?([^";]+)"?/i.exec(header)
  save(await res.blob(), match ? match[1] : fallbackName())
}