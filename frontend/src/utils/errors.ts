import { HttpError } from '../api/client'

const CODES: Record<string, string> = {
  invalid_mp3: 'Файл не распознан как mp3 или повреждён',
  invalid_media: 'Медиафайл пуст или повреждён',
  unsupported_media_source: 'Ссылки на YouTube и Spotify пока не поддерживаются. Загрузите файл или укажите прямую ссылку на медиафайл.',
  file_too_large: 'Файл больше 25 МБ или длиннее 10 минут',
  too_many_processing: 'Слишком много проектов в обработке (максимум 10)',
  duplicate_project: 'Такой проект уже создан',
  validation_error: 'Проверьте введённые данные',
  unsupported_media_type: 'Неподдерживаемый формат запроса',
  rate_limited: 'Слишком много попыток, подождите минуту',
  unauthorized: 'Нужно войти заново',
  not_found: 'Не найдено',
}

export function createErrorText(err: unknown): string {
  if (err instanceof HttpError) {
    if (CODES[err.detail]) return CODES[err.detail]
    if (err.status === 400) return CODES.invalid_mp3
    if (err.status === 413) return CODES.file_too_large
  }
  return 'Что-то пошло не так, попробуйте ещё раз'
}
