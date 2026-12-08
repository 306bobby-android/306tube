# Changelog

## 1.2.2

- Fixed playback failing with "Unable to resolve host" on networks without IPv6

## 1.2.1

- Share a video at the current time
- Fixed members-only videos failing with 403 or stuck at 360p
- Members only tag on video thumbnails
- Videos with many caption languages start faster
- Fixed the captions menu showing Off while captions are on
- Player menu closes back into its button

## 1.2.0

- Comments: tappable timestamps, mentions and links
- Comments: replies sit under the reply they answer
- Scrolling comments or the description pauses the up next countdown
- Queue keeps the last 5 played videos; Previous returns to the last one where you left it
- Previous always goes back instead of restarting (setting); toast when there is nothing before
- Picking a video with others queued asks: play now or add to the end
- Setting to hide rows on Home
- Settings split into categories
- Tabs return to their own page from a channel or search results
- Fixed a stray circle over the search filters
- Next works with autoplay off (Super-Matter)
- Optional rewind on resume and after a pause (Super-Matter)
- Audio only in the background, on by default (Super-Matter)
- Optional duration without SponsorBlock segments (Super-Matter)
- Optional on-device recommendations when signed in (Super-Matter)
- Optional session timer (Super-Matter), with a limit that stops autoplay
- Watch later: full list index, creator and progress filters, starred creators, batch removal (Super-Matter)
- Updater shows download speed, time left and install progress
- Downloads show time left for each video and the whole queue, with a 13/22 count in the notification
- Downloads cut off by the app closing resume when it opens
- Mini-player shows the video instead of its thumbnail
- Removed the queue list under the comments; the Queue button opens it
- Sharper thumbnails on full-width video cards

## 1.1.0

- Android TV Support
- TV layout with typical controller controls
- Cast to a TV running 306Tube, from the YouTube app or 306Tube on a phone
- TV: *EXPERIMENTAL* Optional background service to allow casting when backgrounded
- Fixed blank thumbnails with Random frame thumbnails on
- Hide Shorts now also removes Shorts that show up as single videos in a feed, not just the Shorts shelves
- Added dead-zone near top of player for swipe controls, allows viewing of status bar
- Added in-app updater
- Fixed watch history sync to YouTube, and resume from YouTube's position
- New settings to hide videos watched past 80% and Mixes from Home and related videos. On by default.
- Downloads show a progress notification and keep the video description
- Offline page with Refresh and Downloads when the feed can't load
- Cast: phone shows the TV queue instead of a remote pad
- Download notification shows speed and has Pause and Cancel
- Fixed subscribed channels showing Subscribe
- Tablets, desktops and unfolded foldables get a grid layout, and a player page with comments under the video and recommendations beside it (WIP, lightly tested)
- Closing picture-in-picture pauses the video
- Side dead zones for swipe to seek, so the back gesture and navigation bar don't seek
- Watch later: sort and filter by duration, remove watched videos (Super-Matter)
- Fixed playlists missing their first page of videos (Super-Matter)

## 1.0.0

- First official release
- Home and Subscriptions show a bar with a Refresh button once the feed is 30 minutes old
- New setting to hide Shorts shelves from Home, Subscriptions, search and related videos. On by default.
- Will need re-installed if running early versions, as new keys and package name are used

## 1.0-RC1

- First release candidate
