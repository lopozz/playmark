// The numbers of the usage statistics. Everything that comes from the phones is written as text,
// never as HTML.
const $ = (id) => document.getElementById(id)
let events = [], chapters = []

function el(tag, attributes, ...children) {
  const node = document.createElement(tag)
  Object.assign(node, attributes)
  node.append(...children)
  return node
}
function svg(tag, attributes, ...children) {
  const node = document.createElementNS("http://www.w3.org/2000/svg", tag)
  for (const [name, value] of Object.entries(attributes)) node.setAttribute(name, value)
  node.append(...children)
  return node
}
function hover(node, text) {
  node.addEventListener("pointermove", (e) => {
    const tip = $("tip")
    tip.textContent = text
    tip.hidden = false
    tip.style.left = Math.min(e.clientX + 12, innerWidth - tip.offsetWidth - 8) + "px"
    tip.style.top = e.clientY + 12 + "px"
  })
  node.addEventListener("pointerleave", () => { $("tip").hidden = true })
  return node
}

const card = (title, note, ...content) =>
  el("section", { className: "card" }, el("h2", {}, title), el("p", { className: "note" }, note), ...content)
const empty = () => el("p", { className: "note" }, "Nothing in this period.")
const table = (head, rows) => el("table", {},
  el("thead", {}, el("tr", {}, ...head.map((h, i) => el("th", { className: i ? "n" : "" }, h)))),
  el("tbody", {}, ...rows.map((r) => el("tr", {}, ...r.map((v, i) => el("td", { className: i ? "n" : "" }, String(v)))))))
const withTable = (chart, head, rows) => [chart, el("details", {}, el("summary", {}, "Show as table"), table(head, rows))]

// Horizontal bars, one per name.
function bars(title, note, rows) {
  if (!rows.some((r) => r[1])) return card(title, note, empty())
  const max = Math.max(...rows.map((r) => r[1])), height = 28
  const chart = svg("svg", { viewBox: `0 0 520 ${rows.length * height}`, role: "img", "aria-label": title })
  rows.forEach(([name, value], i) => {
    const y = i * height, width = (value / max) * 270
    const label = name.length > 30 ? name.slice(0, 29) + "…" : name
    chart.append(hover(svg("g", {},
      svg("rect", { class: "hit", x: 0, y, width: 520, height }),
      svg("text", { x: 0, y: y + 18 }, label),
      // Square at the baseline, rounded at the data end.
      svg("path", { class: "mark", d: value ? `M200 ${y + 7}h${Math.max(width - 4, 0)}q4 0 4 4v6q0 4 -4 4h-${Math.max(width - 4, 0)}z` : "" }),
      svg("text", { class: "number", x: 208 + (value ? Math.max(width, 4) : 0), y: y + 18 }, String(value)),
    ), `${name}: ${value}`))
  })
  return card(title, note, ...withTable(chart, ["", "Count"], rows))
}

// Columns, one per day.
function columns(title, note, days) {
  if (!days.length) return card(title, note, empty())
  const max = Math.max(1, ...days.map((d) => d[1])), step = 1000 / Math.max(days.length, 14)
  const chart = svg("svg", { viewBox: "0 0 1040 170", role: "img", "aria-label": title })
  chart.append(svg("line", { class: "line", x1: 30, x2: 1030, y1: 10, y2: 10 }), svg("text", { x: 0, y: 14 }, String(max)),
    svg("line", { class: "line", x1: 30, x2: 1030, y1: 140, y2: 140 }), svg("text", { x: 0, y: 144 }, "0"))
  days.forEach(([day, value], i) => {
    const x = 32 + i * step, width = Math.min(step - 2, 24), h = (value / max) * 130, r = Math.min(4, h, width / 2)
    chart.append(hover(svg("g", {},
      svg("rect", { class: "hit", x, y: 10, width: step, height: 130 }),
      svg("path", { class: "mark", d: value ? `M${x} 140v-${h - r}q0 -${r} ${r} -${r}h${width - 2 * r}q${r} 0 ${r} ${r}v${h - r}z` : "" }),
    ), `${day}: ${value}`))
  })
  chart.append(svg("text", { x: 32, y: 160 }, days[0][0]),
    svg("text", { x: 32 + days.length * step, y: 160, "text-anchor": days.length > 7 ? "end" : "start" }, days.at(-1)[0]))
  const section = card(title, note, ...withTable(chart, ["Day", "Count"], days))
  section.classList.add("wide")
  return section
}

// One dot per finished run.
function scatter(title, note, points) {
  if (!points.length) return card(title, note, empty())
  const maxX = Math.max(...points.map((p) => p.x), 1), maxY = Math.max(...points.map((p) => p.y), 1)
  const chart = svg("svg", { viewBox: "0 0 520 240", role: "img", "aria-label": title })
  for (const part of [0, .5, 1]) {
    const y = 200 - part * 185
    chart.append(svg("line", { class: "line", x1: 44, x2: 510, y1: y, y2: y }),
      svg("text", { x: 0, y: y + 4 }, `${Math.round(part * maxY)} s`),
      svg("text", { x: 44 + part * 456, y: 218, "text-anchor": "middle" }, String(Math.round(part * maxX))))
  }
  chart.append(svg("text", { x: 272, y: 236, "text-anchor": "middle" }, "video length in minutes"))
  for (const p of points) {
    chart.append(hover(svg("g", {},
      svg("circle", { class: "hit", cx: 44 + (p.x / maxX) * 456, cy: 200 - (p.y / maxY) * 185, r: 12 }),
      svg("circle", { class: "mark", cx: 44 + (p.x / maxX) * 456, cy: 200 - (p.y / maxY) * 185, r: 5 }),
    ), p.text))
  }
  return card(title, note, ...withTable(chart, ["Video (minutes)", "Total (seconds)"], points.map((p) => [p.x, p.y])))
}

const count = (list, key) => {
  const found = new Map()
  for (const item of list) { const k = key(item); found.set(k, (found.get(k) || 0) + 1) }
  return [...found].sort((a, b) => b[1] - a[1])
}
const median = (values) => {
  const sorted = values.filter((v) => typeof v === "number").sort((a, b) => a - b)
  const middle = Math.floor(sorted.length / 2)
  if (!sorted.length) return "–"
  return Math.round(sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2)
}
// The day in this computer's time zone, as 2027-01-31.
const dayOf = (date) => new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 10)

function tile(title, value, note) {
  return el("section", { className: "card" }, el("h2", {}, title), el("div", { className: "value" }, value),
    el("p", { className: "note" }, note))
}

function render() {
  const period = Number($("period").value)
  const first = new Date()
  first.setHours(0, 0, 0, 0)
  first.setDate(first.getDate() - period + 1)
  const list = events.map((e) => ({ ...e, at: new Date(e.time.replace(" ", "T")), details: e.details || {} }))
    .filter((e) => !period || e.at >= first)
  const named = (name) => list.filter((e) => e.name === name)
  const users = new Set(list.map((e) => e.user))

  // Who was there on which day.
  const byDay = new Map(), daysOf = new Map()
  for (const e of list) {
    const day = dayOf(e.at)
    if (!byDay.has(day)) byDay.set(day, new Set())
    byDay.get(day).add(e.user)
    if (!daysOf.has(e.user)) daysOf.set(e.user, new Set())
    daysOf.get(e.user).add(day)
  }
  const days = []
  if (list.length) {
    const start = period ? first : new Date(Math.min(...list.map((e) => e.at)))
    for (const d = new Date(start); dayOf(d) <= dayOf(new Date()); d.setDate(d.getDate() + 1)) {
      days.push([dayOf(d), byDay.get(dayOf(d))?.size || 0])
    }
  }
  const returned = [...daysOf.values()].filter((d) => d.size > 1).length

  const started = named("run_started").length, finished = named("run_finished")
  const outcomes = [["Succeeded", finished.length], ["Failed", named("run_failed").length],
    ["Cancelled", named("run_cancelled").length], ["Cut off", named("run_interrupted").length]]
  const ended = outcomes.reduce((sum, o) => sum + o[1], 0)

  const points = finished.filter((e) => e.details.video_minutes != null && e.details.total_seconds != null).map((e) => ({
    x: Number(e.details.video_minutes), y: Number(e.details.total_seconds),
    text: `${e.details.video_minutes} min video: ${e.details.total_seconds} s on ${e.device}`,
  }))
  const phones = count(finished, (e) => `${e.device}, ${e.memory_gb} GB`).map(([phone, runs]) => {
    const of = finished.filter((e) => `${e.device}, ${e.memory_gb} GB` === phone).map((e) => e.details)
    // Runs recorded before the two times were kept apart count in neither, if Gemini wrote the chapters.
    const split = of.filter((d) => d.chapters === "youtube" || d.chapters_seconds != null)
    return [phone, runs, median(of.filter((d) => d.chapters === "gemini").map((d) => d.chapters_seconds)),
      median(split.map((d) => d.ideas_seconds)), median(of.map((d) => d.embedding_seconds)),
      median(of.map((d) => d.matching_seconds)), median(of.map((d) => d.total_seconds))]
  })
  const phoneCard = card("Time by phone", "Typical (median) seconds of a successful run. Chapters counts only those Gemini wrote. Embedding runs at the same time as both.",
    phones.length ? table(["Phone", "Runs", "Chapters", "Ideas", "Embedding", "Matching", "Total"], phones) : empty())
  phoneCard.classList.add("wide")

  // One request to one model. The time counts only for the ones that were answered.
  const requests = named("llm_request")
  const models = count(requests, (e) => `${e.details.model}|${e.details.task}`).map(([key]) => {
    const [model, task] = key.split("|")
    const of = requests.filter((e) => e.details.model === model && e.details.task === task).map((e) => e.details)
    const answered = of.filter((d) => d.result === "answered")
    const decimal = (values) => values.length ? median(values.map((v) => v * 10)) / 10 : "–"
    return [`${model}, ${task}`, answered.length, decimal(answered.map((d) => d.seconds)),
      decimal(answered.filter((d) => d.characters).map((d) => d.seconds / d.characters * 1000)),
      of.filter((d) => d.result === "skipped").length, of.filter((d) => d.result === "unreadable").length]
  })
  const modelCard = card("Time by model", "One row for each model and task. Typical (median) seconds of an answered request.",
    models.length ? table(["Model and task", "Answered", "Seconds", "Per 1,000 characters", "Skipped", "Unreadable"], models) : empty())
  modelCard.classList.add("wide")

  const tiles = el("div", { className: "tiles" },
    tile("Users", String(users.size), "who share statistics and did something"),
    tile("Came back", users.size ? `${returned} of ${users.size}` : "–", "used the app on two days or more"),
    tile("Setup", `${named("setup_finished").length} of ${named("setup_started").length}`, "finished, of those started"),
    tile("Successful runs", ended ? `${Math.round((finished.length / ended) * 100)}%` : "–", `${finished.length} of ${ended} that ended, ${started} started`))

  $("board").replaceChildren(
    tiles,
    columns("Users per day", "Days in this computer's time zone.", days),
    bars("How runs ended", "Creating the ideas of a video.", outcomes),
    bars("Why runs failed", "The kind of error.", count(named("run_failed"), (e) => String(e.details.reason))),
    bars("Where the link came from", "Runs started.", count(named("run_started"), (e) => String(e.details.source))),
    scatter("Time against video length", "One dot for each successful run.", points),
    phoneCard,
    modelCard,
    bars("What people do with ideas", "Number of times.", [
      ["Videos opened", named("video_opened").length], ["Ideas opened", named("idea_opened").length],
      ["Transcripts opened", named("transcript_opened").length], ["Ideas copied", named("idea_copied").length],
      ["Share menu opened", named("idea_shared").length]]),
    bars("Where ideas are shared", "The app picked in the share menu.", count(named("share_target"), (e) => String(e.details.app))),
    bars("Training data by model", "Chapters whose ideas each model wrote. All time, whatever the period.",
      count(chapters, (c) => c.model || "unknown")),
  )
}

async function all(collection, fields, token) {
  const items = []
  for (let page = 1; ; page++) {
    const answer = await fetch(`/api/collections/${collection}/records?perPage=1000&page=${page}&skipTotal=true&fields=${fields}`,
      { headers: { Authorization: token } })
    if (!answer.ok) throw Object.assign(new Error(`The server answered ${answer.status}.`), { status: answer.status })
    const found = (await answer.json()).items
    items.push(...found)
    if (found.length < 1000) return items
  }
}

function show(loggedIn) {
  $("login").hidden = loggedIn
  $("board").hidden = $("controls").hidden = !loggedIn
}

async function load() {
  const token = sessionStorage.getItem("token")
  if (!token) return show(false)
  $("message").textContent = "Loading…"
  try {
    events = await all("events", "name,time,user,device,memory_gb,details", token)
    chapters = await all("chapters", "model", token)
    $("message").textContent = ""
    show(true)
    render()
  } catch (error) {
    // An expired login: ask again. The server hides the records from anyone who is not the admin.
    if (error.status === 401 || error.status === 403) { sessionStorage.removeItem("token"); show(false) }
    $("message").textContent = error.message
  }
}

$("login").addEventListener("submit", async (e) => {
  e.preventDefault()
  const answer = await fetch("/api/collections/_superusers/auth-with-password", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ identity: $("email").value, password: $("password").value }),
  })
  $("password").value = ""
  if (!answer.ok) { $("message").textContent = "Wrong email or password."; return }
  // Kept only until this tab is closed.
  sessionStorage.setItem("token", (await answer.json()).token)
  load()
})
$("period").addEventListener("change", render)
$("reload").addEventListener("click", load)
$("logout").addEventListener("click", () => { sessionStorage.removeItem("token"); $("message").textContent = ""; show(false) })
load()
