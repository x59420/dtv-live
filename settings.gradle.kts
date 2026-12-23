pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
    }
}
rootProject.name = "DtvGlass"
include(":app")

gradle.buildFinished {
    val f = failure
    if (f != null) {
        var e: Throwable? = f
        while (e != null) {
            println("::error::BUILDFAIL " + (e.message ?: e.javaClass.name).replace("%", "%25").replace("\n", " | ").take(900))
            e = e.cause
        }
    }
}
