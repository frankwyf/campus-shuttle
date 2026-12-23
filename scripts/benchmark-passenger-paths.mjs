// Run only against a fresh, disposable synthetic demo on loopback.
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import { resolve } from 'node:path'
import { readFile, writeFile } from 'node:fs/promises'
const root = fileURLToPath(new URL('../', import.meta.url))
const [version, confirm, output] = process.argv.slice(2)
if (!['baseline', 'candidate'].includes(version) || confirm !== '--confirm-synthetic' || !output ||
    !process.env.SHUTTLE_DEMO_PASSWORD) {
  throw Error('Usage: SHUTTLE_DEMO_PASSWORD=... node scripts/benchmark-passenger-paths.mjs baseline|candidate --confirm-synthetic OUTPUT')
}
const require = createRequire(resolve(root, 'web/package.json'))
const { chromium } = require('@playwright/test')
const tasks = JSON.parse(await readFile(resolve(root, 'evals/passenger-tasks-v1.json'), 'utf8'))
const base = 'http://127.0.0.1:8080/api'
async function api(path, data, token) {
  const response = await fetch(base + path, {
    method: data === undefined ? 'GET' : 'POST',
    headers: { 'Content-Type': 'application/json', ...(token ? {Authorization:'Bearer ' + token} : {}) },
    ...(data === undefined ? {} : {body: JSON.stringify(data)})
  })
  const body = await response.text()
  if (!response.ok) throw Error(path + ' returned ' + response.status)
  return body ? JSON.parse(body) : null
}
const password = process.env.SHUTTLE_DEMO_PASSWORD
const dispatcher = (await api('/login', {username:'dispatcher',password})).token
const passenger = (await api('/login', {username:'passenger',password})).token
const now = Math.floor(Date.now()/1000)
const fixtures = []
for (const task of tasks) {
  const names = ['Origin ', 'Destination '].map(s => s + task.id)
  for (const name of names) await api('/stops', {name}, dispatcher)
  const stops = await api('/stops', undefined, dispatcher)
  const [originId,destinationId] = names.map(name => stops.find(s=>s.name===name).id)
  const offsets = ['cancel-rebook','seat-race'].includes(task.scenario) ? [3600,4200,4800] : [4200]
  for (const offset of offsets) await api('/trips', {originId,destinationId,departure:now+offset,
    arrival:now+offset+300,capacity:1,vehicle:task.id+'-'+offset},dispatcher)
  const trips = await api('/trips?from='+now,undefined,dispatcher)
  const ids = offsets.map(offset => trips.find(t=>t.vehicle===task.id+'-'+offset).id)
  if (ids.length > 1) {
    await api('/bookings',{tripId:ids[0],seat:1,requestKey:task.id+'-original'},passenger)
    await api('/trips/'+ids[0]+'/cancel',{reason:'Synthetic',category:'OTHER'},dispatcher)
  }
  fixtures.push({originId,destinationId,ids})
}
const browser = await chromium.launch({
  ...(process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE ? {executablePath:process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE} : {}),
  headless:true
})
const page = await browser.newPage({timezoneId:'UTC'})
page.setDefaultTimeout(10000)
await page.goto('http://127.0.0.1:5173/')
let steps=0, changes=0, active=-1
const nav = page.locator('nav.nav button')
async function sync(index) {
  await page.waitForFunction(i=>document.querySelectorAll('nav.nav button')[i]?.classList.contains('active'),index)
  if(active!==-1 && active!==index) changes++
  active=index
}
async function click(locator) { steps++; await locator.click() }
async function fill(locator,value) { steps++; await locator.fill(value) }
async function select(locator,value) { steps++; await locator.selectOption(value) }
async function go(index) { if (active!==index) { await click(nav.nth(index)); await sync(index) } }
async function login() {
  await fill(page.locator('input[autocomplete="username"]'),'passenger')
  await fill(page.locator('input[autocomplete="current-password"]'),password)
  await click(page.locator('form.login button'))
  await sync(0)
}
async function clickText(pattern) { await click(page.getByRole('button',{name:pattern}).first()) }
async function answer(form) {
  const response = page.waitForResponse(r=>r.url().endsWith('/api/assistant') && r.request().method()==='POST')
  await click(form.locator('button').first())
  return (await response).json()
}
const results=[]
for (let i=0;i<tasks.length;i++) {
  const task=tasks[i], f=fixtures[i], started=Date.now()
  steps=0; changes=0
  try {
    await page.reload()
    active=-1
    await login()
    await select(page.getByLabel('Language'),task.caseId.split('-').slice(0,-2).join('-'))
    // Start each measurement at the relevant workspace.
    await go(['plan','clarify'].includes(task.scenario)?2:3)
    steps=0; changes=0
    if (['plan','clarify'].includes(task.scenario)) {
      const form=page.locator('form').filter({has:page.locator('input[placeholder="Ask about a stop"]')})
      const question=form.locator('input[placeholder="Ask about a stop"]')
      await fill(question,task.scenario==='clarify'?'08:40':'Plan a journey')
      if(task.scenario==='clarify') {
        const first=await answer(form)
        if(first.resolution?.intent!=='clarify') throw Error('Expected clarification')
      }
      steps++; await form.locator('input[type="checkbox"]').first().check()
      await select(form.locator('select').nth(0),f.originId)
      await select(form.locator('select').nth(1),f.destinationId)
      await fill(form.locator('input[type="datetime-local"]').first(),new Date((now+300)*1000).toISOString().slice(0,16))
      const result=await answer(form)
      if(!result.recommendations?.length) throw Error('No journey')
      if(version==='candidate') { await clickText(/Continue to booking|继续预约|予約に進む/); await sync(3) }
      else { await go(3); await select(page.getByLabel('Trip',{exact:true}),f.ids[0]) }
      const bookingResponse=page.waitForResponse(r=>r.url().endsWith('/api/bookings') && r.request().method()==='POST')
      await clickText(/^(Reserve|确认预约|予約する)$/)
      const booked=await bookingResponse
      if(!booked.ok()) throw Error('Booking returned '+booked.status())
    } else {
      const row=()=>page.locator('.row').filter({hasText:f.ids[0]}).filter({has:page.getByRole('button',{name:/Ask assistant|询问助手|アシスタントに質問/})})
      await click(row().getByRole('button',{name:/Ask assistant|询问助手|アシスタントに質問/}))
      await sync(2)
      if(version==='candidate') {
        await clickText(/^(Start replacement|开始改乘|代替便の予約を開始)$/); await sync(3)
      } else {
        await go(3)
        await click(page.locator('.row').filter({hasText:f.ids[0]}).filter({has:page.getByRole('button',{name:/^(Find replacement|查找改乘方案|代替便を検索)$/})}).getByRole('button',{name:/^(Find replacement|查找改乘方案|代替便を検索)$/}).first()); await sync(1)
        await clickText(/^(Start replacement|开始改乘|代替便の予約を開始)$/); await sync(3)
      }
      if(task.scenario==='seat-race') {
        await api('/bookings',{tripId:f.ids[1],seat:1,requestKey:task.id+'-race'},passenger)
        await clickText(/^(Confirm segment|确认此段|区間を確定)$/)
        await clickText(/^(Replan remaining|重新规划剩余行程|残りの経路を再検索)$/); await sync(1)
        await clickText(/^(Update remaining|更新剩余行程|残りの経路を更新)$/); await sync(3)
      }
      await clickText(/^(Confirm segment|确认此段|区間を確定)$/)
      await page.getByText(/^CONFIRMED · (Seat|座位|座席) 1$/).first().waitFor()
      await clickText(/^(Close replacement|关闭改乘|代替便の予約を閉じる)$/)
    }
    const bookings=await api('/bookings',undefined,passenger)
    const expected=f.ids[task.scenario==='seat-race'?2:task.scenario==='cancel-rebook'?1:0]
    if(!bookings.some(b=>b.tripId===expected && b.state==='CONFIRMED')) throw Error('Expected confirmed booking missing')
    results.push({id:task.id,scenario:task.scenario,completed:true,steps,pageChanges:changes,elapsedMs:Date.now()-started})
  } catch(error) {
    results.push({id:task.id,scenario:task.scenario,completed:false,steps,pageChanges:changes,error:String(error).slice(0,800)})
  }
}
await browser.close()
await writeFile(output,JSON.stringify({version,clock:'relative to isolated run start',results},null,2)+'\n')
console.log(JSON.stringify(results.map(r=>({id:r.id,completed:r.completed,steps:r.steps,pageChanges:r.pageChanges,error:r.error}))))

if (results.some(r => !r.completed)) process.exitCode = 1
