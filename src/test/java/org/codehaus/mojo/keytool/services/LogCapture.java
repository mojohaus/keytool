package org.codehaus.mojo.keytool.services;

/*
 * Copyright MojoHaus and Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License" );
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Captures what the list and print services log, which is all they produce. slf4j-simple writes to
 * the current {@link System#err}.
 */
final class LogCapture {

    private LogCapture() {}

    static String captureLog(Executable action) throws Exception {
        PrintStream original = System.err;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(out, true, "UTF-8")) {
            System.setErr(capture);
            assertDoesNotThrow(action);
        } finally {
            System.setErr(original);
        }
        return out.toString("UTF-8");
    }
}
