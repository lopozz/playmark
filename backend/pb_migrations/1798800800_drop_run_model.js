/// <reference path="../../server/pb_data/types.d.ts" />
// Each chapter has its model now, so the list of them on the run is not needed.
migrate((app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.fields.removeByName("model")
  app.save(runs)
}, (app) => {
  const runs = app.findCollectionByNameOrId("runs")
  runs.fields.add(new Field({ type: "text", name: "model", max: 300 }))
  app.save(runs)
})
