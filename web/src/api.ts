export interface Account { id: string; username: string; role: string }
export interface Stop { id: string; name: string; latitude: number | null; longitude: number | null }
export interface Trip {
  id: string; originId: string; destinationId: string
  departure: number; arrival: number; capacity: number; vehicle: string
}
export interface Booking { id: string; tripId: string; seat: number; state: string }
export interface Leg { tripId: string | null; origin: string; destination: string; departure: number; arrival: number }
export interface Journey { arrival: number; legs: Leg[] }
export interface JourneyOption { objective: 'EARLIEST_ARRIVAL' | 'FEWEST_TRANSFERS'; transfers: number; journey: Journey }
export interface Notice { id: string; body: string; createdAt: number }
export interface Observation { passengerId: string; tripId: string; state: string; observedAt: number | null }
export interface Grant { observerId: string; observerName: string; expiresAt: number }
export interface TripStatus { tripId: string; scheduledArrival: number; predictedArrival: number; observedAt: number | null; stale: boolean; delaySeconds: number; latitude: number | null; longitude: number | null }
export interface Answer { text: string; sources: Trip[]; provider: string; journey: Journey | null; notices: Notice[] }

export class ApiError extends Error {
  constructor(public status: number) { super(`Request failed (${status})`) }
}

export class Api {
  token = ''

  async request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
    const response = await fetch('/api' + path, {
      method,
      headers: {
        ...(this.token ? { Authorization: 'Bearer ' + this.token } : {}),
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' })
      },
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    if (!response.ok) throw new ApiError(response.status)
    const text = await response.text()
    return (text ? JSON.parse(text) : undefined) as T
  }
}

export const epoch = () => Math.floor(Date.now() / 1000)
export const displayTime = (seconds: number) => new Date(seconds * 1000).toLocaleString([], {
  month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZoneName: 'short'
})
