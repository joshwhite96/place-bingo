# pLace Bingo

Clan bingo tracking for the pLace bingo events. Bingo drops are detected automatically,
logged to the event's Google Sheet, and posted with a screenshot to your team's Discord channel.

## Features
- **Automatic drop tracking**: qualifying drops are logged the moment you get them; no screenshots or forms to fill in.
- **Team board**: see your team's bingo board in the sidebar. Click a tile to see every qualifying drop, its points, what your team holds, and what would still improve it.
- **Upgrades**: a better drop on a tile replaces a lower one automatically.
- **Bounties**: see the current bounty, its bonus, and time left. The first team to get the item claims it.
- **Personal score**: see how many points you've contributed to your team.
- **Standings**: your team's rank, with the full standings one click away.

## Setup
1. Install **pLace Bingo** from the Plugin Hub.
2. Open its settings and enter the **Bingo sheet URL** and **Event key** from your event admins.
3. Keep RuneLite's built-in **Loot Tracker** plugin enabled; pLace Bingo uses it to see your drops.

Your in-game name must be on your event's team roster for drops to count.

## Settings
| Setting | Description |
|---|---|
| Bingo sheet URL | The event's web app link (from your admins) |
| Event key | The event's key (from your admins) |
| Post screenshots to Discord | Attach a screenshot to your drop's proof post |
| Chat messages | Show a chat message when a drop counts |

## Data and privacy
When a bingo drop happens, this plugin sends your **RSN, the item name, and where it dropped** to the
Google Sheet URL you enter, and posts a **screenshot of your game client** to the event's Discord channel.
Nothing is sent until you enter a sheet URL and event key, and only bingo-eligible drops are sent.
