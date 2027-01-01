/// <reference path="../../server/pb_data/types.d.ts" />
// POST /api/upload: one run of the app, with its video, chapters and ideas. It is all stored, or
// nothing is. Nothing can be read through it. The format of the package:
//
// { "id": "...", "user_id": "...", "video_id": "...", "language": "en",
//   "title": "..." (optional),
//   "chapter_source": "gemini" | "youtube", "chapters_prompt": "...", "ideas_prompt": "...",
//   "date": "2027-01-01T10:00:00Z",
//   "sentences": [{ "text": "...", "start": "00:00:00.000", "end": "00:00:02.000" }],
//   "chapters": [{ "title": "...", "start": 0, "end": 12,
//                  "ideas": [{ "title": "...", "description": "..." }] }] }
//
// TODO before the public release: limit how much one phone can send, and check that the request
// comes from the app.
routerAdd("POST", "/api/upload", (e) => {
  const body = e.requestInfo().body
  const check = (ok, what) => { if (!ok) throw new BadRequestError("Invalid package: " + what) }
  const text = (value, max) => typeof value === "string" && value.trim().length > 0 && value.length <= max
  const list = (value, max) => Array.isArray(value) && value.length <= max

  // The phone chooses the id of the run, so that a repeated upload is stored once.
  check(/^[a-z0-9]{15}$/.test(body.id), "id")
  check(text(body.user_id, 36), "user_id")
  check(/^[A-Za-z0-9_-]{11}$/.test(body.video_id), "video_id")
  check(body.chapter_source === "gemini" || body.chapter_source === "youtube", "chapter_source")
  check(text(body.ideas_prompt, 50000), "ideas_prompt")
  check(!isNaN(Date.parse(body.date)), "date")
  check(list(body.sentences, 20000) && body.sentences.length > 0, "sentences")
  const sentences = body.sentences.map((s) => {
    check(s && text(s.text, 2000) && text(s.start, 20) && text(s.end, 20), "a sentence")
    return { text: s.text, start: s.start, end: s.end }
  })
  check(list(body.chapters, 500) && body.chapters.length > 0, "chapters")
  let previousEnd = -1
  for (const c of body.chapters) {
    check(c && text(c.title, 500), "a chapter title")
    check(Number.isInteger(c.start) && Number.isInteger(c.end), "a chapter range")
    check(c.start > previousEnd && c.end >= c.start && c.end < sentences.length, "a chapter range")
    previousEnd = c.end
    check(list(c.ideas, 500), "ideas")
    for (const i of c.ideas) check(i && text(i.title, 500) && text(i.description, 5000), "an idea")
  }

  let stored = false
  e.app.runInTransaction((tx) => {
    const find = (table, filter, values) => tx.findRecordsByFilter(table, filter, "", 1, 0, values)[0]
    const add = (table, values) => {
      const record = new Record(tx.findCollectionByNameOrId(table))
      for (const key in values) record.set(key, values[key])
      tx.save(record)
      return record
    }
    // Sent again because the answer was lost: it is already here.
    if (find("runs", "id = {:id}", { id: body.id })) return

    const key = {
      video_id: body.video_id,
      language: String(body.language || "").slice(0, 20),
      fingerprint: $security.sha256(JSON.stringify(sentences)),
    }
    // Only for reading the admin page: a missing or very long title does not refuse the run.
    const title = String(body.title || "").trim().slice(0, 300)
    const video = find("videos", "video_id = {:video_id} && language = {:language} && fingerprint = {:fingerprint}", key)
      || add("videos", Object.assign({ sentences: sentences, title: title }, key))
    if (title && !video.getString("title")) {
      video.set("title", title)
      tx.save(video)
    }
    const run = add("runs", {
      id: body.id, video: video.id, user_id: body.user_id,
      chapter_source: body.chapter_source,
      chapters_model: String(body.chapters_model || "").slice(0, 100), chapters_prompt: body.chapters_prompt || "",
      ideas_prompt: body.ideas_prompt, date: new Date(body.date).toISOString(),
    })
    body.chapters.forEach((c, number) => {
      const chapter = add("chapters", {
        run: run.id, number: number, title: c.title, start: c.start, end: c.end,
        model: String(c.model || "").slice(0, 100),
      })
      c.ideas.forEach((i, position) => {
        add("ideas", { chapter: chapter.id, number: position, title: i.title, description: i.description })
      })
    })
    stored = true
  })
  return e.json(200, { received: body.id, stored: stored })
}, $apis.bodyLimit(3 * 1024 * 1024))
