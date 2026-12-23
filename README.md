# card-studio-riftbound-plugin

A [cardSTUDIO](https://github.com/isycat/card-studio) plugin with an editor for Riftbound style cards. It opens and saves
`.rbcard` files, exports images and layered files, and sends cards to cardSTUDIO's sheet.

This is an unofficial fan project. Riftbound and League of Legends are trademarks of Riot Games, Inc. It isn't made, endorsed or supported by them.

## What isn't here

This repository is code only. The fonts, symbols and card designs the editor draws with aren't in it, and aren't
offered for download. They're in one bundle that `model/src/commonMain/resources/riftbound/basics.txt` names by its SHA-256;
cardSTUDIO's kit looks for it in `~/.cardstudio/basics` (or the folder `CARDSTUDIO_BASICS` names). Without it the code
builds, but the editor's tab only says that the designs are missing, and the tests that draw cards fail.

`gradlew packBasics` makes a bundle from your own files in `basics/`, under the paths the code reads them by.

## Modules

- `model`: the card, its file format and the importers. No Compose.
- `render`: draws a card at any size, for the preview and the exports.
- `plugin`: the editor.

## Building

Check out cardSTUDIO, with its submodules, beside this repository (`../card-studio`, or `-PcardStudioDir=`). JDK 21.

```
gradlew :plugin:jar   builds plugin/build/libs/riftbound.csplugin
gradlew check         tests and lint
```

GitHub Actions builds, tests and lints each push to dev or main and each pull request (`.github/workflows/build.yml`).
The tests run where the secret `CARDSTUDIO_PACKS_URL` is set, so not for a pull request from a fork.

## Licence

AGPL-3.0: see [LICENSE](LICENSE). It covers the code here, not the fonts, symbols or designs.
