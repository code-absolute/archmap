package archmap.cli

import com.github.ajalt.clikt.core.main
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    ArchmapCommand().main(args)
    // KT-73127: IntelliJ/Analysis API non-daemon threads can keep the JVM alive.
    exitProcess(0)
}
