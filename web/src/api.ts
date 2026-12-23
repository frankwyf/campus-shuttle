export interface Account { id: string; username: string; role: string }
export interface Stop { id: string; name: string; latitude: number | null; longitude: number | null }
export interface Trip {
  id: string; originId: string; destinationId: string
  departure: number; arrival: number; capacity: number; vehicle: string
}
export interface TripCursor { departure: number; id: string }
export interface TripPage { items: Trip[]; next: TripCursor | null }
export interface Disruption {
  bookingId: string; tripId: string; originId: string; destinationId: string; departure: number; category: string; reason: string; cancelledAt: number
}
export interface Booking { id: string; tripId: string; seat: number; state: string }
export interface DraftLeg { position: number; tripId: string; bookingId: string | null; bookingState: string | null; seat: number | null }
export interface Draft { id: string; originalBookingId: string; closed: boolean; legs: DraftLeg[] }
export interface Leg { tripId: string | null; origin: string; destination: string; departure: number; arrival: number }
export interface Journey { arrival: number; legs: Leg[] }
export interface JourneyOption { objective: 'EARLIEST_ARRIVAL' | 'FEWEST_TRANSFERS'; transfers: number; journey: Journey }
export interface Notice { id: string; body: string; createdAt: number }
export interface Observation { passengerId: string; tripId: string; state: string; observedAt: number | null }
export interface Grant { observerId: string; observerName: string; expiresAt: number }
export interface TripStatus { tripId: string; scheduledArrival: number; predictedArrival: number; observedAt: number | null; stale: boolean; delaySeconds: number; latitude: number | null; longitude: number | null }
export interface Resolution { intent: string; origin: string | null; destination: string | null; departure: number | null; zone: string | null; arriveBy?: number | null; objective?: string | null; clarification?: string | null; candidates?: string[]; departureLocal?: string | null; arriveByLocal?: string | null }
export interface Evidence { tripId: string | null; origin: string; destination: string; departure: number; arrival: number; state: string; availableSeats: number | null; checkedAt?: number; observedAt?: number | null; freshness?: string; estimatedArrival?: number; transferRisk?: boolean; departureLocal?: string | null; arrivalLocal?: string | null; checkedAtLocal?: string | null }
export interface Recommendation { objective: string; transfers: number; arrival: number; legs: Evidence[] }
export interface Answer { recommendations?: Recommendation[]; resolution: Resolution | null; text: string; sources: Trip[]; provider: string; journey: Journey | null; notices: Notice[] }

export class ApiError extends Error {
  constructor(public status: number) { super(`Request failed (${status})`) }
}

export class StaleSessionError extends Error {}

export class Api {
  onUnauthorized?: () => void
  private session = ''
  private generation = 0
  get token() { return this.session }
  set token(value: string) {
    this.session = value
    this.generation++
  }

  async request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
    const generation = this.generation
    const response = await fetch('/api' + path, {
      method,
      headers: {
        ...(this.token ? { Authorization: 'Bearer ' + this.token } : {}),
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' })
      },
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    const text = await response.text()
    if (generation !== this.generation) throw new StaleSessionError()
    if (response.status === 401 && this.session && this.onUnauthorized) {
      this.onUnauthorized()
      throw new StaleSessionError()
    }
    if (!response.ok) throw new ApiError(response.status)
    return (text ? JSON.parse(text) : undefined) as T
  }
}

export const epoch = () => Math.floor(Date.now() / 1000)
export const displayTime = (seconds: number) => new Date(seconds * 1000).toLocaleString([], {
  month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZoneName: 'short'
})
