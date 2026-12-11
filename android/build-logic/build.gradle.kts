// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

plugins {
    `kotlin-dsl`
}

gradlePlugin {
    plugins {
        register("garminProductCodes") {
            id = "saltboard.garmin-product-codes"
            implementationClass = "io.github.saltboard.buildlogic.GarminProductCodesPlugin"
        }
    }
}
