/// <reference path="../../server/pb_data/types.d.ts" />
// The captions of a video can change. Chapter ranges are sentence numbers, so each different
// transcript of a video is kept apart, recognised by its fingerprint.
migrate((app) => {
  const videos = app.findCollectionByNameOrId("videos")
  videos.fields.add(new Field({ type: "text", name: "fingerprint", max: 64, required: true }))
  videos.indexes = ["CREATE UNIQUE INDEX idx_videos ON videos (video_id, language, fingerprint)"]
  app.save(videos)
}, (app) => {
  const videos = app.findCollectionByNameOrId("videos")
  videos.fields.removeByName("fingerprint")
  videos.indexes = ["CREATE UNIQUE INDEX idx_videos ON videos (video_id, language)"]
  app.save(videos)
})
