plugins {
    id("org.sonarqube") version "7.6.0.18749"
    id("com.google.protobuf") version "0.10.1" apply false
}

sonar {
    properties {
        property("sonar.projectKey", "SolidariaPlus_SolidariaPlus_b9b849de-300f-4580-aeaf-9e66f9e60234")
        property("sonar.projectName", "SolidariaPlus")
    }
}
