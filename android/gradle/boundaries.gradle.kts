import org.gradle.api.artifacts.ProjectDependency

// Keep this check independent of the Android SDK and of dependency resolution.
val checkBoundaries = tasks.register("checkBoundaries") {
    group = "verification"
    description = "Reject illegal project dependencies, cycles and imports between modules."
}

allprojects {
    tasks.matching { it.name == "check" }.configureEach { dependsOn(checkBoundaries) }
}

gradle.projectsEvaluated {
    val modules = rootProject.subprojects.filter { it.buildFile.isFile }
    val graph = modules.associate { module ->
        module.path to module.configurations.flatMap { config ->
            // AGP adds the tested component to its own test classpaths.
            val testClasspath = config.name.contains("Test") && config.name.endsWith("Classpath")
            config.dependencies.withType<ProjectDependency>().map { it.path }
                .filterNot { it == module.path && testClasspath }
        }.toSet()
    }
    val sources = modules.associate { module ->
        module.path to module.fileTree("src") { include("**/*.kt", "**/*.java") }
    }

    checkBoundaries.configure {
        doLast {
            fun allowed(from: String, to: String) = when {
                from == ":app" -> to.startsWith(":feature:") ||
                    to.startsWith(":data:") || to.startsWith(":core:")
                from.startsWith(":feature:") -> to.startsWith(":core:")
                from.startsWith(":data:") -> to in setOf(":core:model", ":core:contracts")
                from == ":core:contracts" -> to == ":core:model"
                else -> false
            }
            val problems = sortedSetOf<String>()
            val visited = mutableSetOf<String>()
            val path = linkedSetOf<String>()
            fun visit(module: String) {
                if (module in path) {
                    problems += "Cycle: " + (path.toList() + module).joinToString(" -> ")
                    return
                }
                if (!visited.add(module)) return
                path += module
                for (target in graph[module].orEmpty()) {
                    if (!allowed(module, target)) problems += "Forbidden dependency: $module -> $target"
                    visit(target)
                }
                path -= module
            }
            graph.keys.forEach(::visit)

            val imports = Regex("""(?m)^\s*import\s+io\.github\.curiosity\.(app|(?:core|feature|data)\.\w+)""")
            for ((owner, files) in sources) {
                for (file in files) {
                    for (match in imports.findAll(file.readText())) {
                        val target = ":" + match.groupValues[1].replace('.', ':')
                        if (target != owner && !allowed(owner, target)) {
                            problems += "Forbidden import: $owner -> $target ($file)"
                        }
                    }
                }
            }
            check(problems.isEmpty()) { problems.joinToString("\n") }
        }
    }
}
