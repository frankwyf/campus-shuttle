import { describe, expect, it, vi } from 'vitest'
import { Api, StaleSessionError, displayTime } from './api'

describe('API client', () => {
  it('sends the bearer token only when signed in', async () => {
    const fetcher = vi.fn().mockResolvedValue(new Response('{"status":"ok"}'))
    vi.stubGlobal('fetch', fetcher)
    const api = new Api()
    api.token = 'test-token'
    expect(await api.request('/me')).toEqual({ status: 'ok' })
    expect(fetcher).toHaveBeenCalledWith('/api/me', expect.objectContaining({
      headers: { Authorization: 'Bearer test-token' }
    }))
    vi.unstubAllGlobals()
  })

  it('surfaces failed requests', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 403 })))
    await expect(new Api().request('/bookings')).rejects.toThrow('403')
    vi.unstubAllGlobals()
  })

  it('discards responses from an earlier session', async () => {
    let complete!: (response: Response) => void
    vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>(resolve => { complete = resolve })))
    const api = new Api()
    api.token = 'first-session'
    const pending = api.request('/bookings')
    api.token = 'second-session'
    complete(new Response('[]'))
    await expect(pending).rejects.toBeInstanceOf(StaleSessionError)
    vi.unstubAllGlobals()
  })

  it('clears the active session on an unauthorized response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 401 })))
    const api = new Api()
    api.token = 'active'
    api.onUnauthorized = vi.fn(() => { api.token = '' })
    await expect(api.request('/routes')).rejects.toBeInstanceOf(StaleSessionError)
    expect(api.onUnauthorized).toHaveBeenCalledOnce()
    expect(api.token).toBe('')
    vi.unstubAllGlobals()
  })

  it('formats epoch seconds', () => {
    expect(displayTime(1700000000)).toBeTruthy()
  })
})
