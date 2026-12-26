// The plugin: Riftbound's card editor and card files (RiftboundModule), for a program built on the editor module host. The
// card plugins' shared build sets up the rest: the kit, the platforms and the tests.
plugins {
    id("com.isycat.cardstudio.card-plugin-multiplatform")
}

group = "com.isycat.cardstudio.riftbound"

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":model"))
            implementation(project(":render"))
        }
    }
}
