/// <reference path="../../server/pb_data/types.d.ts" />
// POST /api/feedback: { "id", "message", "email"?, "app_version", "device" }
//
// TODO before the public release: limit how much one phone can send.
routerAdd("POST", "/api/feedback", (e) => {
  const body = e.requestInfo().body
  const value = (name, max) => String(body[name] || "").trim().slice(0, max)
  // The phone chooses the record id, so a message sent twice is stored once.
  const id = value("id", 20)
  const message = value("message", 4000)
  if (!/^[a-z0-9]{15}$/.test(id) || !message) throw new BadRequestError("Invalid feedback")

  // Sent again because the answer was lost: it is already here.
  const found = e.app.findRecordsByFilter("feedback", "id = {:id}", "", 1, 0, { id: id })
  if (found.length === 0) {
    const record = new Record(e.app.findCollectionByNameOrId("feedback"))
    record.set("id", id)
    record.set("message", message)
    record.set("email", value("email", 200))
    record.set("app_version", value("app_version", 50))
    record.set("device", value("device", 200))
    e.app.save(record)
  }
  return e.json(200, { received: id })
}, $apis.bodyLimit(32 * 1024))
