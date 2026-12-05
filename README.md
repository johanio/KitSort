# KitSort

A client-side Fabric mod for Minecraft 1.21.11, 26.2 and 26.3: save your favourite inventory layouts and KitSort puts every item of a new kit on the slot you chose.

See [upload/DESCRIPTION.md](upload/DESCRIPTION.md) for all features, controls and commands.

![Layouts menu](upload/screenshot-3-menu.png)

## Minecraft versions

Each Minecraft version has its own branch: `main` = 1.21.11, `mc/26.2`, `mc/26.3`.

## Building

```
./gradlew build
```

The mod jar is in `build/libs/`. `./gradlew runClientGameTest` starts a real client on a test server and checks the sorting.

## License

MIT, see [LICENSE](LICENSE).
