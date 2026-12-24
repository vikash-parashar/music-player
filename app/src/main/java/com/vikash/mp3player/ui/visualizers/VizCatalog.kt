package com.vikash.mp3player.ui.visualizers

import androidx.annotation.StringRes
import com.vikash.mp3player.R

/**
 * The 30 visualisers in the order he approved (24 Dec 2026). [id] is saved in prefs, so never
 * rename one. Only Neon Sun is free; every other one needs Pro (free users get a 30 s try).
 */
class VizEntry(val id: String, @StringRes val name: Int, val free: Boolean, val make: () -> Viz)

object VizCatalog {
    const val DEFAULT_FREE = "neon_sun"

    val all: List<VizEntry> = listOf(
        VizEntry("eclipse", R.string.viz_eclipse, false) { Eclipse() },
        VizEntry("comet", R.string.viz_comet, false) { Comet() },
        VizEntry("liquid_blob", R.string.viz_liquid_blob, false) { LiquidBlob() },
        VizEntry("oscilloscope", R.string.viz_oscilloscope, false) { Oscilloscope() },
        VizEntry("fountain", R.string.viz_fountain, false) { Fountain() },
        VizEntry("star_warp", R.string.viz_star_warp, false) { StarWarp() },
        VizEntry("tunnel", R.string.viz_tunnel, false) { Tunnel() },
        VizEntry("hyperspace", R.string.viz_hyperspace, false) { Hyperspace() },
        VizEntry("spectro", R.string.viz_spectro, false) { SpectroWaterfall() },
        VizEntry(DEFAULT_FREE, R.string.viz_neon_sun, true) { NeonSun() },
        VizEntry("mandala", R.string.viz_mandala, false) { Mandala() },
        VizEntry("galaxy", R.string.viz_galaxy, false) { Galaxy() },
        VizEntry("lava_lamp", R.string.viz_lava_lamp, false) { LavaLamp() },
        VizEntry("ripples", R.string.viz_ripples, false) { Ripples() },
        VizEntry("hifi_led", R.string.viz_hifi_led, false) { HiFiLed() },
        VizEntry("northern_lights", R.string.viz_northern_lights, false) { NorthernLights() },
        VizEntry("polar_bloom", R.string.viz_polar_bloom, false) { PolarBloom() },
        VizEntry("fireflies", R.string.viz_fireflies, false) { Fireflies() },
        VizEntry("silk_waves", R.string.viz_silk_waves, false) { SilkWaves() },
        VizEntry("planet_orbit", R.string.viz_planet_orbit, false) { PlanetOrbit() },
        VizEntry("constellation", R.string.viz_constellation, false) { Constellation() },
        VizEntry("plasma", R.string.viz_plasma, false) { Plasma() },
        VizEntry("sonar", R.string.viz_sonar, false) { Sonar() },
        VizEntry("rain", R.string.viz_rain, false) { Rain() },
        VizEntry("sound_city", R.string.viz_sound_city, false) { SoundCity() },
        VizEntry("nebula", R.string.viz_nebula, false) { Nebula() },
        VizEntry("meteor_shower", R.string.viz_meteor_shower, false) { MeteorShower() },
        VizEntry("wormhole", R.string.viz_wormhole, false) { Wormhole() },
        VizEntry("bubbles", R.string.viz_bubbles, false) { Bubbles() },
        VizEntry("pulsar", R.string.viz_pulsar, false) { Pulsar() },
    )

    fun byId(id: String?): VizEntry = all.firstOrNull { it.id == id } ?: all.first { it.id == DEFAULT_FREE }
}
