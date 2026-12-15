package io.github.jason3x.zyperflasher

/** Settings read by the EtchDroid write service (same process as the app's screens). */
object ZyperOptions {
    /** true: read the card back after writing and compare it to the image (default). */
    @Volatile
    var verifyAfterWrite: Boolean = true
}
