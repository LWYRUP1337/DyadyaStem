const { randomUUID } = require('node:crypto')
const path = require('node:path')
const { test, expect } = require('@playwright/test')

const apiOrigin = 'http://localhost:8000'
const fixture = path.join(__dirname, 'practice.mp3')
const password = 'PracticePass123!'
const baseStems = ['bass', 'drums', 'other', 'vocals']

function apiResponse(page, method, pathname) {
  return page.waitForResponse((response) => {
    const url = new URL(response.url())
    return url.origin === apiOrigin && url.pathname === pathname &&
      response.request().method() === method
  })
}

for (const [model, stems] of [
  ['htdemucs', baseStems],
  ['htdemucs_6s', [...baseStems, 'guitar', 'piano'].sort()],
]) {
  test(`register, separate, play and delete with ${model}`, async ({ page }) => {
    const runId = randomUUID()
    const email = `ci-${runId}@example.com`
    const projectName = `CI ${model} ${runId}`

    await page.goto('/')
    await expect(page).toHaveURL(/\/login$/)
    await page.getByPlaceholder('Почта').fill(email)
    const checkedEmail = apiResponse(page, 'POST', '/auth/email/check')
    await page.getByRole('button', { name: 'Продолжить' }).click()
    expect(await (await checkedEmail).json()).toEqual({ exists: false })
    await page.getByPlaceholder('Пароль', { exact: true }).fill(password)
    await page.getByPlaceholder('Повторите пароль').fill(password)

    const registered = apiResponse(page, 'POST', '/auth/register')
    await page.getByRole('button', { name: 'Зарегистрироваться' }).click()
    expect((await registered).status()).toBe(201)
    await expect(page.getByRole('heading', { name: 'Мои проекты' })).toBeVisible()

    await page.locator('input[type=file]').setInputFiles(fixture)
    await page.locator('.create__name').fill(projectName)
    await page.getByRole('button', { name: model, exact: true }).click()
    const createdRequest = apiResponse(page, 'POST', '/projects')
    await page.getByRole('button', { name: 'Создать', exact: true }).click()
    const created = await createdRequest
    expect(created.status()).toBe(202)
    const { id, status } = await created.json()
    expect(id).toBeTruthy()
    expect(status).toBe('processing')

    const card = page.locator('article').filter({ hasText: projectName })
    const open = card.getByTitle('Открыть')
    await expect(open.or(card.getByText('Ошибка', { exact: true }))).toBeVisible({ timeout: 270_000 })
    const failure = card.getByText('Ошибка', { exact: true })
    if (await failure.isVisible()) {
      throw new Error(`Demucs failed for ${model}: ${await failure.getAttribute('title')}`)
    }
    const detailRequest = apiResponse(page, 'GET', `/projects/${id}`)
    await open.click()
    const detail = await detailRequest
    expect(detail.status()).toBe(200)
    const project = await detail.json()
    expect(project.status).toBe('ready')
    expect(project.tracks.map((track) => track.stem_type).sort()).toEqual(stems)

    await expect(page.getByRole('heading', { name: projectName })).toBeVisible()
    // Count each decoded waveform once, excluding its decorative loop overlay.
    await expect(page.locator('.workspace__track .waveform canvas[aria-label]')).toHaveCount(stems.length)
    await expect(page.getByRole('slider', { name: 'Общая громкость' })).toHaveValue('0.6')

    const tracks = page.getByRole('region', { name: 'Дорожки' })
    const reset = tracks.getByRole('button', { name: 'Сбросить настройки дорожек' })
    await tracks.getByRole('button', { name: 'Увеличить масштаб' }).click()
    const timelinePan = tracks.getByRole('slider', { name: 'Прокрутка дорожек' })
    await expect(timelinePan).toBeVisible()
    await expect(reset).toHaveCount(0)

    const mute = tracks.getByRole('button', { name: 'Mute vocals' })
    await mute.click()
    await expect(mute).toHaveAttribute('aria-pressed', 'true')
    await reset.click()
    await expect(mute).toHaveAttribute('aria-pressed', 'false')
    await expect(reset).toHaveCount(0)
    await expect(timelinePan).toBeVisible()

    await page.getByRole('button', { name: 'Воспроизвести' }).click()
    await expect(page.getByRole('button', { name: 'Пауза' })).toBeVisible()
    await page.getByRole('button', { name: 'Пауза' }).click()
    await expect(page.getByRole('button', { name: 'Воспроизвести' })).toBeVisible()

    await page.goto('/')
    await expect(card).toBeVisible()
    const deleted = apiResponse(page, 'DELETE', `/projects/${id}`)
    await card.getByTitle('Удалить').click()
    await page.locator('.modal').getByRole('button', { name: 'Удалить', exact: true }).click()
    expect((await deleted).status()).toBe(204)
    await expect(card).toHaveCount(0)
    await page.reload()
    await expect(page.getByText('Пока нет проектов. Создайте первый выше.')).toBeVisible()

    await page.getByRole('button', { name: email }).click()
    const logout = apiResponse(page, 'POST', '/auth/logout')
    await page.getByRole('button', { name: 'Выйти' }).click()
    expect((await logout).status()).toBe(204)
    await expect(page).toHaveURL(/\/login$/)

    await page.getByPlaceholder('Почта').fill(email)
    const knownEmail = apiResponse(page, 'POST', '/auth/email/check')
    await page.getByRole('button', { name: 'Продолжить' }).click()
    expect(await (await knownEmail).json()).toEqual({ exists: true })
    await page.getByPlaceholder('Пароль', { exact: true }).fill(password)
    const login = apiResponse(page, 'POST', '/auth/login')
    await page.getByRole('button', { name: 'Войти' }).click()
    expect((await login).status()).toBe(200)
    await expect(page.getByRole('heading', { name: 'Мои проекты' })).toBeVisible()
  })
}
