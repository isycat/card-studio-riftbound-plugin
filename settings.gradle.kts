// cardSTUDIO is its own repository, checked out beside this one (../card-studio),
// not a submodule; `-PcardStudioDir=<path>` points elsewhere. Its build-logic is the build the card plugins share, and
// its settings plugin does the rest: the repositories, and cardSTUDIO as an included build, so the plugin compiles
// against the plugin API, the kit and compose-lib of the app it will be loaded into, with no publishing step.
pluginManagement {
    includeBuild(providers.gradleProperty("cardStudioDir").getOrElse("../card-studio") + "/build-logic")
}

plugins {
    id("com.isycat.cardstudio.card-plugin-settings")
}

rootProject.name = "card-studio-riftbound-plugin"

// The card model and its files (no Compose), the card renderer, and the plugin itself (the editor microapp).
include(":model")
include(":render")
include(":plugin")
