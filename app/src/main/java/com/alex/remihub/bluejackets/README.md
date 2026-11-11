# Blue Jackets Android tracker

The feature calls only the authenticated RemiHub `/blue-jackets` API through the
shared Retrofit client. Schedule and statistics are reloaded from the backend;
there is no local statistics store or direct NHL client. The backend returns
completed games in `games_attended` and pending attended games separately. The
dashboard adds those two counts for total attendance, while record and win
percentage use completed games only. Season breakdowns use
`GET /blue-jackets/stats?season=YYYYyyyy` for each season.

## Backend follow-ups

- Game details expose `OTL` but do not distinguish overtime from shootout. The
  Android screen presents the combined designation.
- Individual scoring events are not exposed by the game statistics response.
- Opponent records use `by_opponent`, `by_opponent_regular_season`, or
  `by_opponent_playoffs` according to the competition selector. Opponent game
  lists use Attended schedule rows for each season, loaded on first drill-down.
  Individual game statistics are requested only when an Attended game is opened.

The client cannot validate the deployed backend in its network-denied build
sandbox. RemiHub QA must confirm authenticated game, attendance, summary, and
refresh calls against the deployed API before release approval.
