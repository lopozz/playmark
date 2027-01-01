/// <reference path="../../server/pb_data/types.d.ts" />
// What users write with "Send feedback". Only the server's superuser can read it.
migrate((app) => {
  const text = (name, max, required) => ({ name: name, type: "text", max: max, required: required })
  app.save(new Collection({
    name: "feedback",
    type: "base",
    fields: [
      text("message", 4000, true),
      text("email", 200, false),
      text("app_version", 50, false),
      text("device", 200, false),
      { name: "received", type: "autodate", onCreate: true },
    ],
  }))
}, (app) => {
  app.delete(app.findCollectionByNameOrId("feedback"))
})
