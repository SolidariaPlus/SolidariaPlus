// Sample service that tests the convention plugin every microservice applies.
plugins {
    id("solidaria.spring-boot-service")
}

// The plugin looks for the rules under the build root; here they are two levels up.
checkstyle {
    configDirectory = layout.projectDirectory.dir("../../config/checkstyle")
}
