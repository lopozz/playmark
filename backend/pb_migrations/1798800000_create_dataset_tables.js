/// <reference path="../../server/pb_data/types.d.ts" />
// The tables of the training data. No access rules are set, so only a superuser can read or
// write them; the phones will send their data through an upload route.
// A "number" is not marked as required because PocketBase would then refuse 0.
migrate((app) => {
  const text = (name, max, required = true) => ({ type: "text", name, max, required })
  const number = (name) => ({ type: "number", name, onlyInt: true, min: 0 })
  const parent = (name, collection) => ({
    type: "relation", name, collectionId: collection.id, maxSelect: 1, required: true, cascadeDelete: true,
  })
  const create = (name, fields, indexes) => {
    const collection = new Collection({
      type: "base", name, indexes,
      fields: [...fields, { type: "autodate", name: "received", onCreate: true }],
    })
    app.save(collection)
    return collection
  }

  const videos = create("videos", [
    text("video_id", 11),
    text("language", 20, false),
    { type: "json", name: "sentences", required: true, maxSize: 3000000 },
  ], ["CREATE UNIQUE INDEX idx_videos ON videos (video_id, language)"])

  const runs = create("runs", [
    text("run_id", 36), // made by the phone, so that a repeated upload is not stored twice
    parent("video", videos),
    text("user_id", 36), // random: used only to delete someone's data on request
    text("model", 100),
    text("chapters_prompt", 50000, false), // empty when the chapters are YouTube's
    text("ideas_prompt", 50000),
    { type: "select", name: "chapter_source", values: ["gemini", "youtube"], maxSelect: 1, required: true },
    { type: "date", name: "date", required: true },
  ], [
    "CREATE UNIQUE INDEX idx_runs ON runs (run_id)",
    "CREATE INDEX idx_runs_user ON runs (user_id)",
  ])

  const chapters = create("chapters", [
    parent("run", runs), number("number"), text("title", 500), number("start"), number("end"),
  ], ["CREATE UNIQUE INDEX idx_chapters ON chapters (run, number)"])

  create("ideas", [
    parent("chapter", chapters), number("number"), text("title", 500), text("description", 5000),
  ], ["CREATE UNIQUE INDEX idx_ideas ON ideas (chapter, number)"])
}, (app) => {
  for (const name of ["ideas", "chapters", "runs", "videos"]) {
    app.delete(app.findCollectionByNameOrId(name))
  }
})
