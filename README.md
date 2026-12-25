<h1 align="center">XCG-Lounge TV</h1>

<p align="center">
  <strong>An independent Xbox Cloud Gaming client for Android TV</strong><br>
  Browse with your remote, play with a controller and keep friends, chat and achievements one button away.
</p>

<p align="center">
  <a href="https://github.com/LeuAndrade/XCG-LOUNGE-TV/releases/download/v0.6.0/XCG-Lounge-TV-0.6.0.apk"><strong>Download the Android TV APK · v0.6.0</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/LeuAndrade/XCG-LOUNGE-TV/releases">All releases</a>
  &nbsp; · &nbsp; <a href="BUILDING.md">Build from source</a>
</p>

![Home screen with Fortnite in the spotlight, recent games and shortcuts to the catalog and library](docs/screenshots/home.png)

Choose a game from **Jump back in** and start streaming without installing the game on your TV. While you play, press **Back** on the remote to check a message, look up an achievement or see how well the stream is running. You can also choose a server region and fine-tune video quality for your TV.

[Get started](#get-started) · [Games and library](#games-and-library) · [In-game guide](#in-game-guide) · [Friends and profile](#friends-and-profile) · [Streaming settings](#streaming-settings) · [Languages](#languages) · [FAQ](#faq)

## Get started

You’ll need **Android TV 8.0 or newer**, a stable internet connection and a compatible gamepad for gameplay. You can browse as a guest. To stream a game, you’ll need a Microsoft account with Xbox access. Availability depends on the game, your region and your subscription.

1. **Install the APK.** Download the APK from the [latest release](https://github.com/LeuAndrade/XCG-LOUNGE-TV/releases/latest), transfer it to your TV and open it with a file manager. Follow the Android installation prompts.
2. **Connect your account.** Choose **Sign in with QR code**, scan the screen with your phone and confirm the TV’s code on Microsoft’s sign-in page. Choose **Browse games** if you want to explore first.
3. **Start a session.** Select a game and choose **Play now**. The queue screen shows elapsed time and the requested server region. Position and estimated wait appear when Xbox supplies them.

> **Upgrading from 0.5.0?** Version 0.6.0 installs alongside the older app. Sign in again after installation. Local favorites and preferences stay with the previous installation.

## Games and library

**Home** highlights featured titles and recent games. **Catalog** lets you search by name, narrow the list by genre and switch between the original order, A–Z and Z–A. Both Catalog and Library use a vertically scrolling grid with up to 20 games per page.

| Library view | What you’ll find |
| --- | --- |
| **Recently played** | Your Xbox Cloud Gaming history combined with games launched on this TV. |
| **Owned games** | Purchases the app can confirm for your account. Subscription access and trials are tracked separately. |
| **Favorites** | A shortlist saved on this TV. Select **+ Favorites** on a game’s page to add it. |

Open a title to see its publisher, release date, age rating and available editions. Select **About** for the full description, open the gallery for full-screen screenshots or use **Open store** to review a purchase on your phone. Check the final price and edition in the store before buying.

| Game details | Session queue |
| --- | --- |
| ![Fortnite with ownership status, Play now, Favorites and a screenshot gallery](docs/screenshots/game-details.png) | ![Fortnite session preparation with elapsed time and the requested Brazil South region](docs/screenshots/queue.png) |

## In-game guide

The guide opens over the stream. Its first tab shows the current game, Gamerscore earned, achievements unlocked and completion percentage. Select **Achievements** to inspect individual goals. Use **Open keyboard** to enter text in supported games, or select **Xbox button** to send a press of the Xbox button to the remote session.

| What you want to do | Control |
| --- | --- |
| Move through menus and select an item | D-pad, then **OK** or **A** |
| Change pages in Catalog or Library | **LB / RB** or the page controls below the last row |
| Open the guide during a game or while waiting | **Back** on the TV remote |
| Switch between game, friends, chat and profile tabs | **LB / RB** |
| Return to the stream | **Resume** |
| Leave the session | **Quit game** or **Cancel queue** at the bottom of the guide |

The controller’s **B** button goes to the game while the guide is closed. Opening the guide does not guarantee that gameplay pauses. Sending the app to the background ends the stream.

| In-game guide | Streaming controls |
| --- | --- |
| ![Guide over Fortnite with progress, keyboard, statistics and social shortcuts](docs/screenshots/guide.png) | ![Native streaming settings showing Compatible decoding, 1080p, Auto bitrate and 60 FPS](docs/screenshots/streaming.png) |

## Friends and profile

### Find players and manage requests

Open **Friends** below Library in the sidebar. **All** puts unread conversations above your friends list. Each player can show a gamerpic, gamertag, online status, last activity and game, depending on their privacy settings.

Search by gamertag to open a player’s profile. In **Requests**, expand **Received** to accept or decline a request, **Sent** to cancel one, or **Friend suggestions** to discover players. Choose **Recently played with** to look for someone from a recent match. Press **Right** on a player to reach the available actions, then **OK** to confirm.

### Chat and track progress

- **Chat** has its own inbox. Start a one-to-one conversation from **New chat** or a player’s profile. During a game, switch to the Chat tab in the guide to reply.
- **My profile** shows your Gamerscore, recent games and progress by title. Select **Online** or **Appear offline** to change your visibility while staying signed in.
- **Achievements** opens a full-screen view from your profile. Search by name or description, sort by progress, Gamerscore or rarity, and filter by unlock status. Try **In progress** to find your next goal. During a game, the guide shows a compact list for the current title.

| Friends | My profile |
| --- | --- |
| ![Friends panel with All and Requests tabs, an unread conversation and last-seen details](docs/screenshots/friends.png) | ![Profile showing online presence, Gamerscore, recently played games and achievement progress](docs/screenshots/profile.png) |

Select your gamerpic in the upper-right corner for account shortcuts. Under **Settings → Account**, choose a new gamerpic or check gamertag availability. QR links take you to Microsoft or Xbox on your phone to finish code redemption, manage subscriptions or review privacy settings.

## Streaming settings

**Recommended starting point** — Native / Hardware · Compatible · 1080p · 60 FPS · Auto bitrate

Open **Settings → Streaming** to adjust the player. Video changes apply to the next session. Resolution, frame rate and bitrate are requests. The stream you receive depends on Xbox, your plan, your connection and your TV.

| Player or decoder | How it handles video |
| --- | --- |
| **Native / Hardware → Compatible** | Uses WebRTC’s standard H.264 hardware decoder. Start here for a new TV. |
| **Native / Hardware → FastDecoder** | An experimental low-latency path that sends video from Android MediaCodec to the renderer as textures. |
| **Native / Hardware → SurfaceDecoder** | An experimental path that sends MediaCodec output directly to a SurfaceView. |
| **WebView** | Runs an alternative local WebRTC player. WebView manages decoding automatically. |

- **Resolution and frame rate** — Choose 720p, 1080p or 1440p and 30 or 60 FPS. If your TV drops frames at 1080p, try 720p before changing decoders.
- **Bitrate** — Leave it on **Auto** or select a preset from 5 to 50 Mbps. A lower setting reduces the bandwidth the stream requests.
- **Network & servers** — Use **Automatic** for Xbox’s recommended region or choose from the regions available to your account. Xbox may redirect the session.
- **Statistics** — Toggle the overlay from the guide during play. The native player reports video dimensions, FPS, bitrate, network round-trip time (RTT) and lost packets. RTT tells you how long a round trip to the server takes. Video decoding and display delay are separate.

## Languages

The app follows the first supported language in your Android TV preferences and falls back to English. Override it under **Settings → System → Language**. Your choice is saved between sessions.

**13 interface languages** · Arabic, Brazilian Portuguese, English, French, German, Hindi, Italian, Japanese, Korean, Russian, Simplified Chinese, Spanish and Turkish.

The catalog uses the Brazilian store, so some listings and prices remain localized for Brazil. Each game controls its own audio and subtitle options.

## FAQ

<details>
<summary><strong>Why can’t I stream a game I own?</strong></summary>

Ownership and cloud availability are separate. Check whether Xbox offers the title for cloud play in your region and whether your account has access. If the app shows <strong>License unconfirmed</strong>, refresh the library before making a purchase. Some ad-supported titles require the official Xbox client.

</details>

<details>
<summary><strong>What should I try if a session fails to start?</strong></summary>

Choose <strong>Retry at 720p</strong> to try compatible decoding and automatic bitrate for that session. If you previously selected a server that is no longer available, open <strong>Settings → Network &amp; servers → Server</strong> and switch back to <strong>Automatic</strong>.

</details>

<details>
<summary><strong>Why does the network test look good when the game still lags?</strong></summary>

The network test measures an HTTP download. It does not measure the route to each game server. Check <strong>Statistics</strong> during the affected session to see whether RTT or packet loss rises when the game stutters.

</details>

<details>
<summary><strong>Does chat support voice parties?</strong></summary>

This version supports one-to-one text messages. You can view some group conversations, but sending group messages and creating voice parties are unavailable.

</details>

---

[Build and test the app](BUILDING.md) · [Report an issue](https://github.com/LeuAndrade/XCG-LOUNGE-TV/issues) · [Third-party notices](assets/NOTICE.txt) · [AGPL v3](LICENSE)

XCG-Lounge TV is an independent project based in part on [XStreaming](https://github.com/Geocld/XStreaming). Microsoft and Xbox do not sponsor or endorse it.
