/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.knot.process.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val QUOTE: Char = '"'

class CommandLinesTest : FunSpec({
    context("an argument") {
        test("stays as it is when nothing in it separates or quotes") {
            quotedArgument("plain") shouldBe "plain"
            quotedArgument("""C:\path\to""") shouldBe """C:\path\to"""
        }

        test("is quoted when it is empty or holds white space") {
            quotedArgument("") shouldBe "$QUOTE$QUOTE"
            quotedArgument("two words") shouldBe "${QUOTE}two words$QUOTE"
            quotedArgument("tab\there") shouldBe "${QUOTE}tab\there$QUOTE"
        }

        test("escapes a quote and the backslashes in front of it") {
            quotedArgument("""say "hi"""") shouldBe """"say \"hi\"""""
            quotedArgument("""a\"b""") shouldBe """"a\\\"b""""
        }

        test("doubles the backslashes in front of the closing quote") {
            quotedArgument("""dir with space\""") shouldBe """"dir with space\\""""
            quotedArgument("""mid\dle space""") shouldBe """"mid\dle space""""
        }
    }

    context("a command line") {
        test("quotes the program and joins the arguments with one space") {
            commandLineOf("""C:\Program Files\tool.exe""", listOf("a", "b c")) shouldBe
                """"C:\Program Files\tool.exe" a "b c""""
        }
    }
})
