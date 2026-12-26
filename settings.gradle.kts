pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        maven { url = uri("https://repo.huaweicloud.com/repository/maven") }
        maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-public") }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://repo.huaweicloud.com/repository/maven") }
        maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-public") }
    }
}
rootProject.name = "Lapis"
include(":app")
include(":core:model")
include(":core:data")
include(":core:designsystem")
include(":core:engine")
include(":core:vpn")
include(":feature:main")
include(":feature:session")
