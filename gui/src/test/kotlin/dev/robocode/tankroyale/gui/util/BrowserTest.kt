package dev.robocode.tankroyale.gui.util

import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class BrowserTest : FunSpec({
    tags(Tag("Unit"))

    val address = "http://127.0.0.1:1234/?language=da#key"
    val isWindows = File.separatorChar == '\\'
    val folder = Files.createTempDirectory("browser").toFile()
    val opened = File(folder, "opened")
    val given = LinkedBlockingQueue<String>()

    /** A command that notes the address it is given, and ends with a code. */
    fun command(code: Int) =
        if (isWindows) File(folder, "open$code.cmd").apply { writeText("@echo %*>\"$opened\"\r\n@exit /b $code\r\n") }.path
        else File(folder, "open$code").apply {
            writeText("#!/bin/sh\necho \"\$1\" > '$opened'\nexit $code\n")
            setExecutable(true)
        }.path

    beforeTest {
        opened.delete()
        given.clear()
    }
    afterSpec { folder.deleteRecursively() }

    test("Java opens the address when it can") {
        val byJava = mutableListOf<URI>()
        Browser.browse(address, { byJava += it }, command(0), given::add)
        byJava shouldContainExactly listOf(URI(address))
        given.poll(500, TimeUnit.MILLISECONDS) shouldBe null
        opened.exists() shouldBe false
    }

    test("the command opens the address when Java cannot") {
        for (desktop in listOf<((URI) -> Unit)?>(null, { throw IOException("no browser") })) {
            opened.delete()
            Browser.browse(address, desktop, command(0), given::add)
            given.poll(1500, TimeUnit.MILLISECONDS) shouldBe null
            opened.readText().trim() shouldBe address
        }
        given.shouldBeEmpty()
    }

    test("the player gets the address when the command fails or is missing") {
        for (command in listOf(command(3), File(folder, "missing").path)) {
            Browser.browse(address, null, command, given::add)
            given.poll(4, TimeUnit.SECONDS) shouldBe address
        }
    }
})
