/// <reference path="../../server/pb_data/types.d.ts" />
// Which model wrote what: runs.model only lists all those of a run.
migrate((app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.fields.add(new Field({ type: "text", name: "chapters_model", max: 100 })) // empty for YouTube
  app.save(runs)
  const chapters = app.findCollectionByNameOrId("chapters")
  chapters.fields.add(new Field({ type: "text", name: "model", max: 100 })) // wrote the ideas
  app.save(chapters)

  // Earlier runs with only one model: it wrote all their chapters. The others stay unknown.
  app.db().newQuery(
    "UPDATE chapters SET model = COALESCE((SELECT model FROM runs " +
    "WHERE runs.id = chapters.run AND instr(runs.model, ',') = 0), '')"
  ).execute()
}, (app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.fields.removeByName("chapters_model")
  app.save(runs)
  const chapters = app.findCollectionByNameOrId("chapters")
  chapters.fields.removeByName("model")
  app.save(chapters)
})
