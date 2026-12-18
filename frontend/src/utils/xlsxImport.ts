import ExcelJS from 'exceljs'
import type { ProjectModel } from '../types'

export interface ImportRow {
  line: number
  name: string
  song_title: string
  model: ProjectModel
  source_url: string
  error: string
}

const MAX_BYTES = 1024 * 1024
const MAX_ROWS = 10

function cellText(v: ExcelJS.CellValue): string {
  if (v === null || v === undefined) return ''
  if (typeof v === 'object') {
    if ('text' in v) return String(v.text).trim() // ссылка в ячейке
    if ('result' in v) return String(v.result ?? '').trim() // формула
    return ''
  }
  return String(v).trim()
}

function parseModel(raw: string): ProjectModel | null {
  const m = raw.toLowerCase()
  if (m === 'htdemucs' || m === '4') return 'htdemucs'
  if (m === 'htdemucs_6s' || m === '6') return 'htdemucs_6s'
  return null
}

function validateUrl(url: string): string {
  if (!url) return 'Нет ссылки на медиафайл'
  if (url.length > 2048) return 'Ссылка длиннее 2048 символов'
  try {
    const u = new URL(url)
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return 'Ссылка должна начинаться с http или https'
  } catch {
    return 'Некорректная ссылка'
  }
  return ''
}

export async function parseImportFile(file: File): Promise<ImportRow[]> {
  if (!file.name.toLowerCase().endsWith('.xlsx')) throw new Error('Нужен файл .xlsx')
  if (file.size > MAX_BYTES) throw new Error('Файл больше 1 МБ')

  const wb = new ExcelJS.Workbook()
  await wb.xlsx.load(await file.arrayBuffer())
  const sheet = wb.worksheets[0]
  if (!sheet) throw new Error('В файле нет листов')

  // столбцы ищем по заголовкам первой строки
  const cols: Record<string, number> = {}
  sheet.getRow(1).eachCell((cell, col) => {
    cols[cellText(cell.value).toLowerCase()] = col
  })
  const sourceColumn = cols['ссылка на медиафайл'] ?? cols['ссылка на mp3']
  const need = ['название проекта', 'модель']
  const missing = need.filter((h) => !cols[h])
  if (!sourceColumn) missing.push('ссылка на медиафайл')
  if (missing.length) throw new Error(`Не найдены столбцы: ${missing.join(', ')}`)

  const rows: ImportRow[] = []
  for (let r = 2; r <= sheet.rowCount; r++) {
    const row = sheet.getRow(r)
    const name = cellText(row.getCell(cols['название проекта']).value)
    const song = cols['название песни'] ? cellText(row.getCell(cols['название песни']).value) : ''
    const modelRaw = cellText(row.getCell(cols['модель']).value)
    const source = row.getCell(sourceColumn).value
    const url = source && typeof source === 'object' && 'hyperlink' in source
      ? source.hyperlink.trim()
      : cellText(source)
    if (!name && !song && !modelRaw && !url) continue // пустая строка

    let error = ''
    const model = parseModel(modelRaw)
    if (!name) error = 'Нет названия проекта'
    else if (name.length > 100) error = 'Название длиннее 100 символов'
    else if (song.length > 100) error = 'Название песни длиннее 100 символов'
    else if (!model) error = 'Модель: htdemucs или htdemucs_6s (4 или 6)'
    else error = validateUrl(url)

    rows.push({ line: r, name, song_title: song, model: model ?? 'htdemucs', source_url: url, error })
  }

  if (rows.length === 0) throw new Error('В файле нет строк с данными')
  if (rows.length > MAX_ROWS) throw new Error(`Больше ${MAX_ROWS} строк с данными`)
  return rows
}

export async function downloadTemplate() {
  const wb = new ExcelJS.Workbook()
  const ws = wb.addWorksheet('Проекты')
  ws.addRow(['Название проекта', 'Название песни', 'Модель', 'Ссылка на медиафайл'])
  ws.addRow(['Тест OGG', '', 'htdemucs', 'https://upload.wikimedia.org/wikipedia/commons/c/c8/Example.ogg'])
  ws.columns.forEach((c) => (c.width = 28))
  for (let r = 2; r <= 11; r++) {
    ws.getCell(`C${r}`).dataValidation = {
      type: 'list',
      allowBlank: true,
      formulae: ['"htdemucs,htdemucs_6s"'],
    }
  }
  const buf = await wb.xlsx.writeBuffer()
  const url = URL.createObjectURL(new Blob([buf], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }))
  const a = document.createElement('a')
  a.href = url
  a.download = 'import-template.xlsx'
  a.click()
  URL.revokeObjectURL(url)
}
