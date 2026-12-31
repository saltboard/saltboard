// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.legal

import io.github.saltboard.data.fit.GarminProducts

/**
 * Licence texts and links of the third-party components Saltboard ships or shows. One entry per
 * text: a licence whose text carries a component's copyright line (BSD, MIT, the bundled font's
 * OFL) has its own entry with the text in `assets/licenses/`, so the screen can open it offline.
 * Entries without an asset open [url] in the browser (components only used at run time, or licences
 * without a copyright line).
 */
enum class OssLicense(val title: String, val asset: String?, val url: String) {
    Apache2(
        "Apache License 2.0",
        "licenses/apache-2.0.txt",
        "https://www.apache.org/licenses/LICENSE-2.0",
    ),
    Bsd2(
        "BSD 2-Clause License",
        "licenses/maplibre-native.txt",
        "https://github.com/maplibre/maplibre-native/blob/main/platform/android/LICENSE.md",
    ),
    Bsd2Gestures(
        "BSD 2-Clause License",
        "licenses/maplibre-gestures_BSD-2.txt",
        "https://github.com/maplibre/maplibre-gestures-android/blob/main/LICENSE.md",
    ),
    MitMapLibreJava(
        "MIT License",
        "licenses/maplibre-java_MIT.txt",
        "https://github.com/maplibre/maplibre-java/blob/main/LICENSE",
    ),
    Bsd3Protobuf(
        "BSD 3-Clause License",
        "licenses/protobuf_BSD-3.txt",
        "https://github.com/protocolbuffers/protobuf/blob/main/LICENSE",
    ),

    /** The MPL 2.0 of the unmodified Public Suffix List bundled by OkHttp. */
    Mpl2(
        "Mozilla Public License 2.0",
        null,
        "https://www.mozilla.org/en-US/MPL/2.0/",
    ),
    Ofl11(
        "SIL Open Font License 1.1",
        "licenses/roboto_flex_OFL.txt",
        "https://openfontlicense.org",
    ),

    /**
     * The OFL of a font that is not bundled (the map labels' glyphs, loaded with the map style).
     */
    Ofl11Web("SIL Open Font License 1.1", null, "https://openfontlicense.org"),
    Odbl(
        "Open Database License (ODbL) 1.0",
        null,
        "https://opendatacommons.org/licenses/odbl/1-0/",
    ),
    CcBy4(
        "Creative Commons Attribution 4.0",
        null,
        "https://creativecommons.org/licenses/by/4.0/",
    ),
    MitOpenFreeMap(
        "MIT License",
        null,
        "https://github.com/hyperknot/openfreemap-styles/blob/main/LICENSE.md",
    ),
    Cc0(
        "CC0 1.0 (public domain)",
        null,
        "https://creativecommons.org/publicdomain/zero/1.0/",
    ),
    PublicDomain(
        "Public domain",
        null,
        "https://www.naturalearthdata.com/about/terms-of-use/",
    ),

    /**
     * Garmin's FIT SDK licence, the "Flexible and Interoperable Data Transfer (FIT) Protocol
     * License Agreement": not an open-source licence (see NOTICE).
     */
    FitProtocol(
        "FIT Protocol License Agreement",
        null,
        "https://github.com/garmin/fit-java-sdk/blob/main/LICENSE.txt",
    ),
}

/** One listed component; [name] and [license] must match its `* name — licence` line in NOTICE. */
data class OssComponent(
    val name: String,
    val description: String,
    val license: OssLicense,
    val url: String,
)

/**
 * Everything the app ships or shows, in the order of the screen and of NOTICE. A static list (no
 * Gradle licence plugin), checked against NOTICE by `OpenSourceNoticesTest`; the inventory itself
 * comes from the licence-audit skill (`.claude/skills/licence-audit/SKILL.md`) and CI's resolved
 * release runtime classpath.
 */
object OpenSourceNotices {
    /** Libraries and the font compiled into the APK (resolved release runtime classpath). */
    val libraries: List<OssComponent> = listOf(
        OssComponent(
            "Jetpack Compose and Material 3",
            "UI toolkit, Material 3 Expressive components and Material icons, by Google",
            OssLicense.Apache2,
            "https://developer.android.com/jetpack/compose",
        ),
        OssComponent(
            "AndroidX",
            "Core, Activity, Lifecycle, Navigation, DataStore, Browser, WorkManager and their " +
                "dependencies (Room, SQLite, Startup, Window and others), by Google",
            OssLicense.Apache2,
            "https://developer.android.com/jetpack/androidx",
        ),
        OssComponent(
            "Kotlin, kotlinx.coroutines, kotlinx.serialization and atomicfu",
            "Language runtime and libraries, by JetBrains",
            OssLicense.Apache2,
            "https://kotlinlang.org",
        ),
        OssComponent(
            "OkHttp, Okio and Retrofit",
            "HTTP client, by Square",
            OssLicense.Apache2,
            "https://square.github.io/okhttp/",
        ),
        OssComponent(
            "Public Suffix List",
            "List of public domain suffixes bundled by OkHttp, by Mozilla and the PSL contributors",
            OssLicense.Mpl2,
            "https://publicsuffix.org",
        ),
        OssComponent(
            "Gson, Guava ListenableFuture, JSpecify and JetBrains Annotations",
            "Small libraries used by MapLibre and AndroidX, by Google, the JSpecify authors " +
                "and JetBrains",
            OssLicense.Apache2,
            "https://github.com/google/gson",
        ),
        OssComponent(
            "Timber",
            "Logging facade used by MapLibre, by Jake Wharton",
            OssLicense.Apache2,
            "https://github.com/JakeWharton/timber",
        ),
        OssComponent(
            "Protocol Buffers (lite runtime)",
            "Serialization library inside AndroidX DataStore Preferences, by Google",
            OssLicense.Bsd3Protobuf,
            "https://protobuf.dev",
        ),
        OssComponent(
            "MapLibre Native for Android",
            "Map rendering, by the MapLibre contributors, MapTiler and Mapbox",
            OssLicense.Bsd2,
            "https://maplibre.org",
        ),
        OssComponent(
            "MapLibre Java (GeoJSON and Turf)",
            "Geometry types used by the map, by the MapLibre contributors and Mapbox",
            OssLicense.MitMapLibreJava,
            "https://github.com/maplibre/maplibre-java",
        ),
        OssComponent(
            "MapLibre Gestures for Android",
            "Map touch gestures, by the MapLibre contributors and Mapbox",
            OssLicense.Bsd2Gestures,
            "https://github.com/maplibre/maplibre-gestures-android",
        ),
        OssComponent(
            "Roboto Flex",
            "Variable font, by the Roboto Flex Project Authors",
            OssLicense.Ofl11,
            "https://github.com/googlefonts/roboto-flex",
        ),
    )

    /** Map data, tiles and style resources loaded at run time from OpenFreeMap. */
    val mapData: List<OssComponent> = listOf(
        OssComponent(
            "OpenStreetMap",
            "Map data © OpenStreetMap contributors",
            OssLicense.Odbl,
            "https://www.openstreetmap.org/copyright",
        ),
        OssComponent(
            "OpenMapTiles",
            "Vector tile schema © OpenMapTiles",
            OssLicense.CcBy4,
            "https://openmaptiles.org",
        ),
        OssComponent(
            "OpenFreeMap",
            "Free map tiles and the Liberty and Dark map styles",
            OssLicense.MitOpenFreeMap,
            "https://openfreemap.org",
        ),
        OssComponent(
            "OSM Liberty, OSM Bright and Dark Matter map styles",
            "Map style designs the OpenFreeMap styles are based on, by Maputnik, OpenMapTiles " +
                "and CARTO",
            OssLicense.CcBy4,
            "https://github.com/maputnik/osm-liberty",
        ),
        OssComponent(
            "Noto Sans",
            "Font of the map labels, loaded with the map style",
            OssLicense.Ofl11Web,
            "https://fonts.google.com/noto/specimen/Noto+Sans",
        ),
        OssComponent(
            "Maki icons",
            "Map point-of-interest icons, by Mapbox, and a public-domain arrow",
            OssLicense.Cc0,
            "https://github.com/mapbox/maki",
        ),
    )

    /**
     * Garmin model names made at build time from the FIT SDK, only in builds with
     * `-PfitProductNames=true` ([GarminProducts.included]); NOTICE lists it with that condition.
     * Not covered by the Apache License; the model names are Garmin trademarks.
     */
    val fitSdkProductNames = OssComponent(
        "Garmin FIT SDK product names",
        "Garmin model names by FIT product id for the \"Data from Garmin …\" line, read from " +
            "the Garmin FIT SDK at build time; not covered by the Apache License. The model " +
            "names are trademarks of Garmin Ltd. or its subsidiaries",
        OssLicense.FitProtocol,
        "https://developer.garmin.com/fit/",
    )

    /** Data tables generated from third-party sources and compiled into the app. */
    val dataTables: List<OssComponent> = listOf(
        OssComponent(
            "Natural Earth",
            "Land, lake and desert outlines, built into the offline table that matches " +
                "the sport scenes to where an activity was (no network)",
            OssLicense.PublicDomain,
            "https://www.naturalearthdata.com",
        ),
    ) + listOfNotNull(fitSdkProductNames.takeIf { GarminProducts.included })

    /** Every listed component, in screen and NOTICE order. */
    val all: List<OssComponent> get() = libraries + mapData + dataTables
}
