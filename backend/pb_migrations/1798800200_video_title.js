/// <reference path="../../server/pb_data/types.d.ts" />
// The title of the video, only to recognise it in the admin page. Older uploads do not have it.
migrate((app) => {
  const videos = app.findCollectionByNameOrId("videos")
  videos.fields.add(new TextField({ name: "title", max: 300 }))
  app.save(videos)
}, (app) => {
  const videos = app.findCollectionByNameOrId("videos")
  videos.fields.removeByName("title")
  app.save(videos)
})
