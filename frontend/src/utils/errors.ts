import { HttpError } from '../api/client'

export function createErrorText(err: unknown): string {
  if (err instanceof HttpError) {
    if (err.status === 400) return 'Файл не распознан как mp3 или повреждён'
    if (err.status === 413) return 'Файл больше 25 МБ или длиннее 10 минут'
    if (err.status === 409) return 'Слишком много проектов в обработке (максимум 10)'
    if (err.status === 422) return err.detail
  }
  return 'Что-то пошло не так, попробуйте ещё раз'
}