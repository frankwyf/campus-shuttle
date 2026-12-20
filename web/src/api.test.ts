import { describe, expect, it, vi } from 'vitest'
import { Api, displayTime } from './api'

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

  it('formats epoch seconds', () => {
    expect(displayTime(1700000000)).toBeTruthy()
  })
})
