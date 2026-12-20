export const stops = ['North Gate', 'Library', 'South Hall']
const trips = [
  { from: 0, to: 1, departure: 550, arrival: 560 },
  { from: 1, to: 2, departure: 565, arrival: 575 },
  { from: 0, to: 2, departure: 555, arrival: 585 },
  { from: 2, to: 0, departure: 600, arrival: 625 },
  { from: 1, to: 0, departure: 590, arrival: 600 }
]
export function plan(origin, destination, departure) {
  if (!stops[origin] || !stops[destination] || departure < 0 || departure >= 1440) return null
  const best = new Map([[origin, departure]]), previous = new Map(), queue = [[origin, departure]]
  while (queue.length) {
    queue.sort((a,b) => a[1] - b[1] || a[0] - b[0])
    const [stop, time] = queue.shift()
    if (time !== best.get(stop)) continue
    if (stop === destination) {
      const legs = []
      for (let at = stop; at !== origin;) { const leg = previous.get(at); legs.unshift(leg); at = leg.from }
      return { arrival: time, legs }
    }
    for (const trip of trips) {
      if (trip.from !== stop || trip.departure < time + (stop === origin ? 0 : 2)) continue
      if (trip.arrival < (best.get(trip.to) ?? Infinity)) {
        best.set(trip.to, trip.arrival); previous.set(trip.to, trip); queue.push([trip.to, trip.arrival])
      }
    }
  }
  return null
}
if (typeof document !== 'undefined') {
  const origin = document.querySelector('#origin'), destination = document.querySelector('#destination')
  for (const [i, name] of stops.entries()) {
    origin.add(new Option(name, i)); destination.add(new Option(name, i))
  }
  destination.value = '2'
  const format = t => String(Math.floor(t/60)).padStart(2,'0') + ':' + String(t%60).padStart(2,'0')
  document.querySelector('#planner').addEventListener('submit', event => {
    event.preventDefault()
    const [h,m] = document.querySelector('#departure').value.split(':').map(Number)
    const result = plan(Number(origin.value), Number(destination.value), h*60+m)
    const output = document.querySelector('#result'); output.replaceChildren()
    if (!result) { output.textContent = 'No remaining journey in the sample timetable.'; return }
    const heading = document.createElement('strong'); heading.textContent = 'Arrival ' + format(result.arrival); output.append(heading)
    const list = document.createElement('ul')
    for (const leg of result.legs) {
      const item = document.createElement('li')
      item.textContent = stops[leg.from] + ' → ' + stops[leg.to] + ' · ' + format(leg.departure) + '–' + format(leg.arrival)
      list.append(item)
    }
    output.append(list)
  })
}
