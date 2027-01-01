/// <reference path="../../server/pb_data/types.d.ts" />
// Usage statistics: one row per thing that happened. No video, title or text of anyone.
// Only the server's superuser can read them.
migrate((app) => {
  const text = (name, max, required) => ({ name: name, type: "text", max: max, required: required })
  app.save(new Collection({
    name: "events",
    type: "base",
    fields: [
      text("name", 50, true),
      { name: "time", type: "date", required: true },
      text("user", 36, true), // random, and not the one of the training data
      text("app_version", 50, false),
      text("device", 100, false),
      text("android", 20, false),
      text("processor", 40, false),
      { name: "memory_gb", type: "number" },
      { name: "details", type: "json", maxSize: 5000 },
      { name: "received", type: "autodate", onCreate: true },
    ],
    indexes: [
      "CREATE INDEX idx_events_name ON events (name, time)",
      "CREATE INDEX idx_events_user ON events (user)",
    ],
  }))
}, (app) => {
  app.delete(app.findCollectionByNameOrId("events"))
})
