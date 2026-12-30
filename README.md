# Drinko Music

A Discord music bot written in Java


## Supported Sources

- [YouTube](https://www.youtube.com/)
- [SoundCloud](https://soundcloud.com/)
- [Bandcamp](https://bandcamp.com/)
- [Vimeo](https://vimeo.com/)
- [Twitch](https://www.twitch.tv/)
- [GetYarn](https://getyarn.io/)



## Commands

- `/play` `link-or-query`
    - Will play an audio track if `link-or-query` is a link from one of the [supported sources](#supported-sources).
    - Search text returns up to five YouTube results. Local files and generic HTTP sources are disabled.
- `/dj` `context (optional)`
    - Uses AI to curate 5 unique songs to be enqueued. Searches YouTube for the songs and picks the first result.
    - Context can be provided to influence and guide the AI to pick songs of a particular theme/genre/artist etc.
    - Results are not guaranteed to be related to the provided context relies heavily on YouTube search to return relevant results.
- `/list` `page (optional)`
  - If no page is provided the currently playing audio track and all audio tracks in the queue for the first page will be displayed. If the page is provided the audio tracks in the queue for that page will be displayed.
- `/next` `number (optional)`
  - If no number is provided, the current audio track will be skipped and the next audio track in the queue will play. If a number is provided `number` of audio tracks will be skipped in the queue. Use `/list` to help you determine what the value of `number` should be if you are trying to skip to a specific audio track.
- `/remove` `index`
  - Removes the track at the specified index in the queue. An index of `0` will remove the currently playing track. Removing a track from a shuffled queue will also remove it from the unshuffled queue. Use `/list` to help you determine what the value of `index` should be if you are trying to remove to a specific audio track.
- `/repeat` `type`
  - `type: All`
    - Repeats all audio tracks in the queue sequentially, indefinitely.
  - `type: One`
    - Repeats a single audio track indefinitely.
  - `type: None`
    - Disables all repeat functionality.
- `/shuffle` `enable`
  - `enable: true`
    - Enables shuffle mode. The queue will be randomly shuffled and will repeat sequentially indefinitely, ignoring the repeat type if it is `None`.
        - If the repeat type is `One` the repeat mode will be respected and the same audio track will repeat indefinitely.
  - `enable: false`
    - Disables shuffle mode. The queue will return to the order it was in when `/shuffle` was first invoked. The queue will start from the position of the currently playing audio track in the original queue.
- `/clear`
  - Stops the currently playing audio track if one is playing and removes all audio tracks from the queue.
- `/pause`
  - Pauses the currently playing audio track if one is playing.
- `/resume`
  - Resumes the currently playing audio track if one was playing.

## Setup

Build from the project directory with Java 21 and Maven.

```sh
mvn clean package
```

### Running the application

Install your bot in the server with the bot and applications.commands scopes. Give it View Channel, Connect, Speak, Send Messages and Embed Links. Add Reactions is needed for the queue indicators. The bot uses Discord4J's default non-privileged intents.

Keep credentials outside the repository. After setting the environment variables below, run `java -jar target/drinko-music-0.2.3-SNAPSHOT.jar`. Join voice and use `/play`. Only members in the same voice channel can control playback.

- `DISCORD_GUILD_ID` limits command registration and interactions to one server. Omitting it registers commands globally.
- `DISCORD_VOICE_CHANNEL_ID` optionally joins a voice channel on startup. Set the matching guild ID as well. Drinko leaves after ten seconds without human listeners.
- `SPRING_PROFILES_ACTIVE=dj` enables the optional AI command. Set `GOOGLE_GENAI_API_KEY` as well. This sends the user's theme to Google.
- `DISCORD_TOKEN` (required, your discord bot token)
- `PO_TOKEN` (optional, YouTube Proof of Origin Token. See: [What the hell is a Proof of Origin Token](#what-the-hell-is-a-proof-of-origin-token))
- `VISITOR_DATA` (optional, YouTube Visitor data. See: [What the hell is a Proof of Origin Token](#what-the-hell-is-a-proof-of-origin-token)
- `REMOTE_CIPHER_URL` (optional, remote cipher server defaults to https://cipher.kikkia.dev/ if not overridden . See: [Using a remote cipher server](#using-a-remote-cipher-server) and [youtube source documentation](https://github.com/lavalink-devs/youtube-source?tab=readme-ov-file#using-a-remote-cipher-server)
- `REMOTE_CIPHER_PASSWORD` (optional, remote cipher password for self hosted servers. See: [Using a remote cipher server](#using-a-remote-cipher-server) and [youtube source documentation](https://github.com/lavalink-devs/youtube-source?tab=readme-ov-file#using-a-remote-cipher-server)
- `REMOTE_CIPHER_AGENT_NAME` (optional, agent name for cipher server. See: [Using a remote cipher server](#using-a-remote-cipher-server) and [youtube source documentation](https://github.com/lavalink-devs/youtube-source?tab=readme-ov-file#using-a-remote-cipher-server)


## Using a remote cipher server
It becomes harder and harder to keep up with YouTube's cipher changes, as they become more frequent and complex. To help with this, you can use a remote cipher server to handle signature deciphering for you. You can use [yt-cipher](https://github.com/kikkia/yt-cipher), which is a simple Deno server that exposes a REST API for deciphering signatures. Check out the repository for more information on how to set it up.

## What the hell is a Proof of Origin Token?
A poToken, also known as a "Proof of Origin Token" is a way to identify what requests originate from. In YouTube's case, this is sent as a JavaScript challenge that browsers must evaluate, and send back the resolved string. Typically, this challenge would remain unsolved for bots as more often than not, they don't simulate an entire browser environment, instead only evaluating the minimum amount of JS required to do its job. Therefore, it's a reasonable assumption that if the challenge is not fulfilled, the request origin is a bot.

To obtain a poToken, you can use https://github.com/iv-org/youtube-trusted-session-generator, by running the Python script or the docker image. Both methods will print a poToken after a successful run, which you can supply as environment variables to try and work around having automated requests blocked.

> [!NOTE]
> A `poToken` is not a silver bullet, and currently it only applies to requests made via the `WEB` client.
>
> At the time of writing, the most effective method for working around automated request blocking is to use IPv6 rotation. Which is not supported (yet...)

## Launching the application
Launch the server using:

```java -jar drinko-music-VERSION_NUMBER_HERE-SNAPSHOT.jar```

## Using Spring Args (RECOMMENDED LOCAL ONLY)
```
java -jar -Ddiscord.api.token=DISCORD_TOKEN \
    drinko-music-VERSION_NUMBER_HERE-SNAPSHOT.jar
```
