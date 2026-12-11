plugins {
    id("java")
    id("com.gradleup.shadow") version "9.2.2"
}

group = "br.com.laboon.battleroyale"
version = "1.0.0"

/*
 * Versões (podem ser sobrescritas em gradle.properties ou com -P):
 *   paperApiVersion   - API do Paper
 *   laboonVersion     - versão publicada de laboon-core / laboon-bukkit
 *   laboonGameVersion - versão publicada de laboon-game
 */

val paperApiVersion: String by project
val laboonVersion: String by project
val laboonGameVersion: String by project

repositories {
    // Dependências publicadas localmente pelo projeto Laboon (./gradlew publishToMavenLocal no Laboon).
    mavenLocal()
    mavenCentral()

    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

/*
 * O laboon-bukkit publicado é o JAR do shadow: além das classes do Laboon ele embute o laboon-core e bibliotecas
 * (Adventure 4.17, Jedis...). Essas cópias ficariam à frente do Adventure da Paper no classpath e quebram a
 * compilação/os testes (NoSuchMethodError no GsonComponentSerializer). Por isso usamos dele só br/com/laboon/bukkit;
 * o laboon-core continua vindo da própria dependência declarada abaixo.
 */
val laboonBukkitJar: Configuration by configurations.creating { isTransitive = false }

val laboonBukkitApi = tasks.register<Jar>("laboonBukkitApi") {
    description = "Classes do laboon-bukkit sem as bibliotecas embutidas pelo shadow."
    destinationDirectory.set(layout.buildDirectory.dir("laboon"))
    archiveFileName.set("laboon-bukkit-api.jar")
    from({ laboonBukkitJar.map { zipTree(it) } }) { include("br/com/laboon/bukkit/**") }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")

    laboonBukkitJar("br.com.laboon:laboon-bukkit:$laboonVersion@jar")
    compileOnly(files(laboonBukkitApi))
    compileOnly("br.com.laboon:laboon-core:$laboonVersion")
    implementation("br.com.laboon:laboon-game:$laboonGameVersion")
    // Só para compilar a ponte de salas com o Redis (room.redis do laboon-game); em execução vem do plugin Laboon
    compileOnly("redis.clients:jedis:7.2.0")

    testImplementation(files(laboonBukkitApi))
    testImplementation("br.com.laboon:laboon-core:$laboonVersion")

    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("br.com.laboon:laboon-game:$laboonGameVersion")

    // Testes do CTF (unitários + servidor simulado)
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v1.21:4.116.3")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf("version" to project.version.toString(), "laboonGameVersion" to laboonGameVersion,
            "paperVersion" to paperApiVersion)
        inputs.properties(props)
        filesMatching(listOf("plugin.yml", "br-build.properties")) { expand(props) }
    }

    jar {
        enabled = false
    }

    test {
        useJUnitPlatform()
        jvmArgs("-XX:+EnableDynamicAgentLoading")
        // a capacidade das salas segue a memória (rooms.capacity): com o heap padrão nenhuma sala caberia
        maxHeapSize = "2g"
    }

    shadowJar {
        archiveBaseName.set("BattleRoyale")
        archiveClassifier.set("")
        // cópia própria do Laboon-Game, isolada das cópias de outros minigames
        relocate("br.com.laboon.game", "br.com.laboon.battleroyale.libs.laboongame")
        dependencies {
            include(dependency("br.com.laboon:laboon-game"))
        }
    }

    build {
        dependsOn(shadowJar)
    }
}
