/// <reference path="../../server/pb_data/types.d.ts" />
// POST /api/events: { "events": [ { "id", "name", "time", "user", "app_version", "device",
//   "android", "processor", "memory_gb", "details": {} } ] }
//
// TODO before the public release: limit how much one phone can send.
routerAdd("POST", "/api/events", (e) => {
  const events = e.requestInfo().body.events
  if (!events || !events.length || events.length > 100) throw new BadRequestError("Invalid events")

  let stored = 0
  e.app.runInTransaction((app) => {
    const collection = app.findCollectionByNameOrId("events")
    for (const event of events) {
      const value = (name, max) => String(event[name] || "").slice(0, max)
      // One bad event is left out: it must not block the others.
      if (!/^[a-z0-9]{15}$/.test(event.id) || !/^[a-z_]{1,50}$/.test(event.name)) continue
      if (!value("user", 36) || isNaN(Date.parse(event.time))) continue
      // Sent again because the answer was lost: it is already here.
      if (app.findRecordsByFilter("events", "id = {:id}", "", 1, 0, { id: event.id }).length) continue

      const record = new Record(collection)
      record.set("id", event.id)
      record.set("name", event.name)
      record.set("time", event.time)
      record.set("user", value("user", 36))
      record.set("app_version", value("app_version", 50))
      record.set("device", value("device", 100))
      record.set("android", value("android", 20))
      record.set("processor", value("processor", 40))
      record.set("memory_gb", Number(event.memory_gb) || 0)
      record.set("details", event.details || {})
      app.save(record)
      stored++
    }
  })
  return e.json(200, { stored: stored })
}, $apis.bodyLimit(256 * 1024))
