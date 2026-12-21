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
const translations = {
  en: {
    heroTitle: 'Plan the next campus journey.', heroText: 'Explore timetable-aware routing with a fixed synthetic network. The full workspace adds reservations, ticket validation and service operations.',
    demo: 'Interactive demo', planner: 'Try the journey planner', demoText: 'This offline demonstration uses a fixed synthetic timetable.',
    from: 'From', to: 'To', departure: 'Departure', find: 'Find earliest arrival', web: 'Web workspace', service: 'Service at a glance',
    operations: 'Operations workspace', design: 'System design', clients: 'One API, two clients', assistant: 'Read-only assistance',
    run: 'Run locally', runText: 'From a checkout with Docker Compose, Python 3 and Make, run', local: 'Open the local workspace on port 5173. The bundled data is synthetic.',
    source: 'Source and documentation', guide: 'Product guide', arrival: 'Arrival', noRoute: 'No remaining journey in the sample timetable.',
    stops: ['North Gate', 'Library', 'South Hall']
  },
  'zh-CN': {
    heroTitle: '规划下一段校园行程。', heroText: '使用固定的合成网络体验班表路径规划。完整工作台还提供座位预约、车票核销和服务运营。',
    demo: '互动演示', planner: '体验行程规划', demoText: '此离线演示使用固定的合成班表。',
    from: '出发站', to: '到达站', departure: '出发时间', find: '查找最早到达', web: 'Web 工作台', service: '服务一览',
    operations: '运营工作台', design: '系统设计', clients: '一个 API，两个客户端', assistant: '只读助手',
    run: '本地运行', runText: '准备 Docker Compose、Python 3 和 Make 后，在仓库中运行', local: '在 5173 端口打开本地工作台。随附数据为合成数据。',
    source: '源码与文档', guide: '产品指南', arrival: '到达', noRoute: '示例班表中没有剩余行程。',
    stops: ['北门', '图书馆', '南楼']
  },
  ja: {
    heroTitle: '次のキャンパス行程を計画。', heroText: '固定の合成ネットワークで時刻表に基づく経路検索を試せます。ワークスペースでは座席予約、検札、運行管理も利用できます。',
    demo: 'インタラクティブデモ', planner: '行程検索を試す', demoText: 'このオフラインデモは固定の合成時刻表を使用します。',
    from: '出発地', to: '目的地', departure: '出発時刻', find: '最早到着を検索', web: 'Web ワークスペース', service: '運行の概要',
    operations: '運行管理画面', design: 'システム設計', clients: '一つの API と二つのクライアント', assistant: '読み取り専用支援',
    run: 'ローカルで実行', runText: 'Docker Compose、Python 3、Make を用意して実行します', local: '5173 番ポートでローカル画面を開きます。付属データは合成データです。',
    source: 'ソースとドキュメント', guide: '製品ガイド', arrival: '到着', noRoute: 'サンプル時刻表に残りの行程がありません。',
    stops: ['北門', '図書館', '南館']
  }
}
if (typeof document !== 'undefined') {
  const origin = document.querySelector('#origin'), destination = document.querySelector('#destination')
  let language = 'en'
  function selectLanguage(lang) {
    language = lang
    const t = translations[lang]
    document.documentElement.lang = lang
    for (const element of document.querySelectorAll('[data-i18n]')) element.textContent = t[element.dataset.i18n]
    for (const button of document.querySelectorAll('[data-language]')) button.setAttribute('aria-pressed', String(button.dataset.language === lang))
    document.querySelector('#guide').href = 'https://github.com/frankwyf/campus-shuttle/tree/main/docs/guides/' + lang
    for (const select of [origin, destination]) {
      const selected = select.value
      select.replaceChildren(...t.stops.map((name, i) => new Option(name, i)))
      if (selected !== '') select.value = selected
    }
    document.querySelector('#result').replaceChildren()
  }
  selectLanguage('en')
  destination.value = '2'
  for (const button of document.querySelectorAll('[data-language]')) button.addEventListener('click', () => selectLanguage(button.dataset.language))
  const format = t => String(Math.floor(t/60)).padStart(2,'0') + ':' + String(t%60).padStart(2,'0')
  document.querySelector('#planner').addEventListener('submit', event => {
    event.preventDefault()
    const [h,m] = document.querySelector('#departure').value.split(':').map(Number)
    const result = plan(Number(origin.value), Number(destination.value), h*60+m)
    const output = document.querySelector('#result'), t = translations[language]
    output.replaceChildren()
    if (!result) { output.textContent = t.noRoute; return }
    const heading = document.createElement('strong'); heading.textContent = t.arrival + ' ' + format(result.arrival); output.append(heading)
    const list = document.createElement('ul')
    for (const leg of result.legs) {
      const item = document.createElement('li')
      item.textContent = t.stops[leg.from] + ' → ' + t.stops[leg.to] + ' · ' + format(leg.departure) + '–' + format(leg.arrival)
      list.append(item)
    }
    output.append(list)
  })
}
