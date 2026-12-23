import { publishedVersion } from './version.mjs'
export const stops = ['North Gate', 'Library', 'South Hall']
export const trips = [
  { id: 'DEMO-101', from: 0, to: 1, departure: 550, arrival: 560 },
  { id: 'DEMO-102', from: 1, to: 2, departure: 565, arrival: 575 },
  { id: 'DEMO-103', from: 0, to: 2, departure: 555, arrival: 585 },
  { id: 'DEMO-104', from: 2, to: 0, departure: 600, arrival: 625 },
  { id: 'DEMO-105', from: 1, to: 0, departure: 590, arrival: 600 },
  { id: 'DEMO-106', from: 1, to: 2, departure: 580, arrival: 595 }
]

// Fixed, browser-only sample network. Transfers require two minutes.
export function plan(origin, destination, departure, cancelled = new Set()) {
  if (![origin, destination, departure].every(Number.isInteger) ||
      !stops[origin] || !stops[destination] || departure < 0 || departure >= 1440) return null
  const best = new Map([[origin, departure]]), previous = new Map(), queue = [[origin, departure]]
  while (queue.length) {
    queue.sort((a, b) => a[1] - b[1] || a[0] - b[0])
    const [stop, time] = queue.shift()
    if (time !== best.get(stop)) continue
    if (stop === destination) {
      const legs = []
      for (let at = stop; at !== origin;) {
        const leg = previous.get(at)
        legs.unshift(leg)
        at = leg.from
      }
      return { arrival: time, legs }
    }
    for (const trip of trips) {
      if (cancelled.has(trip.id) || trip.from !== stop ||
          trip.departure < time + (stop === origin ? 0 : 2)) continue
      if (trip.arrival < (best.get(trip.to) ?? Infinity)) {
        best.set(trip.to, trip.arrival)
        previous.set(trip.to, trip)
        queue.push([trip.to, trip.arrival])
      }
    }
  }
  return null
}

// The replacement begins at the cancelled reservation's origin.
export function replacementPlan(cancelled = new Set()) {
  return cancelled.has('DEMO-102') ? plan(1, 2, 565, cancelled) : null
}

export function nextService(origin, departure, cancelled = new Set()) {
  if (!Number.isInteger(origin) || !stops[origin] ||
      !Number.isInteger(departure) || departure < 0 || departure >= 1440) return null
  return trips.filter(t => t.from === origin && t.departure >= departure && !cancelled.has(t.id))
    .sort((a, b) => a.departure - b.departure || a.id.localeCompare(b.id))[0] ?? null
}

export function formatTime(t) {
  return String(Math.floor(t / 60)).padStart(2, '0') + ':' + String(t % 60).padStart(2, '0')
}

export const translations = {
  en: {
    goalQuestion: 'Plan for tomorrow morning?', goalClarify: 'Which departure time should the demo use? The sample day is 10 April 2030 in Asia/Tokyo.', goalConfirm: 'Confirm 09:00', goalRisk: 'DEMO-101 is 14 minutes late in this simulation. Arrival 09:24 leaves one minute for a two-minute transfer to DEMO-102. Review the replacement after cancelling the second trip.',
    sectionsLabel: 'Sections', languageLabel: 'Language', screensLabel: 'Workspace screenshots', questionsLabel: 'Example questions', openImage: 'Open full-size screenshot',
    designAlt: 'Web and mobile clients connect to the API and database, with an optional model boundary.', north: 'North Gate', library: 'Library', south: 'South Hall',
    skip: 'Skip to content', navDemo: 'Demo', navWorkspace: 'Workspace', navAssistant: 'Assistant',
    badge: `Self-hosted pilot · v${publishedVersion}`, heroTitle: 'Campus transit, from timetable to boarding.',
    heroText: 'Plan journeys, reserve seats and manage service changes in one self-hosted workspace for passengers and operators.',
    tryDemo: 'Explore the demo', release: `View v${publishedVersion} release`, sampleNetwork: 'Sample network', earliest: 'Earliest arrival',
    interactive: 'Interactive demo', planner: 'Journey planner', synthetic: 'Synthetic data',
    plannerText: 'Explore a fixed sample timetable in your browser. No account or live service is connected.',
    from: 'From', to: 'To', departure: 'Departure', find: 'Find earliest arrival',
    scenario: 'Service cancellation', scenarioText: 'Cancel the Library to South Hall sample trip, find a replacement and confirm a sample seat. The assistant can show the replacement reference.',
    findReplacement: 'Find replacement', confirmReplacement: 'Confirm sample seat', replacementConfirmed: 'Replacement seat confirmed', cancelFirst: 'Cancel the sample trip to find a replacement.', questionReplacement: 'Replacement for the cancelled booking?',
    cancelTrip: 'Cancel sample trip', reset: 'Reset scenario', confirmed: 'Sample trip active · reservation confirmed',
    cancelled: 'Sample trip cancelled · reservation cancelled', product: 'Product tour', workspace: 'Inside the workspace',
    workspaceText: 'Explore the actual web interface with synthetic records. The Flutter client supports Android and iOS passenger journeys.',
    passenger: 'Passenger', operations: 'Operations', import: 'Schedule import', reservation: 'Reservations', assistant: 'Assistant',
    passengerCaption: 'Passenger workspace · timetable and journey planning',
    operationsCaption: 'Dispatcher workspace · routes, vehicles and service calendars',
    importCaption: 'Schedule import · review the synthetic preview before confirmation',
    reservationCaption: 'Reservation workspace · review bookings and ticket state',
    assistantCaption: 'Assistant workspace · answers with verified timetable references',
    readOnly: 'Read-only assistance', assistantTitle: 'Answers with timetable references',
    assistantText: 'Try a fixed example of the local assistant. Facts come from the same synthetic timetable. This demo makes no model or API calls.',
    questionJourney: 'How do I reach South Hall?', questionNext: 'Next service from North Gate?', questionNone: 'Any service after 11:40?',
    modelLimit: 'The product can optionally use a model to select known references and display styles. External explanation requires a separate opt-in.',
    design: 'System design', designTitle: 'One API, web and mobile clients',
    designText: 'The self-hosted API manages authorization, timetables and bookings. Optional model access is bounded by the server.',
    getStarted: 'Get started', run: 'Run locally', runText: 'With Docker Compose, Python 3 and Make, run this command from the repository.',
    local: 'Open the local workspace on port 5173. The demo uses synthetic data.',
    guide: 'Product guide', source: 'Source repository', backTop: 'Back to top',
    arrival: 'Arrival', noRoute: 'No remaining journey in the sample timetable.', sameStop: 'You are already at this stop.',
    reference: 'Timetable references', next: 'Next departure', noService: 'No service remains after 11:40 in this sample.'
  },
  'zh-CN': {
    goalQuestion: '规划明天早上的行程？', goalClarify: '请确认出发时间。示例日期为 2030 年 4 月 10 日，时区为 Asia/Tokyo。', goalConfirm: '确认 09:00', goalRisk: '模拟中 DEMO-101 晚点 14 分钟。09:24 到站，距离 DEMO-102 发车仅 1 分钟，低于 2 分钟的换乘要求。取消第二段后可查看替代班次。',
    sectionsLabel: '页面导航', languageLabel: '语言', screensLabel: '工作台截图', questionsLabel: '示例问题', openImage: '打开完整截图',
    designAlt: 'Web 和移动客户端连接 API 与数据库，模型访问有独立边界。', north: '北门', library: '图书馆', south: '南楼',
    skip: '跳至正文', navDemo: '演示', navWorkspace: '工作台', navAssistant: '助手',
    badge: `自托管试点 · v${publishedVersion}`, heroTitle: '校园交通，从班表到登车。',
    heroText: '面向乘客和运营人员的自托管工作台，支持行程规划、座位预约和班次变更管理。',
    tryDemo: '体验互动演示', release: `查看 v${publishedVersion} 发布`, sampleNetwork: '示例网络', earliest: '最早到达',
    interactive: '互动演示', planner: '行程规划器', synthetic: '合成数据',
    plannerText: '在浏览器中体验固定的示例班表。演示未连接账号或实时服务。',
    from: '出发站', to: '到达站', departure: '出发时间', find: '查找最早到达',
    scenario: '班次取消', scenarioText: '取消图书馆至南楼的示例班次，查找替代行程并确认示例座位。助手可展示替代班次引用。',
    findReplacement: '查找替代行程', confirmReplacement: '确认示例座位', replacementConfirmed: '替代座位已确认', cancelFirst: '请先取消示例班次，再查找替代行程。', questionReplacement: '取消的预约如何改乘？',
    cancelTrip: '取消示例班次', reset: '重置场景', confirmed: '示例班次运行中 · 预约已确认',
    cancelled: '示例班次已取消 · 预约已取消', product: '产品导览', workspace: '探索工作台',
    workspaceText: '查看使用合成记录的真实 Web 界面。Flutter 客户端支持 Android 和 iOS 乘客流程。',
    passenger: '乘客', operations: '运营', import: '班表导入', reservation: '预约', assistant: '助手',
    passengerCaption: '乘客工作台 · 班表与行程规划', operationsCaption: '调度工作台 · 路线、车辆和服务日历',
    importCaption: '班表导入 · 确认前检查合成数据预览', reservationCaption: '预约工作台 · 查看预约与票据状态',
    assistantCaption: '助手工作台 · 带已核对班表引用的回答',
    readOnly: '只读辅助', assistantTitle: '带班表引用的回答',
    assistantText: '体验本地助手的固定示例。事实来自同一份合成班表，演示不会调用模型或 API。',
    questionJourney: '如何到达南楼？', questionNext: '北门下一班是什么？', questionNone: '11:40 后还有班次吗？',
    modelLimit: '产品可选用模型来选择已知引用和展示样式。外部解释需要单独明确同意。',
    design: '系统设计', designTitle: '统一 API、Web 与移动客户端',
    designText: '自托管 API 管理授权、班表和预约。可选模型访问由服务端限制。',
    getStarted: '开始使用', run: '本地运行', runText: '准备 Docker Compose、Python 3 和 Make 后，在仓库中运行此命令。',
    local: '在 5173 端口打开本地工作台。演示使用合成数据。',
    guide: '产品指南', source: '源码仓库', backTop: '返回顶部',
    arrival: '到达', noRoute: '示例班表中没有剩余行程。', sameStop: '您已在此站。',
    reference: '班表引用', next: '下一班出发', noService: '此示例中 11:40 后没有剩余班次。'
  },
  ja: {
    goalQuestion: '明日の朝の経路を検索しますか？', goalClarify: '出発時刻を確認してください。サンプル日は 2030 年 4 月 10 日、時刻帯は Asia/Tokyo です。', goalConfirm: '09:00 を確認', goalRisk: 'この例では DEMO-101 が 14 分遅延します。09:24 到着では DEMO-102 の出発まで 1 分しかなく、必要な 2 分を満たしません。第二区間の取消後に代替便を確認できます。',
    sectionsLabel: 'ページ内ナビゲーション', languageLabel: '言語', screensLabel: '画面のスクリーンショット', questionsLabel: '質問例', openImage: '画像を原寸で開く',
    designAlt: 'Web とモバイルは API とデータベースに接続し、モデルアクセスには境界があります。', north: '北門', library: '図書館', south: '南館',
    skip: '本文へ移動', navDemo: 'デモ', navWorkspace: '画面紹介', navAssistant: 'アシスタント',
    badge: `セルフホスト試験導入 · v${publishedVersion}`, heroTitle: '時刻表から乗車まで、キャンパス交通を支援。',
    heroText: '乗客と運行担当者向けのセルフホスト型ワークスペースで、経路検索、座席予約、運行変更を管理します。',
    tryDemo: 'デモを試す', release: `v${publishedVersion} リリースを見る`, sampleNetwork: 'サンプル路線', earliest: '最早到着',
    interactive: '操作デモ', planner: '行程プランナー', synthetic: '合成データ',
    plannerText: 'ブラウザーで固定のサンプル時刻表を試せます。アカウントや実運行には接続しません。',
    from: '出発地', to: '目的地', departure: '出発時刻', find: '最早到着を検索',
    scenario: '運行取消', scenarioText: '図書館から南館へのサンプル便を取り消し、代替経路を検索して座席を確定します。アシスタントで代替便の参照を確認できます。',
    findReplacement: '代替経路を検索', confirmReplacement: 'サンプル座席を確定', replacementConfirmed: '代替座席を確定しました', cancelFirst: '代替経路を検索するにはサンプル便を取り消してください。', questionReplacement: '取消された予約の代替便は？',
    cancelTrip: 'サンプル便を取消', reset: 'シナリオをリセット', confirmed: 'サンプル便は運行中 · 予約確定',
    cancelled: 'サンプル便を取消済み · 予約取消済み', product: '製品ツアー', workspace: 'ワークスペースを見る',
    workspaceText: '合成データを使った実際の Web 画面を紹介します。Flutter クライアントは Android と iOS の乗客操作に対応します。',
    passenger: '乗客', operations: '運行管理', import: '時刻表取込', reservation: '予約', assistant: 'アシスタント',
    passengerCaption: '乗客画面 · 時刻表と経路検索', operationsCaption: '運行管理画面 · 路線、車両、運行カレンダー',
    importCaption: '時刻表取込 · 確定前に合成データを確認', reservationCaption: '予約画面 · 予約と乗車券の状態を確認',
    assistantCaption: 'アシスタント画面 · 確認済み時刻表の参照付き回答',
    readOnly: '読み取り専用支援', assistantTitle: '時刻表の参照付き回答',
    assistantText: 'ローカルアシスタントの固定例を試せます。同じ合成時刻表を使用し、モデルや API は呼び出しません。',
    questionJourney: '南館への行き方は？', questionNext: '北門の次の便は？', questionNone: '11:40 以降の便は？',
    modelLimit: '製品では任意でモデルを使い、既知の参照と表示形式を選択できます。外部への説明には個別の同意が必要です。',
    design: 'システム設計', designTitle: '共通 API と Web・モバイルクライアント',
    designText: 'セルフホスト API が認可、時刻表、予約を管理します。任意のモデルアクセスはサーバーが制限します。',
    getStarted: '導入方法', run: 'ローカルで実行', runText: 'Docker Compose、Python 3、Make を用意し、リポジトリで実行します。',
    local: '5173 番ポートで画面を開きます。デモは合成データを使用します。',
    guide: '製品ガイド', source: 'ソースリポジトリ', backTop: '先頭へ戻る',
    arrival: '到着', noRoute: 'サンプル時刻表に残りの行程がありません。', sameStop: 'すでにこの停留所にいます。',
    reference: '時刻表の参照', next: '次の出発', noService: 'このサンプルでは 11:40 以降の便はありません。'
  }
}
const views = {
  passenger: ['workspace.png', 'passengerCaption'],
  operations: ['operations.png', 'operationsCaption'],
  import: ['import-preview.png', 'importCaption'],
  reservation: ['reservation-workspace.png', 'reservationCaption'],
  assistant: ['assistant-workspace.png', 'assistantCaption']
}
const localizedStops = {
  en: stops, 'zh-CN': ['北门', '图书馆', '南楼'], ja: ['北門', '図書館', '南館']
}

if (typeof document !== 'undefined') {
  const origin = document.querySelector('#origin'), destination = document.querySelector('#destination')
  let language = 'en', view = 'passenger', question = 'journey', cancelled = false, replacement = 'none', lastQuery = null, goalConfirmed = false
  const cancelledIds = () => new Set(cancelled ? ['DEMO-102'] : [])
  const time = formatTime
  function renderLegs(container, route, t) {
    if (!route) { container.textContent = t.noRoute; return }
    const heading = document.createElement('strong')
    heading.textContent = route.legs.length ? t.arrival + ' ' + time(route.arrival) : t.sameStop
    container.append(heading)
    if (!route.legs.length) return
    const list = document.createElement('ul')
    for (const leg of route.legs) {
      const item = document.createElement('li')
      item.textContent = localizedStops[language][leg.from] + ' → ' + localizedStops[language][leg.to] +
        ' · ' + time(leg.departure) + '–' + time(leg.arrival)
      list.append(item)
    }
    container.append(list)
  }
  function renderPlanner() {
    const output = document.querySelector('#result')
    output.replaceChildren()
    if (lastQuery) renderLegs(output, plan(...lastQuery, cancelledIds()), translations[language])
  }
  function renderAnswer() {
    const output = document.querySelector('#answer'), t = translations[language]
    output.replaceChildren()
    let refs = []
    document.querySelector('#confirm-goal').hidden = question !== 'goal' || goalConfirmed
    if (question === 'goal') {
      if (!goalConfirmed) output.textContent = t.goalClarify
      else {
        const route = plan(0, 2, 540, cancelledIds())
        renderLegs(output, route, t)
        const warning = document.createElement('p')
        warning.textContent = t.goalRisk
        output.append(warning)
        refs = route?.legs.map(leg => leg.id) ?? []
      }
    } else if (question === 'journey') {
      const route = plan(0, 2, 540, cancelledIds())
      renderLegs(output, route, t)
      refs = route?.legs.map(leg => leg.id) ?? []
    } else if (question === 'replacement') {
      const route = replacementPlan(cancelledIds())
      if (route) { renderLegs(output, route, t); refs = route.legs.map(leg => leg.id) }
      else output.textContent = t.cancelFirst
    } else if (question === 'next') {
      const trip = nextService(0, 540, cancelledIds())
      output.textContent = trip ? t.next + ' · ' + time(trip.departure) + ' · ' + localizedStops[language][trip.to] : t.noRoute
      if (trip) refs = [trip.id]
    } else {
      output.textContent = nextService(0, 700, cancelledIds()) ? t.next : t.noService
    }
    if (refs.length) {
      const p = document.createElement('p')
      p.className = 'reference'
      p.textContent = t.reference + ' · ' + refs.join(' · ')
      output.append(p)
    }
    for (const button of document.querySelectorAll('[data-question]'))
      button.setAttribute('aria-pressed', String(button.dataset.question === question))
  }
  function renderView() {
    const [file, caption] = views[view]
    const image = document.querySelector('#screen-image')
    image.src = './' + file
    image.alt = translations[language][caption]
    document.querySelector('#screen-link').href = './' + file
    document.querySelector('#screen-link').setAttribute('aria-label', translations[language].openImage)
    document.querySelector('#screen-caption').textContent = translations[language][caption]
    for (const button of document.querySelectorAll('[data-view]'))
      button.setAttribute('aria-pressed', String(button.dataset.view === view))
  }
  function renderScenario() {
    const t = translations[language], button = document.querySelector('#cancel-trip')
    button.textContent = cancelled ? t.reset : t.cancelTrip
    document.querySelector('#scenario-status').textContent = cancelled ? t.cancelled : t.confirmed
    const find = document.querySelector('#find-replacement')
    const confirm = document.querySelector('#confirm-replacement')
    const result = document.querySelector('#replacement-status')
    find.hidden = !cancelled || replacement !== 'none'
    confirm.hidden = replacement !== 'suggested'
    result.replaceChildren()
    if (replacement === 'suggested' || replacement === 'confirmed') {
      renderLegs(result, replacementPlan(cancelledIds()), t)
      if (replacement === 'confirmed') {
        const status = document.createElement('p')
        status.textContent = t.replacementConfirmed
        result.append(status)
      }
    }
  }
  function selectLanguage(lang) {
    language = lang
    const t = translations[lang]
    document.documentElement.lang = lang
    for (const element of document.querySelectorAll('[data-i18n]')) element.textContent = t[element.dataset.i18n]
    for (const element of document.querySelectorAll('[data-i18n-aria]')) element.setAttribute('aria-label', t[element.dataset.i18nAria])
    for (const element of document.querySelectorAll('[data-i18n-alt]')) element.alt = t[element.dataset.i18nAlt]
    for (const button of document.querySelectorAll('[data-language]'))
      button.setAttribute('aria-pressed', String(button.dataset.language === lang))
    document.querySelector('#guide').href = `https://github.com/frankwyf/campus-shuttle/tree/v${publishedVersion}/docs/guides/${lang}`
    for (const select of [origin, destination]) {
      const selected = select.value
      select.replaceChildren(...localizedStops[lang].map((name, i) => new Option(name, i)))
      if (selected !== '') select.value = selected
    }
    renderView(); renderScenario(); renderPlanner(); renderAnswer()
  }
  selectLanguage('en')
  destination.value = '2'
  for (const button of document.querySelectorAll('[data-language]'))
    button.addEventListener('click', () => selectLanguage(button.dataset.language))
  for (const button of document.querySelectorAll('[data-view]'))
    button.addEventListener('click', () => { view = button.dataset.view; renderView() })
  for (const button of document.querySelectorAll('[data-question]'))
    button.addEventListener('click', () => { question = button.dataset.question; if (question === 'goal') goalConfirmed = false; renderAnswer() })
  document.querySelector('#confirm-goal').addEventListener('click', () => { goalConfirmed = true; renderAnswer() })
  document.querySelector('#cancel-trip').addEventListener('click', () => {
    cancelled = !cancelled
    replacement = 'none'
    renderScenario(); renderPlanner(); renderAnswer()
  })
  document.querySelector('#find-replacement').addEventListener('click', () => {
    if (replacementPlan(cancelledIds())) replacement = 'suggested'
    renderScenario()
  })
  document.querySelector('#confirm-replacement').addEventListener('click', () => {
    if (replacement === 'suggested') replacement = 'confirmed'
    renderScenario()
  })
  document.querySelector('#planner').addEventListener('submit', event => {
    event.preventDefault()
    const [h, m] = document.querySelector('#departure').value.split(':').map(Number)
    lastQuery = [Number(origin.value), Number(destination.value), h * 60 + m]
    renderPlanner()
  })
}
