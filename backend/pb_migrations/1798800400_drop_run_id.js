/// <reference path="../../server/pb_data/types.d.ts" />
// The phone now chooses the id of the run record, so a second column for it is not needed.
migrate((app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.removeIndex("idx_runs")
  runs.fields.removeByName("run_id")
  app.save(runs)
}, (app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.fields.add(new Field({ type: "text", name: "run_id", max: 36 }))
  app.save(runs)
})
