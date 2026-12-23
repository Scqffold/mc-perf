# MC Perf

Client-side performance profiling and optimization for Minecraft.

A Fabric mod for Minecraft 26.3, client only.

## Requirements

- Java 25 (JDK)
- Minecraft 26.3 with Fabric Loader 0.20.1 or newer
- Fabric API and Fabric Language Kotlin

## Build and run

```sh
./gradlew build       # builds build/libs/mcperf-<version>.jar
./gradlew runClient   # starts a development client with the mod loaded
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

## Usage

MC Perf records frame times while you play and logs any frame that takes much longer than usual.

- `/mcperf` shows recent frame times and the latest spikes, including garbage collection pauses.
- `/mcperf reset` clears the recording.
- `/mcperf recorder <true|false>` turns the frame-time recorder on or off. It is on by default. While it is off, no spikes or buffer cleanups are logged.
- `/mcperf smooth-cleanup <true|false>` turns the smoother buffer cleanup on or off. It is on by default.
- `/mcperf large-buffer-map <true|false>` turns the larger buffer map on or off after a restart. It is off by default.

Each spike is split into the parts of the frame that took the time, such as `game tick`, `chunks` or `render`. `chunks` needs Sodium; without it, chunk work counts towards the other parts. With Sodium, `chunks` is followed by the steps inside it, such as `chunks 46.5 [buffer move 40.0, upload 4.0]`. A garbage collection pause is included in whichever part it interrupted.

Recording stops while the game is paused, minimized or throttled for inactivity.

Sodium cleans up its old chunk buffers after a garbage collection, and a full collection can leave so many that the game freezes for a moment. MC Perf spreads that cleanup over several frames. The log says how many buffers each large cleanup covered, and the longest time it took in one frame.

With ZGC, hundreds of thousands of buffers can pile up. Sodium's map of them then shrinks during the cleanup, which can take around 10 ms in one frame. The larger buffer map prevents that and takes about 8 MB of memory. It makes little difference with Java's default garbage collector, where few buffers pile up.

## License

MIT. See [LICENSE](LICENSE).
