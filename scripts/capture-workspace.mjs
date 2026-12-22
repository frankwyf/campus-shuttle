// Capture synthetic product screenshots from a running local demo.
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('..', import.meta.url))
const chrome = process.env.CHROME_BIN || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const url = process.env.WORKSPACE_URL || 'http://127.0.0.1:5173'
const env = await readFile(join(root, '.env'), 'utf8').catch(() => '')
const password = process.env.SHUTTLE_DEMO_PASSWORD || env.match(/^SHUTTLE_DEMO_PASSWORD=(.+)$/m)?.[1]
if (!password) throw Error('Run make setup or provide the local demo password.')
if (!['localhost', '127.0.0.1'].includes(new URL(url).hostname)) throw Error('Use a loopback demo URL.')
const profile = await mkdtemp(join(tmpdir(), 'campus-capture-'))
const browser = spawn(chrome, [
  '--headless', '--no-first-run', '--no-default-browser-check', '--disable-background-networking',
  '--disable-extensions', '--remote-debugging-port=0', '--user-data-dir=' + profile, 'about:blank'
], { stdio: 'ignore' })
let browserError
browser.on('error', error => { browserError = error })
let ws
const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
try {
  let port
  for (let i = 0; i < 150 && !port; i++) {
    if (browserError) throw browserError
    try { port = (await readFile(join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0] } catch {}
    if (!port) await pause(200)
  }
  if (!port) throw Error('Chrome did not start.')
  const pages = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json()
  ws = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl)
  await new Promise((resolve, reject) => { ws.onopen = resolve; ws.onerror = reject })
  let id = 0
  const pending = new Map()
  ws.onmessage = event => {
    const message = JSON.parse(event.data)
    const entry = pending.get(message.id)
    if (!entry) return
    pending.delete(message.id)
    message.error ? entry.reject(message.error) : entry.resolve(message.result)
  }
  const call = (method, params = {}) => new Promise((resolve, reject) => {
    const key = ++id
    pending.set(key, { resolve, reject })
    ws.send(JSON.stringify({ id: key, method, params }))
  })
  async function evaluate(expression) {
    const result = await call('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
    if (result.exceptionDetails) throw Error(result.exceptionDetails.text)
    return result.result.value
  }
  async function wait(expression) {
    for (let i = 0; i < 150; i++) {
      try { if (await evaluate(expression)) return } catch {}
      await pause(200)
    }
    throw Error('Timed out waiting for demo UI.')
  }
  async function fill(selector, value) {
    await evaluate("(()=>{const e=document.querySelector(" + JSON.stringify(selector) +
      ");Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(e," +
      JSON.stringify(value) + ");e.dispatchEvent(new Event('input',{bubbles:true}))})()")
  }
  async function tab(name) {
    await evaluate("Array.from(document.querySelectorAll('nav button')).find(x=>x.textContent.includes(" +
      JSON.stringify(name) + ")).click()")
  }
  async function login(name) {
    await wait("!!document.querySelector('input[type=password]')")
    await fill('input[autocomplete=username]', name)
    await fill('input[type=password]', password)
    await evaluate("document.querySelector('form').requestSubmit()")
    await wait("document.body.innerText.includes('Service timetable')")
  }
  async function capture(name) {
    await pause(500)
    const result = await call('Page.captureScreenshot', { format: 'png' })
    await writeFile(join(root, 'docs/images', name + '.png'), Buffer.from(result.data, 'base64'))
  }
  await call('Page.enable')
  await call('Runtime.enable')
  await call('Network.enable')
  await call('Network.setCacheDisabled', { cacheDisabled: true })
  await call('Emulation.setDeviceMetricsOverride', { width: 1200, height: 820, deviceScaleFactor: 1, mobile: false })
  await call('Page.navigate', { url })
  await login('passenger')
  await wait("!!document.querySelector('.network-map')")
  await capture('workspace')
  await tab('Journey planner')
  await wait("document.body.innerText.includes('Find earliest arrival')")
  await evaluate("(()=>{const a=document.querySelectorAll('main form select');a[0].value='north';a[0].dispatchEvent(new Event('change',{bubbles:true}));a[1].value='south';a[1].dispatchEvent(new Event('change',{bubbles:true}));document.querySelector('main form').requestSubmit()})()")
  await wait("document.body.innerText.includes('Arrival ')")
  await capture('planner')
  await tab('Assistant')
  await wait("document.body.innerText.includes('Timetable assistant')")
  await fill('input[placeholder="Ask about a stop"]', 'Next North Gate to South Hall')
  await evaluate("document.querySelector('main form').requestSubmit()")
  await wait("document.body.innerText.includes('Source ·')")
  await capture('assistant-workspace')
  await tab('My bookings')
  await wait("!!document.querySelector('select[aria-label=Trip]')")
  await evaluate("(()=>{const s=document.querySelector('select[aria-label=Trip]');s.value='trip-1';s.dispatchEvent(new Event('change',{bubbles:true}));s.closest('form').requestSubmit()})()")
  await wait("document.body.innerText.includes('CONFIRMED')")
  await capture('reservation-workspace')
  await evaluate("Array.from(document.querySelectorAll('button')).find(x=>x.textContent.includes('Sign out')).click()")
  await login('dispatcher')
  await tab('Operations')
  await wait("document.body.innerText.includes('Service routes and vehicles')")
  await wait("!!document.querySelector('.signal-card')")
  await capture('operations')
  await evaluate("Array.from(document.querySelectorAll('h2')).find(x=>x.textContent==='Service routes and vehicles').scrollIntoView({block:'start'})")
  await capture('service-editor')
  if (process.env.CAPTURE_IMPORT_CSV) {
    const csv = await readFile(process.env.CAPTURE_IMPORT_CSV, 'utf8')
    await evaluate("(()=>{const e=document.querySelector('textarea');Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(e," +
      JSON.stringify(csv) + ");e.dispatchEvent(new Event('input',{bubbles:true}))})()")
    await evaluate("Array.from(document.querySelectorAll('button')).find(x=>x.textContent.trim()==='Preview').click()")
    await wait("document.body.innerText.includes('1 row ready for review')")
    await evaluate("document.querySelector('textarea').scrollIntoView({block:'center'})")
    await capture('import-preview')
  }

} finally {
  ws?.close()
  if (browser.pid && browser.exitCode === null) {
    browser.kill()
    await Promise.race([once(browser, 'exit'), pause(3000)])
  }
  await rm(profile, { recursive: true, force: true, maxRetries: 3 })
}
